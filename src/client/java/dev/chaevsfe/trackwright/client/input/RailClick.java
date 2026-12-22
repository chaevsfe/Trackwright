package dev.chaevsfe.trackwright.client.input;

import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackBlockOutline.BezierPointSelection;
import dev.chaevsfe.trackwright.client.guide.RailSplitPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.InputEvent;

public final class RailClick {
    private static final double SERVER_SLACK = 1.0;

    private RailClick() {
    }

    public static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator() || mc.level == null || mc.hitResult == null) {
            return;
        }
        RailSplitPreview.countUse();
        if (event.isCanceled()) {
            return;
        }
        BezierPointSelection curve = TrackBlockOutline.result;
        if (RailSplitPreview.holding(player) || curve != null && !CreateClickFirst.contraptionHit(mc) && RailSplitPreview.beforeUseItem(mc, player, curve)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    public static boolean reaches(LocalPlayer player, BlockPos cell) {
        return player.canInteractWithBlock(cell, SERVER_SLACK) && player.level().getWorldBorder().isWithinBounds(cell);
    }

    public static void use(Minecraft mc, LocalPlayer player, BlockHitResult hit) {
        if (mc.gameMode == null) {
            return;
        }
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
        ItemStack held = player.getMainHandItem();
        int count = held.getCount();
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        held.setCount(count);
        player.swing(InteractionHand.MAIN_HAND);
    }

    public static void say(LocalPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }
}
