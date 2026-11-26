package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.content.trains.track.TrackBlock;
import dev.chaevsfe.trackwright.track.BridgeSplit;
import dev.chaevsfe.trackwright.track.PlacementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TrackBlock.class)
public abstract class TrackBlockMixin {
    @ModifyReturnValue(method = "getStateForPlacement", at = @At("RETURN"))
    private BlockState trackwright$keepClearOfStraights(BlockState state, @Local(argsOnly = true) BlockPlaceContext context) {
        return PlacementRules.guardSinglePlacement(state, context);
    }

    @Inject(method = "setPlacedBy", at = @At("TAIL"))
    private void trackwright$splitStraight(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack, CallbackInfo ci) {
        BridgeSplit.placed(level, pos, state, placer, stack);
    }
}
