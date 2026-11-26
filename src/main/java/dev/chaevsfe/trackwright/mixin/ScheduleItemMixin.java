package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.schedule.ScheduleItem;
import dev.chaevsfe.trackwright.schedule.ScheduleViews;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.OptionalInt;
import java.util.function.Consumer;

@Mixin(ScheduleItem.class)
public abstract class ScheduleItemMixin {
    @WrapOperation(
        method = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;"),
        require = 1,
        allow = 1
    )
    private OptionalInt trackwright$showStepsWithoutTrackwright(
        Player player,
        MenuProvider provider,
        Consumer<RegistryFriendlyByteBuf> writer,
        Operation<OptionalInt> original,
        @Local ItemStack held
    ) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return original.call(player, provider, writer);
        }
        Consumer<RegistryFriendlyByteBuf> shown = buffer -> {
            ItemStack view = ScheduleViews.view(serverPlayer, held);
            if (view == held) {
                writer.accept(buffer);
            } else {
                ItemStack.STREAM_CODEC.encode(buffer, view);
            }
        };
        return original.call(player, provider, shown);
    }
}
