package dev.chaevsfe.trackwright.client.input;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public final class RailClick {
    private static final double SERVER_SLACK = 1.0;

    private RailClick() {
    }

    public static boolean reaches(LocalPlayer player, BlockPos cell) {
        return player.isWithinBlockInteractionRange(cell, SERVER_SLACK) && player.level().getWorldBorder().isWithinBounds(cell);
    }

    public static void use(Minecraft mc, LocalPlayer player, BlockHitResult hit) {
        if (mc.gameMode == null) {
            return;
        }
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
        ItemStack held = player.getMainHandItem();
        int count = held.getCount();
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        held.setCount(count);
        player.swing(InteractionHand.MAIN_HAND, held.getInteractAnimation(), false);
    }

    public static void say(LocalPlayer player, Component message) {
        player.sendOverlayMessage(message);
    }
}
