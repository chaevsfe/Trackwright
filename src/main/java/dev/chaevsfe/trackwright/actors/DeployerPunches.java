package dev.chaevsfe.trackwright.actors;

import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import dev.chaevsfe.trackwright.markers.Markers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.tuple.Pair;

public final class DeployerPunches {
    private DeployerPunches() {
    }

    public static boolean spares(ServerLevel level, BlockPos pos) {
        return Markers.keeps(level, pos);
    }

    public static void forgetProgress(ServerLevel level, Entity entity) {
        if (!(entity instanceof DeployerPlayer deployer)) {
            return;
        }
        Pair<BlockPos, Float> progress = deployer.getBlockBreakingProgress();
        if (progress != null) {
            level.destroyBlockProgress(entity.getId(), progress.getKey(), -1);
            deployer.setBlockBreakingProgress(null);
        }
    }
}
