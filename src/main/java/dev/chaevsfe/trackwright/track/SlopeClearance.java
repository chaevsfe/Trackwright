package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public final class SlopeClearance {
    private static final double HEIGHT_REACH = 0.5;
    private static final double PITCH_REACH = 3.0;
    private static final double TOLERANCE = 0.02;
    private static final double FLAT = 1.0E-6;
    private static final int SAMPLES_PER_BLOCK = 16;

    private SlopeClearance() {
    }

    public static Map<BlockPos, Integer> extraRows(BezierConnection curve, Collection<BlockPos> cells, int up) {
        if (cells.isEmpty()) {
            return Map.of();
        }
        int count = Math.max(2, (int) Math.ceil(curve.getLength() * SAMPLES_PER_BLOCK));
        double[] x = new double[count + 1];
        double[] y = new double[count + 1];
        double[] z = new double[count + 1];
        for (int i = 0; i <= count; i++) {
            Vec3 point = curve.getPosition(i / (double) count);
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
            grade[i] = run > FLAT ? Math.abs(y[to] - y[from]) / run : 0;
            climbs |= grade[i] > FLAT;
        }
        if (!climbs) {
            return Map.of();
        }
        Map<BlockPos, Integer> extra = new HashMap<>();
        for (BlockPos cell : cells) {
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
        return extra;
    }
}
