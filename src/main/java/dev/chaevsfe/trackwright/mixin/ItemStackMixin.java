package dev.chaevsfe.trackwright.mixin;

import dev.chaevsfe.trackwright.track.BridgeSplit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "useOn", at = @At("RETURN"))
    private void trackwright$splitAfterPlace(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        BridgeSplit.used(context, cir.getReturnValue());
    }
}
