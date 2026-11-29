package dev.chaevsfe.trackwright.client.guide;

import com.zurrtum.create.content.trains.track.BezierConnection;
import com.zurrtum.create.content.trains.track.ITrackBlock;
import com.zurrtum.create.content.trains.track.TrackBlockEntity;
import com.zurrtum.create.content.trains.track.TrackPlacement.PlacementInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class JointPreview {
    private static final double OPPOSITE = -1 + 1 / 64.0;

    private JointPreview() {
    }

    public enum Join {
        NONE,
        SMOOTH,
        HOLD
    }

    public static Join of(@Nullable Level level, PlacementInfo info, PlanExtras extras) {
        BezierConnection curve = info.curve;
        if (level == null || !info.valid || curve == null || !climbs(curve)) {
            return Join.NONE;
        }
        boolean hold = false;
        for (boolean first : new boolean[] {true, false}) {
            int extent = first ? info.end1Extent : info.end2Extent;
            if (extent == 0) {
                if (grades(level, curve, first)) {
                    return Join.SMOOTH;
                }
                continue;
            }
            PlacementInfo other = extras.other();
            if (extras.maximised() || other == null || !other.valid || other.curve == null) {
                continue;
            }
            int otherExtent = first ? other.end1Extent : other.end2Extent;
            if (otherExtent == 0 && climbs(other.curve) && grades(level, other.curve, first)) {
                hold = true;
            }
        }
        return hold ? Join.HOLD : Join.NONE;
    }

    private static boolean climbs(BezierConnection curve) {
        return curve.starts.getFirst().y != curve.starts.getSecond().y;
    }

    private static boolean grades(Level level, BezierConnection curve, boolean first) {
        BlockPos pos = curve.bePositions.get(first);
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ITrackBlock track)) {
            return false;
        }
        List<Vec3> axes = track.getTrackAxes(level, pos, state);
        if (axes.size() != 1 || axes.getFirst().y != 0) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof TrackBlockEntity entity) || entity.boundLocation != null || entity.isTilted()) {
            return false;
        }
        Vec3 newStart = curve.starts.get(first);
        Vec3 newFar = curve.starts.get(!first);
        Vec3 newAxis = curve.axes.get(first).normalize();
        BezierConnection existing = null;
        for (BezierConnection connection : entity.getConnections().values()) {
            if (connection.starts.getFirst().y == connection.starts.getSecond().y) {
                continue;
            }
            if (existing != null) {
                return false;
            }
            existing = connection;
        }
        if (existing == null || existing.axes.getFirst().normalize().dot(newAxis) > OPPOSITE) {
            return false;
        }
        Vec3 oldStart = existing.starts.getFirst();
        Vec3 oldFar = existing.starts.getSecond();
        boolean newLow = newFar.y <= oldFar.y;
        Vec3 lowStart = newLow ? newStart : oldStart;
        Vec3 lowFar = newLow ? newFar : oldFar;
        Vec3 highStart = newLow ? oldStart : newStart;
        Vec3 highFar = newLow ? oldFar : newFar;
        return lowFar.y <= lowStart.y && highFar.y >= highStart.y;
    }
}
