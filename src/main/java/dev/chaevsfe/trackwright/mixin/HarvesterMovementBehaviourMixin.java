package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.actors.harvester.HarvesterMovementBehaviour;
import dev.chaevsfe.trackwright.markers.Markers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HarvesterMovementBehaviour.class)
public abstract class HarvesterMovementBehaviourMixin {
    @ModifyReturnValue(
        method = "isValidCrop(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
        at = @At("RETURN")
    )
    private boolean trackwright$skipMarkedCrops(boolean original, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        return original && !Markers.keeps(level, pos);
    }

    @ModifyReturnValue(
        method = "isValidOther(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
        at = @At("RETURN")
    )
    private boolean trackwright$skipMarkedPlants(boolean original, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        return original && !Markers.keeps(level, pos);
    }
}
