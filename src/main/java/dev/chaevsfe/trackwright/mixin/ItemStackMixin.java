package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.chaevsfe.trackwright.track.BridgeSplit;
import dev.chaevsfe.trackwright.undo.UndoJournal;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult trackwright$trackUse(UseOnContext context, Operation<InteractionResult> original) {
        BridgeSplit.enter(context);
        try {
            return original.call(context);
        } finally {
            BridgeSplit.leave();
        }
    }

    @Inject(method = "useOn", at = @At("RETURN"))
    private void trackwright$splitAfterPlace(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        UndoJournal.neighboursUpdated(context);
        BridgeSplit.used(context, cir.getReturnValue());
    }
}
