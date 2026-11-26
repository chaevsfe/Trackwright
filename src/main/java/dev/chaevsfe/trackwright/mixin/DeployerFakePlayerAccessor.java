package dev.chaevsfe.trackwright.mixin;

import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import net.minecraft.core.BlockPos;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DeployerFakePlayer.class)
public interface DeployerFakePlayerAccessor {
    @Accessor("blockBreakingProgress")
    Pair<BlockPos, Float> trackwright$blockBreakingProgress();

    @Accessor("blockBreakingProgress")
    void trackwright$setBlockBreakingProgress(Pair<BlockPos, Float> progress);
}
