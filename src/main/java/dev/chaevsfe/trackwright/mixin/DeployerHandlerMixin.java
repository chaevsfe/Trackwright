package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.content.kinetics.deployer.DeployerHandler;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import dev.chaevsfe.trackwright.actors.DeployerPunches;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeployerHandler.class)
public abstract class DeployerHandlerMixin {
    @WrapOperation(
        method = "activateInner(Lcom/zurrtum/create/content/kinetics/deployer/DeployerPlayer;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lcom/zurrtum/create/content/kinetics/deployer/DeployerBlockEntity$Mode;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;mayInteract(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)Z"),
        require = 1,
        allow = 1
    )
    private static boolean trackwright$sparePunchedBlocks(ServerLevel level, Entity entity, BlockPos pos, Operation<Boolean> original) {
        if (!original.call(level, entity, pos)) {
            return false;
        }
        if (!DeployerPunches.spares(level, pos)) {
            return true;
        }
        DeployerPunches.forgetProgress(level, entity);
        return false;
    }

    @Inject(
        method = "tryHarvestBlock(Lcom/zurrtum/create/content/kinetics/deployer/DeployerPlayer;Lnet/minecraft/server/level/ServerPlayerGameMode;Lnet/minecraft/core/BlockPos;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void trackwright$spareHarvestedBlocks(DeployerPlayer player, ServerPlayerGameMode gameMode, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (DeployerPunches.spares(player.cast().level(), pos)) {
            cir.setReturnValue(false);
        }
    }
}
