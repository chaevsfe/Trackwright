package dev.chaevsfe.trackwright.actors;

import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import dev.chaevsfe.trackwright.config.ServerConfig;
import dev.chaevsfe.trackwright.markers.Markers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.tuple.Pair;

public final class DeployerPunches {
    private static boolean onTrain;

    private DeployerPunches() {
    }

    public static void run(boolean train, Runnable action) {
        boolean before = onTrain;
        onTrain = train;
        try {
            action.run();
        } finally {
            onTrain = before;
        }
    }

    public static boolean spares(ServerLevel level, BlockPos pos) {
        if (Markers.keeps(level, pos)) {
            return true;
        }
        return onTrain && ServerConfig.get().protectTrackEquipment() && TrainActors.isTrackEquipment(level, pos, level.getBlockState(pos));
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
