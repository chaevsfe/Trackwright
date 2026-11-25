package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.content.contraptions.behaviour.MovementContext;
import com.zurrtum.create.content.kinetics.deployer.DeployerBlockEntity;
import com.zurrtum.create.content.kinetics.deployer.DeployerMovementBehaviour;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import dev.chaevsfe.trackwright.actors.DeployerPunches;
import dev.chaevsfe.trackwright.actors.TrainActors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DeployerMovementBehaviour.class)
public abstract class DeployerMovementBehaviourMixin {
    @WrapOperation(
        method = "activate(Lcom/zurrtum/create/content/contraptions/behaviour/MovementContext;Lnet/minecraft/core/BlockPos;Lcom/zurrtum/create/content/kinetics/deployer/DeployerPlayer;Lcom/zurrtum/create/content/kinetics/deployer/DeployerBlockEntity$Mode;)V",
        at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/kinetics/deployer/DeployerHandler;activate(Lcom/zurrtum/create/content/kinetics/deployer/DeployerPlayer;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lcom/zurrtum/create/content/kinetics/deployer/DeployerBlockEntity$Mode;)V"),
        require = 1,
        allow = 1
    )
    private void trackwright$activateOnTrain(
        DeployerPlayer player,
        Vec3 vec,
        BlockPos pos,
        Vec3 facing,
        DeployerBlockEntity.Mode mode,
        Operation<Void> original,
        @Local(argsOnly = true) MovementContext context
    ) {
        DeployerPunches.run(TrainActors.onTrain(context), () -> original.call(player, vec, pos, facing, mode));
    }
}
