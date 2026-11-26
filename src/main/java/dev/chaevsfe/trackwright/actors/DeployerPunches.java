package dev.chaevsfe.trackwright.actors;

import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import dev.chaevsfe.trackwright.config.ServerConfig;
import dev.chaevsfe.trackwright.markers.Markers;
import dev.chaevsfe.trackwright.mixin.DeployerFakePlayerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.apache.commons.lang3.tuple.Pair;

public final class DeployerPunches {
    private static boolean onTrain;

    private DeployerPunches() {
    }

    public static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, false, PlayerInteractEvent.LeftClickBlock.class, DeployerPunches::onLeftClickBlock);
        game.addListener(EventPriority.HIGHEST, false, BlockEvent.BreakEvent.class, DeployerPunches::onBreak);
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

    public static void forgetProgress(ServerLevel level, DeployerFakePlayer deployer) {
        DeployerFakePlayerAccessor access = (DeployerFakePlayerAccessor) deployer;
        Pair<BlockPos, Float> progress = access.trackwright$blockBreakingProgress();
        if (progress != null) {
            level.destroyBlockProgress(deployer.getId(), progress.getKey(), -1);
            access.trackwright$setBlockBreakingProgress(null);
        }
    }

    private static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof DeployerFakePlayer deployer && event.getLevel() instanceof ServerLevel level
            && spares(level, event.getPos())) {
            forgetProgress(level, deployer);
            event.setCanceled(true);
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof DeployerFakePlayer && event.getLevel() instanceof ServerLevel level
            && spares(level, event.getPos())) {
            event.setCanceled(true);
        }
    }
}
