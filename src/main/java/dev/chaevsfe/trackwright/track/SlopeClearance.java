package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SlopeClearance {
    public static final int MIN_UP = 2;
    private static final double HEIGHT_REACH = 0.5;
    private static final double PITCH_REACH = 3.0;
    private static final double TOLERANCE = 0.02;
    private static final double FLAT = 1.0E-6;
    private static final int SAMPLES_PER_BLOCK = 16;
    private static final double MARGIN = 0.15;
    private static final double PIVOT = 0.5;
    private static final double WHEELS = 1.0;
    private static final double STEP = 0.5;
    private static final double[][] CARRIAGES = {{0, 5.5}, {2, 4.5}, {4, 3.5}, {6, 2.5}, {8, 2.0}, {10, 1.0}};
    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    private static final int MIDDLE = 1;
    private static final int BEFORE = 2;
    private static final int AFTER = 4;
    private static final int BOTH = 8;
    private static final int EVERY = MIDDLE | BEFORE | AFTER | BOTH;
    private static final ThreadLocal<Last> LAST = new ThreadLocal<>();

    private record Key(@Nullable Vec3 start1, @Nullable Vec3 start2, @Nullable Vec3 axis1, @Nullable Vec3 axis2, double handle, List<Vec3> straight,
                       Map<BlockPos, List<BlockPos>> columns, List<BlockPos> body, List<List<Vec3>> befores, List<List<Vec3>> afters, int up) {
    }

    private record Last(Key key, Map<BlockPos, Integer> rows) {
    }

    private SlopeClearance() {
    }

    public static Map<BlockPos, Integer> extraRows(@Nullable BezierConnection curve, List<Vec3> straight, Map<BlockPos, List<BlockPos>> columns,
                                                   Collection<BlockPos> body, List<List<Vec3>> befores, List<List<Vec3>> afters, int up) {
        if (columns.isEmpty() || curve == null && straight.size() < 2) {
            return Map.of();
        }
        List<List<Vec3>> backs = befores.isEmpty() ? List.of(List.of()) : List.copyOf(befores);
        List<List<Vec3>> aheads = afters.isEmpty() ? List.of(List.of()) : List.copyOf(afters);
        Key key = curve == null
            ? new Key(null, null, null, null, 0, List.copyOf(straight), columns, List.copyOf(body), backs, aheads, up)
            : new Key(curve.starts.getFirst(), curve.starts.getSecond(), curve.axes.getFirst(), curve.axes.getSecond(), curve.getHandleLength(),
                List.of(), columns, List.copyOf(body), backs, aheads, up);
        Last last = LAST.get();
        if (last != null && last.key().equals(key)) {
            return last.rows();
        }
        Map<BlockPos, Integer> rows = Map.copyOf(compute(curve, straight, columns, body, backs, aheads, up));
        LAST.set(new Last(key, rows));
        return rows;
    }

    private static Map<BlockPos, Integer> compute(@Nullable BezierConnection curve, List<Vec3> straight, Map<BlockPos, List<BlockPos>> columns,
                                                  Collection<BlockPos> body, List<List<Vec3>> backs, List<List<Vec3>> aheads, int up) {
        int count = curve == null ? straight.size() - 1 : Math.max(2, (int) Math.ceil(curve.getLength() * SAMPLES_PER_BLOCK));
        double[] x = new double[count + 1];
        double[] y = new double[count + 1];
        double[] z = new double[count + 1];
        for (int i = 0; i <= count; i++) {
            Vec3 point = curve == null ? straight.get(i) : curve.getPosition(i / (double) count);
            x[i] = point.x;
            y[i] = point.y;
            z[i] = point.z;
        }
        double[] grade = new double[count + 1];
        boolean climbs = false;
        for (int i = 0; i <= count; i++) {
            int from = Math.max(0, i - 1);
            int to = Math.min(count, i + 1);
            double run = Math.hypot(x[to] - x[from], z[to] - z[from]);
            grade[i] = curve != null && run > FLAT ? Math.abs(y[to] - y[from]) / run : 0;
            climbs |= grade[i] > FLAT;
        }
        boolean beside = false;
        for (List<Vec3> back : backs) {
            beside |= climbs(back, y[0]);
        }
        for (List<Vec3> ahead : aheads) {
            beside |= climbs(ahead, y[0]);
        }
        if (!climbs && !beside) {
            return Map.of();
        }
        Map<BlockPos, Integer> extra = new HashMap<>();
        for (BlockPos cell : body) {
            double minX = cell.getX();
            double minZ = cell.getZ();
            double steepest = 0;
            double highest = Double.NEGATIVE_INFINITY;
            for (int i = 0; i <= count; i++) {
                double dx = Math.max(0, Math.max(minX - x[i], x[i] - minX - 1));
                double dz = Math.max(0, Math.max(minZ - z[i], z[i] - minZ - 1));
                double distance = Math.hypot(dx, dz);
                if (distance <= PITCH_REACH) {
                    steepest = Math.max(steepest, grade[i]);
                }
                if (distance <= HEIGHT_REACH) {
                    highest = Math.max(highest, y[i]);
                }
            }
            if (steepest <= FLAT || highest == Double.NEGATIVE_INFINITY) {
                continue;
            }
            double top = highest + (up + 1) * Math.sqrt(1 + steepest * steepest);
            int rows = (int) Math.ceil(top - TOLERANCE) - (cell.getY() + up + 1);
            if (rows > 0) {
                extra.put(cell.immutable(), rows);
            }
        }
        Long2ObjectOpenHashMap<BlockPos> owners = new Long2ObjectOpenHashMap<>();
        for (Map.Entry<BlockPos, List<BlockPos>> entry : columns.entrySet()) {
            BlockPos seed = entry.getKey().immutable();
            owners.put(column(seed.getX(), seed.getZ()), seed);
            for (BlockPos side : entry.getValue()) {
                owners.putIfAbsent(column(side.getX(), side.getZ()), seed);
            }
        }
        Long2DoubleOpenHashMap tops = new Long2DoubleOpenHashMap();
        double[][] corners = new double[8][3];
        Path main = new Path(curve, x, y, z, backs.getFirst(), aheads.getFirst());
        Path[][] paths = new Path[backs.size()][aheads.size()];
        paths[0][0] = main;
        int[] backShared = new int[backs.size()];
        for (int i = 1; i < backs.size(); i++) {
            backShared[i] = shared(backs.get(i).reversed(), backs.getFirst().reversed());
        }
        int[] aheadShared = new int[aheads.size()];
        for (int j = 1; j < aheads.size(); j++) {
            aheadShared[j] = shared(aheads.get(j), aheads.getFirst());
        }
        for (double[] carriage : CARRIAGES) {
            double span = carriage[0];
            double overhang = carriage[1];
            int both = main.length < span + 2 * WHEELS ? BOTH : 0;
            for (int i = 0; i < backs.size(); i++) {
                for (int j = 0; j < aheads.size(); j++) {
                    int zones = i == 0 && j == 0 ? EVERY : (j == 0 ? BEFORE : 0) | (i == 0 ? AFTER : 0) | both;
                    if (zones == 0) {
                        continue;
                    }
                    if (paths[i][j] == null) {
                        paths[i][j] = new Path(curve, x, y, z, backs.get(i), aheads.get(j));
                    }
                    Path path = paths[i][j];
                    double from = i == 0 && j == 0 ? Double.POSITIVE_INFINITY : i == 0 ? Double.NEGATIVE_INFINITY : path.backFrom(backShared[i]);
                    double to = j == 0 ? Double.POSITIVE_INFINITY : path.aheadTo(aheadShared[j]);
                    ride(path, span, overhang, up + 1, owners, tops, corners, main.length, zones, from, to);
                }
            }
        }
        for (Long2DoubleMap.Entry entry : tops.long2DoubleEntrySet()) {
            BlockPos seed = owners.get(entry.getLongKey());
            int base = seed.getY() + up + 1;
            double top = entry.getDoubleValue();
            if (top > base + FLAT) {
                int rows = (int) Math.ceil(top + MARGIN - TOLERANCE) - base;
                if (rows > 0) {
                    extra.merge(seed, rows, Math::max);
                }
            }
        }
        return extra;
    }

    private static int shared(List<Vec3> route, List<Vec3> first) {
        int n = 0;
        while (n < route.size() && n < first.size() && route.get(n).equals(first.get(n))) {
            n++;
        }
        return n;
    }

    private static boolean climbs(List<Vec3> points, double level) {
        for (Vec3 point : points) {
            if (Math.abs(point.y - level) > FLAT) {
                return true;
            }
        }
        return false;
    }

    private static void ride(Path path, double span, double overhang, double height, Long2ObjectOpenHashMap<BlockPos> owners,
                             Long2DoubleOpenHashMap tops, double[][] corners, double placement, int zones, double from, double to) {
        double[] a = new double[3];
        double[] b = new double[3];
        double[] rear = new double[3];
        double[] front = new double[3];
        for (double at = Math.floor((path.first - (span + 2 * overhang + 2 * WHEELS + 1)) / STEP) * STEP; at <= path.last + overhang + WHEELS + 1;
             at += STEP) {
            boolean back = at < WHEELS;
            boolean ahead = at + span + WHEELS > placement;
            int zone = back ? ahead ? BOTH : BEFORE : ahead ? AFTER : MIDDLE;
            if ((zones & zone) == 0 || at - WHEELS >= from && at + span + WHEELS <= to) {
                continue;
            }
            path.at(at - WHEELS, a);
            path.at(at + WHEELS, b);
            for (int k = 0; k < 3; k++) {
                rear[k] = (a[k] + b[k]) / 2;
            }
            double ux;
            double uy;
            double uz;
            if (span > 0) {
                path.at(at + span - WHEELS, a);
                path.at(at + span + WHEELS, b);
                for (int k = 0; k < 3; k++) {
                    front[k] = (a[k] + b[k]) / 2;
                }
                ux = front[0] - rear[0];
                uy = front[1] - rear[1];
                uz = front[2] - rear[2];
            } else {
                System.arraycopy(rear, 0, front, 0, 3);
                ux = b[0] - a[0];
                uy = b[1] - a[1];
                uz = b[2] - a[2];
            }
            double length = Math.sqrt(ux * ux + uy * uy + uz * uz);
            double flat = Math.hypot(ux, uz);
            if (length < FLAT || flat < FLAT) {
                continue;
            }
            ux /= length;
            uy /= length;
            uz /= length;
            double wx = -uz / Math.hypot(ux, uz);
            double wz = ux / Math.hypot(ux, uz);
            double nx = -uy * wz;
            double ny = ux * wz - uz * wx;
            double nz = uy * wx;
            if (ny < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            double minZ = Double.MAX_VALUE;
            double maxZ = -Double.MAX_VALUE;
            double maxY = -Double.MAX_VALUE;
            for (int n = 0; n < 8; n++) {
                double[] end = (n & 1) == 0 ? rear : front;
                double along = (n & 1) == 0 ? -overhang : overhang;
                double up = (n >> 1 & 1) == 0 ? 1 - PIVOT : height - PIVOT;
                double side = (n >> 2 & 1) == 0 ? -0.5 : 0.5;
                corners[n][0] = end[0] + ux * along + nx * up + wx * side;
                corners[n][1] = end[1] + PIVOT + uy * along + ny * up;
                corners[n][2] = end[2] + uz * along + nz * up + wz * side;
                minX = Math.min(minX, corners[n][0]);
                maxX = Math.max(maxX, corners[n][0]);
                minZ = Math.min(minZ, corners[n][2]);
                maxZ = Math.max(maxZ, corners[n][2]);
                maxY = Math.max(maxY, corners[n][1]);
            }
            boolean level = uy == 0;
            for (int cx = (int) Math.floor(minX); cx <= (int) Math.floor(maxX); cx++) {
                for (int cz = (int) Math.floor(minZ); cz <= (int) Math.floor(maxZ); cz++) {
                    long key = column(cx, cz);
                    BlockPos owner = owners.get(key);
                    if (owner == null || level && maxY <= owner.getY() + height + FLAT / 2) {
                        continue;
                    }
                    double top = top(corners, cx, cz);
                    if (top > -Double.MAX_VALUE && (!tops.containsKey(key) || top > tops.get(key))) {
                        tops.put(key, top);
                    }
                }
            }
        }
    }

    private static double top(double[][] corners, int cx, int cz) {
        double top = -Double.MAX_VALUE;
        double x0 = cx;
        double x1 = cx + 1;
        double z0 = cz;
        double z1 = cz + 1;
        for (double[] c : corners) {
            if (c[0] >= x0 && c[0] <= x1 && c[2] >= z0 && c[2] <= z1) {
                top = Math.max(top, c[1]);
            }
        }
        for (int[] edge : EDGES) {
            double[] p = corners[edge[0]];
            double[] q = corners[edge[1]];
            for (double plane : new double[]{x0, x1}) {
                if ((p[0] - plane) * (q[0] - plane) <= 0 && Math.abs(q[0] - p[0]) > 1.0E-12) {
                    double s = (plane - p[0]) / (q[0] - p[0]);
                    double z = p[2] + s * (q[2] - p[2]);
                    if (z >= z0 && z <= z1) {
                        top = Math.max(top, p[1] + s * (q[1] - p[1]));
                    }
                }
            }
            for (double plane : new double[]{z0, z1}) {
                if ((p[2] - plane) * (q[2] - plane) <= 0 && Math.abs(q[2] - p[2]) > 1.0E-12) {
                    double s = (plane - p[2]) / (q[2] - p[2]);
                    double x = p[0] + s * (q[0] - p[0]);
                    if (x >= x0 && x <= x1) {
                        top = Math.max(top, p[1] + s * (q[1] - p[1]));
                    }
                }
            }
        }
        double[] o = corners[0];
        for (double x : new double[]{x0, x1}) {
            for (double z : new double[]{z0, z1}) {
                double low = -Double.MAX_VALUE;
                double high = Double.MAX_VALUE;
                boolean inside = true;
                for (int axis : new int[]{1, 2, 4}) {
                    double ax = corners[axis][0] - o[0];
                    double ay = corners[axis][1] - o[1];
                    double az = corners[axis][2] - o[2];
                    double square = ax * ax + ay * ay + az * az;
                    double base = ((x - o[0]) * ax - o[1] * ay + (z - o[2]) * az) / square;
                    double slope = ay / square;
                    if (Math.abs(slope) < 1.0E-12) {
                        if (base < 0 || base > 1) {
                            inside = false;
                        }
                        continue;
                    }
                    double from = -base / slope;
                    double to = (1 - base) / slope;
                    low = Math.max(low, Math.min(from, to));
                    high = Math.min(high, Math.max(from, to));
                }
                if (inside && low <= high) {
                    top = Math.max(top, high);
                }
            }
        }
        return top;
    }

    private static long column(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private static final class Path {
        private final double[] x;
        private final double[] y;
        private final double[] z;
        private final double[] distance;
        private final double first;
        private final double last;
        private final double length;
        private final int head;
        private final int tail;
        private final double[] start;
        private final double[] end;

        private Path(@Nullable BezierConnection curve, double[] px, double[] py, double[] pz, List<Vec3> back, List<Vec3> ahead) {
            int before = back.size();
            int after = ahead.size();
            int count = before + px.length + after;
            x = new double[count];
            y = new double[count];
            z = new double[count];
            for (int i = 0; i < before; i++) {
                Vec3 point = back.get(i);
                x[i] = point.x;
                y[i] = point.y;
                z[i] = point.z;
            }
            System.arraycopy(px, 0, x, before, px.length);
            System.arraycopy(py, 0, y, before, py.length);
            System.arraycopy(pz, 0, z, before, pz.length);
            for (int i = 0; i < after; i++) {
                Vec3 point = ahead.get(i);
                int at = before + px.length + i;
                x[at] = point.x;
                y[at] = point.y;
                z[at] = point.z;
            }
            distance = new double[count];
            for (int i = before + 1; i < count; i++) {
                distance[i] = distance[i - 1] + span(i - 1, i);
            }
            for (int i = before - 1; i >= 0; i--) {
                distance[i] = distance[i + 1] - span(i, i + 1);
            }
            first = distance[0];
            last = distance[count - 1];
            head = before;
            tail = before + px.length - 1;
            length = distance[tail];
            start = before == 0 && curve != null ? unit(curve.axes.getFirst(), 1) : towards(0, 1);
            end = after == 0 && curve != null ? unit(curve.axes.getSecond(), -1) : towards(count - 2, count - 1);
        }

        private double backFrom(int shared) {
            return distance[head - shared];
        }

        private double aheadTo(int shared) {
            return distance[tail + shared];
        }

        private double span(int from, int to) {
            double dx = x[to] - x[from];
            double dy = y[to] - y[from];
            double dz = z[to] - z[from];
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        private double[] towards(int from, int to) {
            double length = Math.max(FLAT, span(from, to));
            return new double[]{(x[to] - x[from]) / length, (y[to] - y[from]) / length, (z[to] - z[from]) / length};
        }

        private static double[] unit(Vec3 axis, double sign) {
            double length = Math.max(FLAT, axis.length());
            return new double[]{sign * axis.x / length, sign * axis.y / length, sign * axis.z / length};
        }

        private void at(double along, double[] out) {
            int last = x.length - 1;
            if (along <= first) {
                double beyond = along - first;
                out[0] = x[0] + start[0] * beyond;
                out[1] = y[0] + start[1] * beyond;
                out[2] = z[0] + start[2] * beyond;
                return;
            }
            if (along >= this.last) {
                double beyond = along - this.last;
                out[0] = x[last] + end[0] * beyond;
                out[1] = y[last] + end[1] * beyond;
                out[2] = z[last] + end[2] * beyond;
                return;
            }
            int low = 0;
            int high = last;
            while (high - low > 1) {
                int mid = (low + high) >>> 1;
                if (distance[mid] <= along) {
                    low = mid;
                } else {
                    high = mid;
                }
            }
            double span = distance[high] - distance[low];
            double f = span > 0 ? (along - distance[low]) / span : 0;
            out[0] = x[low] + f * (x[high] - x[low]);
            out[1] = y[low] + f * (y[high] - y[low]);
            out[2] = z[low] + f * (z[high] - z[low]);
        }
    }
}
