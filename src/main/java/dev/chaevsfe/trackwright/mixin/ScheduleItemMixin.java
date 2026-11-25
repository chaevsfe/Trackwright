package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.content.trains.schedule.ScheduleItem;
import dev.chaevsfe.trackwright.schedule.ScheduleViews;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ScheduleItem.class)
public abstract class ScheduleItemMixin {
    @WrapOperation(
        method = "createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/RegistryFriendlyByteBuf;)Lcom/zurrtum/create/content/trains/schedule/ScheduleMenu;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/codec/StreamCodec;encode(Ljava/lang/Object;Ljava/lang/Object;)V"),
        require = 1,
        allow = 1
    )
    private void trackwright$showStepsWithoutTrackwright(
        StreamCodec<Object, Object> codec,
        Object buffer,
        Object stack,
        Operation<Void> original,
        @Local(argsOnly = true) Player player
    ) {
        if (player instanceof ServerPlayer serverPlayer && stack instanceof ItemStack held) {
            original.call(codec, buffer, ScheduleViews.view(serverPlayer, held));
            return;
        }
        original.call(codec, buffer, stack);
    }
}
