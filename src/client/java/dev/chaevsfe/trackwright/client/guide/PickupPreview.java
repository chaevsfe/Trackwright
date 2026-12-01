package dev.chaevsfe.trackwright.client.guide;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllSpecialTextures;
import com.simibubi.create.AllTags.AllBlockTags;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackBlockOutline.BezierPointSelection;
import com.simibubi.create.content.trains.track.TrackPlacement.ConnectingFrom;
import dev.chaevsfe.trackwright.client.input.CreateClickFirst;
import dev.chaevsfe.trackwright.config.RemoteSettings;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import dev.chaevsfe.trackwright.network.PickupPayload;
import dev.chaevsfe.trackwright.track.CurvePickup;
import dev.chaevsfe.trackwright.track.PickupMessages;
import dev.chaevsfe.trackwright.track.SnrConnections;
import dev.chaevsfe.trackwright.undo.UndoMessages;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class PickupPreview {
    private static final int REPLAN_TICKS = 10;
    private static final int AWAIT_TICKS = 40;
    private static final String KEEP_OUTLINE = "trackwright_pickup_keep";
    private static final String FREE_OUTLINE = "trackwright_pickup_free";
    private static final int KEEP_COLOR = 0x5AC8FA;
    private static final int FREE_COLOR = 0xE05CC8;

    private static boolean sentWhileHeld;
    private static @Nullable BlockPos awaitKeep;
    private static int awaitTicks;
    private static @Nullable ConnectingFrom picked;
    private static @Nullable Target cachedFor;
    private static @Nullable String cachedRefusal;
    private static int age;
    private static List<Component> lines = List.of();

    public record Target(BlockPos track, BlockPos target, BlockPos keep, BlockPos free, BezierConnection connection, Vec3 aim) {
    }

    private PickupPreview() {
    }

    public static void reset() {
        sentWhileHeld = false;
        awaitKeep = null;
        awaitTicks = 0;
        picked = null;
        cachedFor = null;
        cachedRefusal = null;
        age = 0;
        lines = List.of();
    }

    public static boolean holding(LocalPlayer player) {
        return sentWhileHeld && AllBlockTags.TRACKS.matches(player.getMainHandItem());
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
        if (holding(player) || !CreateClickFirst.contraptionHit(mc) && TrackBlockOutline.result != null
            && beforeUseItem(mc, player, TrackBlockOutline.result)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    public static boolean beforeUseItem(Minecraft mc, LocalPlayer player, @Nullable BezierPointSelection curve) {
        if (!player.isShiftKeyDown() || !CurvePickup.holdsTrack(player.getMainHandItem()) || !served() || !on()) {
            return false;
        }
        Target target = target(mc, player, curve);
        if (target == null || refusal(mc, player, target) != null) {
            return false;
        }
        PacketDistributor.sendToServer(PickupPayload.of(target.track(), target.target(), target.keep(), target.aim()));
        player.swing(InteractionHand.MAIN_HAND);
        sentWhileHeld = true;
        awaitKeep = target.keep();
        awaitTicks = AWAIT_TICKS;
        picked = null;
        cachedFor = null;
        return true;
    }

    public static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) {
            sentWhileHeld = false;
        }
        lines = List.of();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || player.isSpectator()) {
            cachedFor = null;
            return;
        }
        follow(player);
        if (!player.isShiftKeyDown() || !CurvePickup.holdsTrack(player.getMainHandItem()) || CreateClickFirst.contraptionHit(mc)) {
            cachedFor = null;
            return;
        }
        Target target = target(mc, player, TrackBlockOutline.result);
        if (target == null) {
            cachedFor = null;
            return;
        }
        if (!served()) {
            lines = List.of(PickupMessages.component(PickupMessages.NEEDS_SERVER).withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!on()) {
            lines = List.of(PickupMessages.component(PickupMessages.OFF).withStyle(ChatFormatting.GRAY));
            return;
        }
        String refusal = refusal(mc, player, target);
        List<Component> found = new ArrayList<>();
        found.add(Component.translatable("trackwright.guide.pickup_title").withStyle(ChatFormatting.GOLD));
        if (refusal != null) {
            found.add(refusalLine(refusal, target).withStyle(ChatFormatting.RED));
            lines = found;
            return;
        }
        show(target);
        found.add(Component.translatable("trackwright.guide.pickup_ends").withStyle(ChatFormatting.GRAY));
        if (!player.isCreative()) {
            found.add(Component.translatable("trackwright.guide.pickup_returns", returns(mc.level, target)).withStyle(ChatFormatting.GRAY));
        }
        found.add(Component.translatable("trackwright.guide.pickup_hint").withStyle(ChatFormatting.AQUA));
        found.add(Component.translatable("trackwright.guide.pickup_aim").withStyle(ChatFormatting.GRAY));
        lines = found;
    }

    public static List<Component> lines() {
        return lines;
    }

    public static List<Component> afterLines(LocalPlayer player, ConnectingFrom from) {
        ConnectingFrom mine = picked;
        if (mine == null || !same(mine, from)) {
            return List.of();
        }
        List<Component> found = new ArrayList<>();
        if (player.isShiftKeyDown()) {
            found.add(Component.translatable("trackwright.guide.pickup_unsneak").withStyle(ChatFormatting.YELLOW));
        }
        if (UndoKey.live() && UndoKey.bound()) {
            found.add(Component.translatable("trackwright.guide.pickup_undo", Component.keybind(UndoKey.KEY_NAME).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY));
        }
        return found;
    }

    private static void follow(LocalPlayer player) {
        ConnectingFrom from = player.getMainHandItem().get(AllDataComponents.TRACK_CONNECTING_FROM);
        if (awaitKeep != null) {
            if (from != null && from.pos().equals(awaitKeep)) {
                picked = from;
                awaitKeep = null;
            } else if (--awaitTicks <= 0) {
                awaitKeep = null;
            }
        }
        if (picked != null && (from == null || !same(picked, from))) {
            picked = null;
        }
    }

    private static boolean same(ConnectingFrom a, ConnectingFrom b) {
        return a.pos().equals(b.pos()) && close(a.axis(), b.axis()) && close(a.normal(), b.normal()) && close(a.end(), b.end());
    }

    private static boolean close(Vec3 a, Vec3 b) {
        return Math.abs(a.x - b.x) <= 1e-9 && Math.abs(a.y - b.y) <= 1e-9 && Math.abs(a.z - b.z) <= 1e-9;
    }

    private static boolean served() {
        return RemoteSettings.get() != null && BoreShaping.canSend(PickupPayload.TYPE);
    }

    private static boolean on() {
        TrackwrightSettings settings = RemoteSettings.get();
        return settings != null && settings.pickUpConnections();
    }

    private static @Nullable Target target(Minecraft mc, LocalPlayer player, @Nullable BezierPointSelection curve) {
        Level level = mc.level;
        if (level == null || curve == null) {
            return null;
        }
        TrackBlockEntity track = curve.blockEntity();
        BlockPos other = curve.loc().curveTarget();
        BezierConnection connection = track.getConnections().get(other);
        if (connection == null || track.isRemoved()) {
            return null;
        }
        BlockPos pos = track.getBlockPos().immutable();
        BlockPos free = CurvePickup.freeEnd(connection, pos, other, curve.loc().segment()).immutable();
        BlockPos keep = free.equals(pos) ? other.immutable() : pos;
        return new Target(pos, other.immutable(), keep, free, connection, curve.vec());
    }

    private static @Nullable String refusal(Minecraft mc, LocalPlayer player, Target target) {
        String fresh = quick(mc.level, player, target);
        if (fresh != null) {
            return fresh;
        }
        if (cachedFor == null || !cachedFor.equals(target) || ++age >= REPLAN_TICKS) {
            cachedFor = target;
            age = 0;
            cachedRefusal = points(mc.level, target);
        }
        return cachedRefusal;
    }

    private static @Nullable String quick(Level level, LocalPlayer player, Target target) {
        if (!CurvePickup.matches(player.getMainHandItem(), target.connection())) {
            return PickupMessages.WRONG_TRACK;
        }
        if (!player.mayBuild()) {
            return PickupMessages.NOT_ALLOWED;
        }
        if (!CurvePickup.aimed(target.connection(), target.track(), target.target(), target.aim())
            || !player.canInteractWithBlock(BlockPos.containing(target.aim()), 1.0)) {
            return PickupMessages.TOO_FAR;
        }
        if (!CurvePickup.canStart(level, target.keep(), target.free())) {
            return CurvePickup.canStart(level, target.free(), target.keep()) ? PickupMessages.KEPT_END : PickupMessages.KEPT_END_BOTH;
        }
        return null;
    }

    private static @Nullable String points(Level level, Target target) {
        String kinds = CurvePickup.pointKinds(level, target.track(), target.target());
        if (kinds != null) {
            return PickupMessages.POINTS + "|" + kinds;
        }
        for (var entry : CurvePickup.partners(level, target.track(), target.target()).entrySet()) {
            for (BlockPos other : entry.getValue()) {
                String jointKinds = CurvePickup.pointKinds(level, entry.getKey(), other);
                if (jointKinds != null) {
                    return PickupMessages.POINTS_JOINT + "|" + jointKinds;
                }
            }
        }
        return null;
    }

    private static MutableComponent refusalLine(String refusal, Target target) {
        int bar = refusal.indexOf('|');
        if (bar >= 0) {
            return PickupMessages.component(refusal.substring(0, bar), CurvePickup.kindsText(refusal.substring(bar + 1)));
        }
        if (refusal.equals(PickupMessages.WRONG_TRACK)) {
            return PickupMessages.component(refusal, target.connection().getMaterial().asStack().getHoverName());
        }
        return PickupMessages.component(refusal);
    }

    private static Component returns(Level level, Target target) {
        BezierConnection paid = CurvePickup.charged(level, target.connection(), target.track(), target.target());
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(target.connection().getMaterial().asStack(paid.getTrackItemCost()));
        if (paid.hasGirder) {
            stacks.add(AllBlocks.METAL_GIRDER.asStack(paid.getGirderItemCost()));
        }
        Block casing = SnrConnections.casing(target.connection());
        if (casing != null) {
            stacks.add(new ItemStack(casing.asItem()));
        }
        MutableComponent items = UndoMessages.items(stacks);
        return items == null ? Component.empty() : items.withStyle(ChatFormatting.WHITE);
    }

    private static void show(Target target) {
        Outliner.getInstance().showAABB(KEEP_OUTLINE, new AABB(target.keep()).inflate(1 / 64.0))
            .colored(KEEP_COLOR)
            .disableLineNormals()
            .lineWidth(1 / 16f);
        Outliner.getInstance().showAABB(FREE_OUTLINE, new AABB(target.free()).inflate(1 / 64.0))
            .colored(FREE_COLOR)
            .disableLineNormals()
            .lineWidth(1 / 16f)
            .withFaceTexture(AllSpecialTextures.CHECKERED);
    }
}
