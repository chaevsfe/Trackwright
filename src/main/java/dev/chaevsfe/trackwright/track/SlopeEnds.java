package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import dev.chaevsfe.trackwright.config.BoreProfile;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SlopeEnds {
    private static final double WALK = 24;
    private static final int ROUTES = 4;
    private static final int SAMPLES_PER_BLOCK = 16;
    private static final double FLAT = 1.0E-6;
    private static final double PARALLEL = 0.999;
    private static final double GRID = 0.02;

    public record Reach(Map<BlockPos, Integer> rows, Map<BlockPos, List<BlockPos>> beyond, Map<BlockPos, Integer> ends, boolean guessed) {
        public static final int FIRST = 1;
        public static final int SECOND = 2;
        public static final int BOTH = FIRST | SECOND;
        public static final Reach NONE = new Reach(Map.of(), Map.of(), Map.of(), false);

        public int present() {
            int present = 0;
            for (int end : ends.values()) {
                present |= end;
            }
            return present;
        }

        public int end(BlockPos seed) {
            return ends.getOrDefault(seed, 0);
        }

        public Reach keep(int kept) {
            if ((present() & ~kept) == 0) {
                return this;
            }
            Map<BlockPos, Integer> keptRows = new HashMap<>();
            rows.forEach((seed, count) -> {
                Integer end = ends.get(seed);
                if (end == null || (end & kept) != 0) {
                    keptRows.put(seed, count);
                }
            });
            Map<BlockPos, List<BlockPos>> keptBeyond = new LinkedHashMap<>();
            beyond.forEach((seed, columns) -> {
                if ((ends.getOrDefault(seed, 0) & kept) != 0) {
                    keptBeyond.put(seed, columns);
                }
            });
            Map<BlockPos, Integer> keptEnds = new HashMap<>();
            ends.forEach((seed, end) -> {
                if ((end & kept) != 0) {
                    keptEnds.put(seed, end);
                }
            });
            return new Reach(keptRows, keptBeyond, keptEnds, guessed);
        }

        public Map<BlockPos, List<BlockPos>> band(Map<BlockPos, List<BlockPos>> sides) {
            if (beyond.isEmpty()) {
                return sides;
            }
            Map<BlockPos, List<BlockPos>> all = new LinkedHashMap<>(sides);
            beyond.forEach(all::putIfAbsent);
            return all;
        }
    }

    private record Piece(List<Vec3> points, List<BlockPos> cells, boolean climbs, double length) {
    }

    private record Step(Piece piece, BlockPos to, int dx, int dz, @Nullable BlockPos came) {
    }

    private static final class Walk {
        private final Level level;
        private final List<List<Piece>> routes = new ArrayList<>();
        private boolean unseen;

        private Walk(Level level) {
            this.level = level;
        }
    }

    private SlopeEnds() {
    }

    public static Reach reach(Level level, BoreBand.Line line, Map<BlockPos, List<BlockPos>> sides, BoreProfile profile) {
        BezierConnection curve = line.curve();
        List<BoreBand.Anchor> anchors = line.anchors();
        if (anchors.size() != 2) {
            return curve == null ? Reach.NONE
                : new Reach(SlopeClearance.extraRows(curve, List.of(), sides, line.curveCells(), List.of(), List.of(), profile.up()), Map.of(), Map.of(),
                    false);
        }
        BoreBand.Anchor first = anchors.get(0);
        BoreBand.Anchor second = anchors.get(1);
        if (curve != null && centre(first.pos()).distanceToSqr(curve.starts.getFirst()) > centre(second.pos()).distanceToSqr(curve.starts.getFirst())) {
            BoreBand.Anchor swap = first;
            first = second;
            second = swap;
        }
        Walk before = walk(level, first, second.pos());
        Walk after = walk(level, second, first.pos());
        boolean unseen = before.unseen || after.unseen;
        boolean slope = curve != null && Math.abs(curve.starts.getFirst().y - curve.starts.getSecond().y) > FLAT || climbs(before) || climbs(after);
        if (!slope) {
            return curve == null ? new Reach(Map.of(), Map.of(), Map.of(), unseen)
                : new Reach(SlopeClearance.extraRows(curve, List.of(), sides, line.curveCells(), List.of(), List.of(), profile.up()), Map.of(),
                    Map.of(), unseen);
        }
        Set<Long> taken = new HashSet<>();
        for (Map.Entry<BlockPos, List<BlockPos>> entry : sides.entrySet()) {
            taken.add(column(entry.getKey()));
            for (BlockPos side : entry.getValue()) {
                taken.add(column(side));
            }
        }
        Map<BlockPos, List<BlockPos>> beside = new LinkedHashMap<>();
        Map<BlockPos, Integer> sideOf = new HashMap<>();
        band(beside, sideOf, taken, before, first.pos(), profile, Reach.FIRST);
        band(beside, sideOf, taken, after, second.pos(), profile, Reach.SECOND);
        Map<BlockPos, List<BlockPos>> columns = new LinkedHashMap<>(sides);
        beside.forEach(columns::putIfAbsent);
        List<List<Vec3>> backs = new ArrayList<>();
        for (List<Piece> back : before.routes) {
            List<Vec3> points = List.copyOf(points(back).reversed());
            if (!backs.contains(points)) {
                backs.add(points);
            }
        }
        List<List<Vec3>> aheads = new ArrayList<>();
        for (List<Piece> ahead : after.routes) {
            List<Vec3> points = List.copyOf(points(ahead));
            if (!aheads.contains(points)) {
                aheads.add(points);
            }
        }
        List<Vec3> straight = curve == null ? List.of(rail(level, first.pos(), first.outward()), rail(level, second.pos(), second.outward())) : List.of();
        Map<BlockPos, Integer> rows = SlopeClearance.extraRows(curve, straight, columns, line.curveCells(), backs, aheads, profile.up());
        Map<BlockPos, List<BlockPos>> beyond = new LinkedHashMap<>();
        Map<BlockPos, Integer> ends = new HashMap<>();
        for (Map.Entry<BlockPos, List<BlockPos>> entry : beside.entrySet()) {
            BlockPos seed = entry.getKey();
            if (rows.getOrDefault(seed, 0) <= 0) {
                continue;
            }
            List<BlockPos> open = new ArrayList<>();
            if (open(level, seed, profile.up())) {
                open.add(seed);
            }
            for (BlockPos side : entry.getValue()) {
                if (open(level, side, profile.up())) {
                    open.add(side);
                }
            }
            if (!open.isEmpty()) {
                beyond.put(seed, open);
                ends.put(seed, sideOf.get(seed));
            }
        }
        boolean itself = curve != null ? Math.abs(curve.starts.getFirst().y - curve.starts.getSecond().y) > FLAT
            : first.pos().getY() != second.pos().getY();
        if (!itself) {
            boolean back = climbs(before);
            boolean ahead = climbs(after);
            for (BlockPos seed : sides.keySet()) {
                if (rows.getOrDefault(seed, 0) <= 0 || ends.containsKey(seed)) {
                    continue;
                }
                int end = back && ahead ? seed.distSqr(first.pos()) <= seed.distSqr(second.pos()) ? Reach.FIRST : Reach.SECOND
                    : back ? Reach.FIRST : Reach.SECOND;
                ends.put(seed, end);
            }
        }
        return new Reach(rows, beyond, ends, unseen);
    }

    private static Walk walk(Level level, BoreBand.Anchor anchor, BlockPos other) {
        Walk walk = new Walk(level);
        int[] step = grid(anchor.outward());
        if (step != null) {
            walk(walk, anchor.pos(), step[0], step[1], other, 0, new ArrayList<>());
        }
        return walk;
    }

    private static void walk(Walk walk, BlockPos start, int dx, int dz, @Nullable BlockPos came, double walked, List<Piece> route) {
        BlockPos at = start;
        int stepX = dx;
        int stepZ = dz;
        BlockPos from = came;
        double done = walked;
        while (done < WALK) {
            List<Step> steps = steps(walk, at, stepX, stepZ, from);
            if (steps.isEmpty()) {
                break;
            }
            if (steps.size() > 1) {
                for (Step step : steps) {
                    if (walk.routes.size() >= ROUTES) {
                        return;
                    }
                    List<Piece> branch = new ArrayList<>(route);
                    branch.add(step.piece());
                    walk(walk, step.to(), step.dx(), step.dz(), step.came(), done + step.piece().length(), branch);
                }
                return;
            }
            Step step = steps.getFirst();
            route.add(step.piece());
            done += step.piece().length();
            at = step.to();
            stepX = step.dx();
            stepZ = step.dz();
            from = step.came();
        }
        if (!route.isEmpty() && walk.routes.size() < ROUTES) {
            walk.routes.add(route);
        }
    }

    private static List<Step> steps(Walk walk, BlockPos at, int dx, int dz, @Nullable BlockPos came) {
        Level level = walk.level;
        List<Step> found = new ArrayList<>();
        if (!loaded(walk, at)) {
            return found;
        }
        BlockPos next = at.offset(dx, 0, dz);
        BlockState here = level.getBlockState(at);
        if (loaded(walk, next) && along(level, next, level.getBlockState(next), dx, dz)
            && (!(here.getBlock() instanceof ITrackBlock) || along(level, at, here, dx, dz))) {
            Vec3 point = rail(level, next, new Vec3(dx, 0, dz));
            found.add(new Step(new Piece(List.of(point), List.of(next.immutable()), false, Math.sqrt(dx * dx + dz * dz)), next.immutable(), dx, dz,
                null));
        }
        if (!(level.getBlockEntity(at) instanceof TrackBlockEntity track)) {
            return found;
        }
        List<BezierConnection> connections = new ArrayList<>(track.getConnections().values());
        connections.sort(Comparator.comparing(BezierConnection::getKey));
        for (BezierConnection connection : connections) {
            if (connection.getKey().equals(came) || !parallel(connection.axes.getFirst(), dx, dz)) {
                continue;
            }
            int[] out = grid(connection.axes.getSecond().scale(-1));
            if (out == null) {
                continue;
            }
            Piece piece = piece(walk, connection);
            if (piece != null) {
                found.add(new Step(piece, connection.getKey().immutable(), out[0], out[1], at.immutable()));
            }
        }
        return found;
    }

    private static @Nullable Piece piece(Walk walk, BezierConnection connection) {
        List<BlockPos> cells = new ArrayList<>(PathCells.body(connection, Set.of()).cells());
        cells.add(connection.getKey().immutable());
        for (BlockPos cell : cells) {
            if (!loaded(walk, cell)) {
                return null;
            }
        }
        int count = Math.max(2, (int) Math.ceil(connection.getLength() * SAMPLES_PER_BLOCK));
        List<Vec3> points = new ArrayList<>(count + 1);
        boolean climbs = false;
        for (int i = 0; i <= count; i++) {
            Vec3 point = connection.getPosition(i / (double) count);
            points.add(point);
            climbs |= Math.abs(point.y - points.getFirst().y) > FLAT;
        }
        return new Piece(points, cells, climbs, connection.getLength());
    }

    private static void band(Map<BlockPos, List<BlockPos>> beside, Map<BlockPos, Integer> sideOf, Set<Long> taken, Walk walk, BlockPos end,
                             BoreProfile profile, int which) {
        for (List<Piece> route : walk.routes) {
            BoreBand.Builder builder = new BoreBand.Builder().centre(end);
            boolean any = false;
            for (Piece piece : route) {
                if (piece.climbs()) {
                    break;
                }
                builder.cells(piece.cells());
                for (Vec3 point : piece.points()) {
                    builder.point(point);
                }
                any = true;
            }
            if (!any) {
                continue;
            }
            for (Map.Entry<BlockPos, List<BlockPos>> entry : BoreBand.sides(builder.build(), profile).entrySet()) {
                BlockPos seed = entry.getKey();
                if (!taken.add(column(seed))) {
                    continue;
                }
                List<BlockPos> kept = new ArrayList<>();
                for (BlockPos side : entry.getValue()) {
                    if (loaded(walk, side) && taken.add(column(side))) {
                        kept.add(side);
                    }
                }
                beside.put(seed, kept);
                sideOf.put(seed, which);
            }
        }
    }

    private static boolean open(Level level, BlockPos column, int up) {
        return !BlockMiner.needsMining(level.getBlockState(column.above(up)));
    }

    private static boolean climbs(Walk walk) {
        for (List<Piece> route : walk.routes) {
            for (Piece piece : route) {
                if (piece.climbs()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Vec3> points(List<Piece> route) {
        List<Vec3> points = new ArrayList<>();
        for (Piece piece : route) {
            points.addAll(piece.points());
        }
        return points;
    }

    private static boolean along(Level level, BlockPos pos, BlockState state, int dx, int dz) {
        if (!(state.getBlock() instanceof ITrackBlock track)) {
            return false;
        }
        for (Vec3 axis : track.getTrackAxes(level, pos, state)) {
            if (Math.abs(axis.y) < FLAT && (parallel(axis, dx, dz) || parallel(axis.scale(-1), dx, dz))) {
                return true;
            }
        }
        return false;
    }

    private static boolean parallel(Vec3 axis, int dx, int dz) {
        double length = Math.sqrt(axis.x * axis.x + axis.z * axis.z) * Math.sqrt(dx * dx + dz * dz);
        return length > FLAT && (axis.x * dx + axis.z * dz) / length > PARALLEL;
    }

    private static int @Nullable [] grid(Vec3 direction) {
        double size = Math.max(Math.abs(direction.x), Math.abs(direction.z));
        if (size < FLAT) {
            return null;
        }
        double x = direction.x / size;
        double z = direction.z / size;
        long dx = Math.round(x);
        long dz = Math.round(z);
        if (Math.abs(x - dx) > GRID || Math.abs(z - dz) > GRID) {
            return null;
        }
        return new int[]{(int) dx, (int) dz};
    }

    private static Vec3 rail(Level level, BlockPos pos, Vec3 axis) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ITrackBlock track) {
            Vec3 step = new Vec3(Math.signum(axis.x), 0, Math.signum(axis.z));
            return track.getCurveStart(level, pos, state, step).subtract(step.scale(0.5));
        }
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    private static Vec3 centre(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    private static boolean loaded(Walk walk, BlockPos pos) {
        Level level = walk.level;
        boolean loaded = level.isClientSide()
            ? level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))
            : level.isLoaded(pos);
        if (!loaded && level.isClientSide()) {
            walk.unseen = true;
        }
        return loaded;
    }

    private static long column(BlockPos pos) {
        return ((long) pos.getX() << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
    }
}
