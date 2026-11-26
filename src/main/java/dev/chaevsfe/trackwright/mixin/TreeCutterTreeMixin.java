package dev.chaevsfe.trackwright.mixin;

import com.simibubi.create.content.kinetics.saw.TreeCutter;
import dev.chaevsfe.trackwright.markers.Markers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.BiConsumer;

@Mixin(TreeCutter.Tree.class)
public abstract class TreeCutterTreeMixin {
    @Shadow
    @Final
    private List<BlockPos> logs;

    @Shadow
    @Final
    private List<BlockPos> leaves;

    @Shadow
    @Final
    private List<BlockPos> attachments;

    @Inject(
        method = "destroyBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Ljava/util/function/BiConsumer;)V",
        at = @At("HEAD")
    )
    private void trackwright$keepMarkedBlocks(Level level, ItemStack toDamage, @Nullable Player player, BiConsumer<BlockPos, ItemStack> drop, CallbackInfo ci) {
        Markers.removeKept(level, attachments);
        Markers.removeKept(level, logs);
        Markers.removeKept(level, leaves);
    }
}
