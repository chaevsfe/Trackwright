package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.FakeTrackBlock;
import com.simibubi.create.content.trains.track.ITrackBlock;
import dev.chaevsfe.trackwright.config.BoreProfile;
import dev.chaevsfe.trackwright.config.Sides;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import dev.chaevsfe.trackwright.markers.Markers;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record BorePlan(
    List<BlockPos> cells,
    List<BlockPos> trackCells,
    List<BlockPos> bodyCells,
    List<BlockPos> bandCells,
    BoreProfile profile,
    int wear,
    int usesLeft,
    boolean creative,
    BlockMiner.@Nullable Problem problem,
    boolean guessed,
    List<BlockPos> keptCells,
    int water,
    Rows rows,
    Map<BlockPos, Integer> endCells,
    @Nullable Input input
) {
    private static final int FALLING_TOTAL = 1024;

    public record Rows(boolean slope, int ends) {
        public static final Rows ALL = new Rows(true, SlopeEnds.Reach.BOTH);
        public static final Rows NONE = new Rows(false, 0);

        public static Rows of(boolean slopeRows) {
            return slopeRows ? ALL : NONE;
        }

        public boolean keeps(int end) {
            return slope && (ends & end) != 0;
        }

        public Rows without(int end) {
            return new Rows(slope, ends & ~end);
        }

        public Rows reversed() {
            int first = (ends & SlopeEnds.Reach.FIRST) != 0 ? SlopeEnds.Reach.SECOND : 0;
            int second = (ends & SlopeEnds.Reach.SECOND) != 0 ? SlopeEnds.Reach.FIRST : 0;
            return new Rows(slope, first | second);
        }
    }

    public record Input(List<BlockPos> path, Set<BlockPos> blocked, Set<BlockPos> body, BoreBand.Line line, BoreProfile profile,
                        @Nullable BlockPos unloaded, boolean unseen, TrackwrightSettings settings, boolean clearing) {
        public Input {
            path = List.copyOf(path);
            blocked = Set.copyOf(blocked);
            body = Set.copyOf(body);
        }
    }

    public BorePlan {
        cells = List.copyOf(cells);
        trackCells = List.copyOf(trackCells);
        bodyCells = List.copyOf(bodyCells);
        bandCells = List.copyOf(bandCells);
        keptCells = List.copyOf(keptCells);
        endCells = Map.copyOf(endCells);
    }

    public BorePlan withProblem(BlockMiner.Problem found) {
        return new BorePlan(cells, trackCells, bodyCells, bandCells, profile, wear, usesLeft, creative, found, guessed, keptCells, water, rows, endCells,
            input);
    }

    public int endOf(BlockPos cell) {
        return endCells.getOrDefault(cell, 0);
    }

    public @Nullable BorePlan retry(Level level, ItemStack tool, Rows fewer) {
        return input == null ? null : of(level, tool, creative, input, fewer);
    }

    public List<BlockPos> pathCells() {
        if (bodyCells.isEmpty()) {
            return trackCells;
        }
        List<BlockPos> path = new ArrayList<>(trackCells);
        path.addAll(bodyCells);
        return path;
    }

    public static BorePlan of(Level level, Player player, List<BlockPos> path, Set<BlockPos> blocked, Set<BlockPos> body,
                              BoreBand.Line line, BoreProfile profile, @Nullable BlockPos unloaded, boolean unseen,
                              TrackwrightSettings settings) {
        return of(level, player.getOffhandItem(), player.isCreative(), path, blocked, body, line, profile, unloaded, unseen, settings);
    }

    public static BorePlan of(Level level, ItemStack tool, boolean creative, List<BlockPos> path, Set<BlockPos> blocked, Set<BlockPos> body,
                              BoreBand.Line line, BoreProfile profile, @Nullable BlockPos unloaded, boolean unseen,
                              TrackwrightSettings settings) {
        return of(level, tool, creative, path, blocked, body, line, profile, unloaded, unseen, settings, false);
    }

    public static BorePlan of(Level level, ItemStack tool, boolean creative, List<BlockPos> path, Set<BlockPos> blocked, Set<BlockPos> body,
                              BoreBand.Line line, BoreProfile profile, @Nullable BlockPos unloaded, boolean unseen,
                              TrackwrightSettings settings, boolean clearing) {
        return of(level, tool, creative, path, blocked, body, line, profile, unloaded, unseen, settings, clearing, Rows.of(settings.boreSlopeClearance()));
    }

    public static BorePlan of(Level level, ItemStack tool, boolean creative, List<BlockPos> path, Set<BlockPos> blocked, Set<BlockPos> body,
                              BoreBand.Line line, BoreProfile profile, @Nullable BlockPos unloaded, boolean unseen,
                              TrackwrightSettings settings, boolean clearing, Rows rows) {
        return of(level, tool, creative, new Input(path, blocked, body, line, profile, unloaded, unseen, settings, clearing), rows);
    }

    private static BorePlan of(Level level, ItemStack tool, boolean creative, Input input, Rows rows) {
        BoreProfile profile = input.profile();
        Map<BlockPos, List<BlockPos>> sides = BoreBand.sides(input.line(), profile);
        SlopeEnds.Reach reach = rows.slope() && profile.up() >= SlopeClearance.MIN_UP ? SlopeEnds.reach(level, input.line(), sides, profile)
            : SlopeEnds.Reach.NONE;
        int present = reach.present() & rows.ends();
        BorePlan plan = plan(level, tool, creative, input, sides, reach, new Rows(rows.slope(), present));
        int contributed = 0;
        for (int end : plan.endCells().values()) {
            contributed |= end;
        }
        if (plan.problem() == null || contributed == 0) {
            return plan;
        }
        BorePlan inside = plan(level, tool, creative, input, sides, reach, new Rows(rows.slope(), 0));
        if (inside.problem() != null) {
            return plan.withProblem(inside.problem());
        }
        if (contributed == SlopeEnds.Reach.BOTH) {
            for (int end : new int[]{SlopeEnds.Reach.FIRST, SlopeEnds.Reach.SECOND}) {
                BorePlan one = plan(level, tool, creative, input, sides, reach, new Rows(rows.slope(), end));
                if (one.problem() == null) {
                    return one;
                }
            }
        }
        return inside;
    }

    private static BorePlan plan(Level level, ItemStack tool, boolean creative, Input input, Map<BlockPos, List<BlockPos>> sides,
                                 SlopeEnds.Reach full, Rows rows) {
        List<BlockPos> path = input.path();
        Set<BlockPos> blocked = input.blocked();
        Set<BlockPos> body = input.body();
        BoreBand.Line line = input.line();
        BoreProfile profile = input.profile();
        BlockPos unloaded = input.unloaded();
        TrackwrightSettings settings = input.settings();
        boolean clearing = input.clearing();
        BlockMiner.Rules rules = new BlockMiner.Rules(settings.boreLavaCheck(), settings.boreMaxHardness(), settings.boreWaterCheck(),
            BlockMiner.iceMelts(tool, creative));
        SlopeEnds.Reach reach = full.keep(rows.ends());
        Map<BlockPos, Integer> raised = reach.rows();
        Set<BlockPos> onPath = new HashSet<>(path);
        onPath.addAll(line.cells());
        Set<BlockPos> all = new LinkedHashSet<>();
        List<BlockPos> track = new ArrayList<>();
        List<BlockPos> bodyMined = new ArrayList<>();
        List<BlockPos> band = new ArrayList<>();
        Map<BlockPos, Integer> ends = new HashMap<>();
        BlockMiner.Problem problem = unloaded == null ? null
            : new BlockMiner.Problem(BlockMiner.Refusal.NOT_LOADED, unloaded.immutable(), Blocks.AIR.defaultBlockState());
        boolean guessed = input.unseen() || reach.guessed();
        Map<BlockPos, List<BlockPos>> beds = new HashMap<>();
        List<BlockPos> loose = new ArrayList<>();
        Set<BlockPos> seeds = new HashSet<>(line.cells());
        Set<BlockPos> side = new HashSet<>();
        for (BlockPos base : path) {
            if (seeds.contains(base)) {
                continue;
            }
            BlockPos above = base.above();
            if (seeds.contains(above)) {
                beds.computeIfAbsent(above, key -> new ArrayList<>()).add(base);
            } else {
                loose.add(base);
            }
        }
        Set<BlockPos> blockedPath = new HashSet<>(path);
        blockedPath.retainAll(blocked);
        boolean flush = Sides.cutsFlushFloor(level);
        for (Map.Entry<BlockPos, List<BlockPos>> entry : reach.band(sides).entrySet()) {
            BlockPos seed = entry.getKey();
            boolean beyond = reach.beyond().containsKey(seed);
            List<BlockPos> lineCells = new ArrayList<>();
            lineCells.add(seed);
            List<BlockPos> under = beds.getOrDefault(seed, List.of());
            lineCells.addAll(under);
            for (BlockPos cell : lineCells) {
                if (blockedPath.contains(cell) && all.add(cell)) {
                    (body.contains(cell) ? bodyMined : track).add(cell);
                }
            }
            List<BlockPos> columns = new ArrayList<>();
            if (!beyond) {
                columns.add(seed);
            }
            columns.addAll(entry.getValue());
            int up = profile.up() + raised.getOrDefault(seed, 0);
            int end = reach.end(seed);
            int floor = flush && !under.isEmpty() ? -1 : 0;
            for (BlockPos column : columns) {
                for (int h = beyond ? profile.up() + 1 : column.equals(seed) ? 1 : floor; h <= up; h++) {
                    BlockPos pos = column.above(h);
                    if (onPath.contains(pos) || all.contains(pos) || level.isOutsideBuildHeight(pos)) {
                        continue;
                    }
                    if (!level.isLoaded(pos)) {
                        if (level.isClientSide()) {
                            guessed = true;
                        } else if (problem == null) {
                            problem = new BlockMiner.Problem(BlockMiner.Refusal.NOT_LOADED, pos.immutable(), Blocks.AIR.defaultBlockState());
                        }
                        continue;
                    }
                    boolean flatEnd = end != 0 && h > profile.up();
                    if (flatEnd && opensAbove(level, pos, onPath, all, settings.boreFallingColumn(), up - h)) {
                        break;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (BlockMiner.needsMining(state) && (clearing || column.equals(seed) && !beyond || !standsBeside(level, pos, state))) {
                        BlockPos cell = pos.immutable();
                        band.add(cell);
                        all.add(cell);
                        if (!column.equals(seed) || beyond) {
                            side.add(cell);
                        }
                        if (flatEnd) {
                            ends.put(cell, end);
                        }
                    }
                }
            }
        }
        for (BlockPos cell : loose) {
            if (blockedPath.contains(cell) && all.add(cell)) {
                (body.contains(cell) ? bodyMined : track).add(cell);
            }
        }
        Falling falling = fallingColumns(level, all, band, settings.boreFallingColumn());
        for (Column column : falling.columns()) {
            Integer end = ends.get(column.base());
            if (end != null) {
                column.cells().forEach(cell -> ends.put(cell, end));
            }
        }
        if (falling.unloaded() != null) {
            if (level.isClientSide()) {
                guessed = true;
            } else if (problem == null) {
                problem = new BlockMiner.Problem(BlockMiner.Refusal.NOT_LOADED, falling.unloaded(), Blocks.AIR.defaultBlockState());
            }
        }
        List<BlockPos> kept = new ArrayList<>();
        if (clearing) {
            Set<BlockPos> skipped = new HashSet<>();
            for (BlockPos pos : all) {
                if (!Markers.isKnown(level, pos)) {
                    guessed = true;
                }
                if (BlockMiner.kept(level, pos, level.getBlockState(pos))) {
                    skipped.add(pos);
                    kept.add(pos);
                }
            }
            all.removeAll(skipped);
            track.removeAll(skipped);
            bodyMined.removeAll(skipped);
            band.removeAll(skipped);
        }
        Held held = holdUp(level, all, side, clearing, kept, track, bodyMined, band);
        guessed |= held.guessed();
        List<Column> dropped = new ArrayList<>(falling.refused());
        for (Column column : falling.columns()) {
            if (!all.contains(column.base()) || !all.containsAll(column.cells())) {
                column.cells().forEach(all::remove);
                band.removeAll(column.cells());
                dropped.add(column);
            }
        }
        int left = creative ? -1 : BlockMiner.usesLeft(tool);
        int wear = 0;
        for (BlockPos pos : all) {
            BlockState state = level.getBlockState(pos);
            if (problem == null) {
                problem = state.getBlock() instanceof ITrackBlock
                    ? new BlockMiner.Problem(BlockMiner.Refusal.IMMUNE, pos, state)
                    : BlockMiner.checkBlock(level, pos, state, tool, creative, rules);
            }
            if (!creative) {
                wear += BlockMiner.wear(level, tool, pos, state);
                if (problem == null && left >= 0 && wear > left) {
                    problem = new BlockMiner.Problem(BlockMiner.Refusal.TOOL_WORN, pos, state);
                }
            }
        }
        if (problem == null) {
            problem = held.problem();
        }
        if (problem == null) {
            problem = fallsThrough(level, all, dropped);
        }
        if (problem == null) {
            problem = BlockMiner.checkSurroundings(level, all, rules);
        }
        ends.keySet().retainAll(all);
        return new BorePlan(new ArrayList<>(all), track, bodyMined, band, profile, wear, left, creative, problem, guessed, kept,
            waterNext(level, all, rules.iceMelts()), rows, ends, input);
    }

    private static boolean opensAbove(Level level, BlockPos pos, Set<BlockPos> onPath, Set<BlockPos> all, int cap, int rest) {
        List<BlockPos> under = new ArrayList<>();
        under.add(pos);
        BlockPos above = pos.above();
        while (level.isLoaded(above) && !onPath.contains(above) && !all.contains(above)) {
            BlockState state = level.getBlockState(above);
            if (!BlockMiner.needsMining(state) || state.getBlock() instanceof ITrackBlock || state.getBlock() instanceof FakeTrackBlock) {
                return true;
            }
            if (!(state.getBlock() instanceof Fallable)) {
                MinedView view = new MinedView(level, all).mining(under);
                if (!state.canSurvive(view, above)) {
                    return true;
                }
                return !state.isFaceSturdy(view, above, Direction.DOWN)
                    && (!state.isFaceSturdy(view, above, Direction.UP) || !standsAlone(level, all, under, above, state));
            }
            if (under.size() - rest > cap) {
                return true;
            }
            under.add(above);
            if (under.size() - 1 > rest && opensBeside(level, all, under, above)) {
                return true;
            }
            above = above.above();
        }
        return level.isOutsideBuildHeight(above);
    }

    private static boolean standsAlone(Level level, Set<BlockPos> all, List<BlockPos> under, BlockPos cell, BlockState state) {
        List<BlockPos> around = new ArrayList<>(under);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            around.add(cell.relative(direction));
        }
        return state.canSurvive(new MinedView(level, all).mining(around), cell);
    }

    private static boolean opensBeside(Level level, Set<BlockPos> all, List<BlockPos> under, BlockPos cell) {
        Set<BlockPos> gone = new HashSet<>(all);
        gone.addAll(under);
        MinedView view = new MinedView(level, gone);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = cell.relative(direction);
            if (!gone.contains(next) && level.isLoaded(next) && open(level, gone, view, next, true)) {
                return true;
            }
        }
        return false;
    }

    private record Falling(List<Column> columns, List<Column> refused, @Nullable BlockPos unloaded) {
    }

    private record Column(BlockPos base, List<BlockPos> cells) {
    }

    private static final class Shape {
        private final BlockPos base;
        private final List<BlockPos> cells = new ArrayList<>();
        private final List<BlockPos> caps = new ArrayList<>();
        private BlockPos top;
        private boolean waiting;

        private Shape(BlockPos base) {
            this.base = base;
            this.top = base.above();
        }
    }

    private static Falling fallingColumns(Level level, Set<BlockPos> all, List<BlockPos> band, int cap) {
        if (cap <= 0) {
            return new Falling(List.of(), List.of(), null);
        }
        Set<BlockPos> gone = new HashSet<>(all);
        MinedView view = new MinedView(level, gone);
        List<Shape> shapes = new ArrayList<>();
        for (BlockPos cell : all) {
            if (!all.contains(cell.above())) {
                Shape shape = new Shape(cell);
                grow(level, all, gone, view, shape, cap);
                shapes.add(shape);
            }
        }
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Shape shape : shapes) {
                if (shape.waiting && grow(level, all, gone, view, shape, cap)) {
                    grew = true;
                }
            }
        }
        List<Column> columns = new ArrayList<>();
        List<Column> refused = new ArrayList<>();
        BlockPos unloaded = null;
        int added = 0;
        for (Shape shape : shapes) {
            if (shape.cells.isEmpty()) {
                continue;
            }
            Column column = new Column(shape.base, List.copyOf(shape.cells));
            int size = shape.cells.size();
            if (size > cap || shape.caps.size() > cap || added + size > FALLING_TOTAL) {
                refused.add(column);
                continue;
            }
            List<BlockPos> around = new ArrayList<>();
            around.add(shape.top);
            around.addAll(shape.caps);
            int above = around.size();
            for (List<BlockPos> part : List.of(shape.cells, shape.caps)) {
                for (BlockPos pos : part) {
                    for (Direction direction : Direction.Plane.HORIZONTAL) {
                        BlockPos next = pos.relative(direction);
                        if (!gone.contains(next)) {
                            around.add(next);
                        }
                    }
                }
            }
            BlockPos missing = null;
            boolean open = false;
            for (int i = 0; i < around.size() && !open; i++) {
                BlockPos next = around.get(i);
                if (level.isOutsideBuildHeight(next)) {
                    open = true;
                } else if (!level.isLoaded(next)) {
                    if (missing == null) {
                        missing = next.immutable();
                    }
                } else {
                    open = open(level, gone, view, next, i >= above);
                }
            }
            if (open) {
                refused.add(column);
                continue;
            }
            if (missing != null) {
                if (unloaded == null) {
                    unloaded = missing;
                }
                refused.add(column);
                continue;
            }
            all.addAll(shape.cells);
            band.addAll(shape.cells);
            columns.add(column);
            added += size;
        }
        return new Falling(columns, refused, unloaded);
    }

    private static boolean grow(Level level, Set<BlockPos> plan, Set<BlockPos> gone, MinedView view, Shape shape, int cap) {
        boolean grew = false;
        shape.waiting = false;
        BlockPos pos = shape.top;
        while (shape.cells.size() <= cap && shape.caps.size() <= cap && level.isLoaded(pos) && !plan.contains(pos)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof Fallable) {
                shape.cells.add(pos);
            } else if (!state.isAir() && !state.canSurvive(view, pos)) {
                shape.caps.add(pos);
            } else {
                shape.waiting = !state.isAir();
                break;
            }
            gone.add(pos);
            grew = true;
            pos = pos.above();
        }
        shape.top = pos;
        return grew;
    }

    private static boolean open(Level level, Set<BlockPos> gone, MinedView view, BlockPos pos, boolean beside) {
        if (!level.getFluidState(pos).isEmpty() || level.canSeeSky(pos)) {
            return true;
        }
        if (!beside) {
            return false;
        }
        BlockState next = level.getBlockState(pos);
        if (!(next.getBlock() instanceof Fallable)) {
            return !next.isAir() && !next.canSurvive(view, pos) && holdsFalling(level, gone, view, pos);
        }
        BlockPos under = pos.below();
        if (!level.isLoaded(under)) {
            return true;
        }
        BlockState state = level.getBlockState(under);
        return FallingBlock.isFree(state) || !state.canSurvive(view, under);
    }

    private static boolean holdsFalling(Level level, Set<BlockPos> gone, MinedView view, BlockPos pos) {
        List<BlockPos> popped = new ArrayList<>();
        try {
            BlockPos at = pos;
            while (true) {
                if (gone.add(at)) {
                    popped.add(at);
                }
                at = at.above();
                if (!level.isLoaded(at) || gone.contains(at)) {
                    return false;
                }
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof Fallable) {
                    return true;
                }
                if (state.isAir() || state.canSurvive(view, at)) {
                    return false;
                }
            }
        } finally {
            popped.forEach(gone::remove);
        }
    }

    private static BlockMiner.@Nullable Problem fallsThrough(Level level, Set<BlockPos> all, List<Column> dropped) {
        for (Column column : dropped) {
            BlockPos lowest = column.cells().getFirst();
            if (!lowest.equals(column.base().above()) && all.contains(column.base())) {
                return new BlockMiner.Problem(BlockMiner.Refusal.FALLING, lowest, level.getBlockState(lowest));
            }
        }
        return null;
    }

    private static int waterNext(Level level, Set<BlockPos> mined, boolean iceMelts) {
        int touching = 0;
        Set<BlockPos> water = BlockMiner.turnsToWater(level, mined, iceMelts);
        for (BlockPos cell : mined) {
            if (water.contains(cell)) {
                touching++;
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = cell.relative(direction);
                if (!mined.contains(next) && level.isLoaded(next) && level.getFluidState(next).is(FluidTags.WATER)) {
                    touching++;
                    break;
                }
            }
        }
        return touching;
    }

    private record Held(BlockMiner.@Nullable Problem problem, boolean guessed) {
    }

    private static Held holdUp(Level level, Set<BlockPos> all, Set<BlockPos> side, boolean clearing, List<BlockPos> kept,
                               List<BlockPos> track, List<BlockPos> bodyMined, List<BlockPos> band) {
        Map<BlockPos, BlockState> leaning = new LinkedHashMap<>();
        Set<BlockPos> seen = new HashSet<>();
        boolean guessed = false;
        MinedView first = new MinedView(level, all);
        for (BlockPos pos : all) {
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (all.contains(next) || !seen.add(next) || !level.isLoaded(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (state.isAir() || !state.canSurvive(level, next)) {
                    continue;
                }
                if (BlockMiner.kept(level, next, state)) {
                    leaning.put(next, state);
                } else if (clearing && !Markers.isKnown(level, next) && !state.canSurvive(first, next)) {
                    guessed = true;
                }
            }
        }
        boolean changed = !leaning.isEmpty();
        while (changed) {
            changed = false;
            MinedView view = new MinedView(level, all);
            for (Map.Entry<BlockPos, BlockState> entry : leaning.entrySet()) {
                BlockPos pos = entry.getKey();
                BlockState state = entry.getValue();
                if (state.canSurvive(view, pos)) {
                    continue;
                }
                List<BlockPos> under = new ArrayList<>();
                for (Direction direction : Direction.values()) {
                    BlockPos next = pos.relative(direction);
                    if (all.contains(next)) {
                        under.add(next.immutable());
                    }
                }
                if (under.isEmpty() || !state.canSurvive(view.restoring(under), pos)) {
                    continue;
                }
                List<BlockPos> movable = clearing ? under : under.stream().filter(side::contains).toList();
                List<BlockPos> stand = null;
                for (BlockPos cell : movable) {
                    if (state.canSurvive(view.restoring(List.of(cell)), pos)) {
                        stand = List.of(cell);
                        break;
                    }
                }
                if (stand == null && !movable.isEmpty() && state.canSurvive(view.restoring(movable), pos)) {
                    stand = movable;
                }
                if (stand == null) {
                    if (clearing) {
                        stand = under;
                    } else {
                        return new Held(new BlockMiner.Problem(leaningRefusal(level, pos, state), pos, state), guessed);
                    }
                }
                all.removeAll(stand);
                track.removeAll(stand);
                bodyMined.removeAll(stand);
                band.removeAll(stand);
                if (clearing) {
                    kept.addAll(stand);
                }
                changed = true;
            }
        }
        return new Held(null, guessed);
    }

    private static BlockMiner.Refusal leaningRefusal(Level level, BlockPos pos, BlockState state) {
        if (Markers.isProtected(level, pos)) {
            return BlockMiner.Refusal.MARKED;
        }
        if (state.hasBlockEntity()) {
            return BlockMiner.Refusal.BLOCK_ENTITY;
        }
        return state.getDestroySpeed(level, pos) < 0 ? BlockMiner.Refusal.UNBREAKABLE : BlockMiner.Refusal.IMMUNE;
    }

    private static boolean standsBeside(Level level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ITrackBlock || state.hasBlockEntity() || state.is(BlockMiner.IMMUNE)
            || state.getDestroySpeed(level, pos) < 0 || Markers.isProtected(level, pos);
    }
}
