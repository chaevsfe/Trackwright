package dev.chaevsfe.trackwright.client.guide;

import com.zurrtum.create.client.catnip.outliner.Outliner;
import com.zurrtum.create.client.content.trains.track.TrackBlockOutline;
import com.zurrtum.create.client.content.trains.track.TrackBlockOutline.BezierPointSelection;
import com.zurrtum.create.content.trains.track.BezierConnection;
import com.zurrtum.create.content.trains.track.TrackBlockEntity;
import dev.chaevsfe.trackwright.client.input.CreateClickFirst;
import dev.chaevsfe.trackwright.client.input.RailClick;
import dev.chaevsfe.trackwright.config.RemoteSettings;
import dev.chaevsfe.trackwright.track.RailSplit;
import dev.chaevsfe.trackwright.track.TrackItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class RailSplitPreview {
    private static final int SETTLE_TICKS = 40;
    private static final String OUTLINE = "trackwright_rail_split";
    private static final int READY_COLOR = 0x5AC8FA;
    private static final int PROBLEM_COLOR = 0xEA5C2B;
    private static final double RAIL_MIDDLE = 1 / 8.0;
    private static final double SEGMENT = 0.5;

    private static int usesThisPress;
    private static boolean answered;
    private static @Nullable BlockPos clicked;
    private static int settleTicks;
    private static List<Component> lines = List.of();

    private record Aimed(BlockPos cell, RailSplit.Verdict verdict) {
    }

    private RailSplitPreview() {
    }

    public static void reset() {
        usesThisPress = 0;
        answered = false;
        clicked = null;
        settleTicks = 0;
        lines = List.of();
    }

    public static boolean holding(LocalPlayer player) {
        ItemStack held = player.getMainHandItem();
        return answered && (held.isEmpty() || TrackItems.isTrack(held));
    }

    public static void countUse() {
        usesThisPress++;
    }

    public static boolean beforeUseItem(Minecraft mc, LocalPlayer player, BezierPointSelection curve) {
        Aimed aimed = usesThisPress > 1 ? null : aimed(mc, player, curve);
        if (aimed == null) {
            return false;
        }
        answered = true;
        if (aimed.verdict() == RailSplit.Verdict.READY) {
            clicked = aimed.cell();
            settleTicks = SETTLE_TICKS;
            RailClick.use(mc, player, RailSplit.hit(aimed.cell()));
        } else if (!settling(aimed)) {
            RailClick.say(player, problem(aimed.verdict()));
        }
        return true;
    }

    public static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) {
            usesThisPress = 0;
            answered = false;
        }
        if (settleTicks > 0 && --settleTicks == 0) {
            clicked = null;
        }
        lines = List.of();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || player.isSpectator()) {
            return;
        }
        Aimed aimed = aimed(mc, player, TrackBlockOutline.result);
        if (aimed == null || settling(aimed) || CreateClickFirst.contraptionHit(mc)) {
            return;
        }
        boolean ready = aimed.verdict() == RailSplit.Verdict.READY;
        Outliner.getInstance().showAABB(OUTLINE, new AABB(aimed.cell()).inflate(1 / 64.0))
            .colored(ready ? READY_COLOR : PROBLEM_COLOR)
            .disableLineNormals()
            .lineWidth(1 / 16f);
        Component title = Component.translatable("trackwright.guide.title").withStyle(ChatFormatting.GOLD);
        lines = ready
            ? List.of(title, Component.translatable("trackwright.guide.rail_split").withStyle(ChatFormatting.GRAY),
                Component.translatable("trackwright.guide.rail_split_no_undo").withStyle(ChatFormatting.GRAY))
            : List.of(title, problem(aimed.verdict()));
    }

    public static List<Component> lines() {
        return lines;
    }

    private static MutableComponent problem(RailSplit.Verdict verdict) {
        String key = verdict == RailSplit.Verdict.ACROSS ? "trackwright.guide.rail_split_across" : "trackwright.guide.rail_split_taken";
        return Component.translatable(key).withStyle(ChatFormatting.YELLOW);
    }

    private static boolean settling(Aimed aimed) {
        return aimed.verdict() == RailSplit.Verdict.TAKEN && aimed.cell().equals(clicked);
    }

    private static Vec3 underCrosshair(LocalPlayer player, BezierPointSelection curve) {
        Vec3 anchor = curve.vec();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double distance = (anchor.y + RAIL_MIDDLE - eye.y) / look.y;
        double along = eye.add(look.scale(distance)).subtract(anchor).dot(curve.direction());
        return distance > 0 && Math.abs(along) <= SEGMENT ? anchor.add(curve.direction().scale(along)) : anchor;
    }

    private static @Nullable Aimed aimed(Minecraft mc, LocalPlayer player, @Nullable BezierPointSelection curve) {
        if (curve == null || mc.level == null || player.isShiftKeyDown() || !player.mayBuild() || !RemoteSettings.splitsStraights()) {
            return null;
        }
        TrackBlockEntity track = curve.blockEntity();
        BezierConnection connection = track.isRemoved() ? null : track.getConnections().get(curve.loc().curveTarget());
        ItemStack held = player.getMainHandItem();
        if (connection == null || !RailSplit.matches(held, connection)) {
            return null;
        }
        RailSplit.Target target = RailSplit.target(connection, underCrosshair(player, curve));
        if (target == null || !RailClick.reaches(player, target.cell())) {
            return null;
        }
        return new Aimed(target.cell(), RailSplit.judge(mc.level, player, held, target));
    }
}
