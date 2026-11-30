package dev.chaevsfe.trackwright.client.guide;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackPlacement.ConnectingFrom;
import com.simibubi.create.content.trains.track.TrackPlacement.PlacementInfo;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.infrastructure.config.CServer;
import dev.chaevsfe.trackwright.config.BoreProfile;
import dev.chaevsfe.trackwright.config.RemoteSettings;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import dev.chaevsfe.trackwright.track.BoreAccess;
import dev.chaevsfe.trackwright.track.BorePlan;
import dev.chaevsfe.trackwright.track.ConnectionLength;
import dev.chaevsfe.trackwright.track.Gap;
import dev.chaevsfe.trackwright.track.Geometry;
import dev.chaevsfe.trackwright.track.GeometryRules;
import dev.chaevsfe.trackwright.track.Messages;
import dev.chaevsfe.trackwright.track.PlacementInfoExtension;
import dev.chaevsfe.trackwright.track.PlanGeometry;
import dev.chaevsfe.trackwright.track.QuarterCircle;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class GuideLines {
    private static final Set<String> BEFORE_GEOMETRY = Set.of(
        "track.second_point",
        "track.too_far",
        "track.original_missing",
        "track.turn_start"
    );
    private static final Set<String> COST_KNOWN = Set.of("track.not_enough_tracks", "track.not_enough_pavement");
    private static final double STRAIGHT_RADIUS = 1000;
    private static final String SLOPE_TURN = "track.slope_turn";

    private GuideLines() {
    }

    public static List<Component> waiting(ConnectingFrom from, int walkCloser) {
        List<Component> lines = new ArrayList<>();
        lines.add(title());
        lines.add(line("trackwright.guide.start", position(from.pos())));
        if (walkCloser > 0) {
            lines.add(outOfReach(walkCloser));
        } else {
            lines.add(Component.translatable("trackwright.guide.aim").withStyle(ChatFormatting.GRAY));
        }
        if (WidestTurnLock.locked()) {
            lines.add(lockLine());
        }
        return lines;
    }

    private static Component lockLine() {
        return Component.translatable("trackwright.guide.lock_on", Component.keybind(WidestTurnLock.KEY_NAME).withStyle(ChatFormatting.WHITE))
            .withStyle(ChatFormatting.GRAY);
    }

    public static List<Component> undoHint() {
        return List.of(
            title(),
            Component.translatable("trackwright.guide.undo", Component.keybind(UndoKey.KEY_NAME).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY)
        );
    }

    public static Component outOfReach(int walkCloser) {
        String blocks = Integer.toString(walkCloser);
        return Component.translatable(
            walkCloser == 1 ? "trackwright.guide.out_of_reach_one" : "trackwright.guide.out_of_reach",
            Component.literal(blocks).withStyle(ChatFormatting.WHITE)
        ).withStyle(ChatFormatting.YELLOW);
    }

    public static boolean beforeGeometry(String message) {
        return BEFORE_GEOMETRY.contains(message);
    }

    public static boolean geometryFinal(PlacementInfo info) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        String message = extension.trackwright$message();
        return extension.trackwright$valid() || message != null && COST_KNOWN.contains(message);
    }

    public static List<Component> planned(ConnectingFrom from, BlockPos target, PlacementInfo info, PlanExtras extras, ItemStack tool) {
        List<Component> lines = new ArrayList<>();
        lines.add(title());
        BlockPos start = from.pos();
        lines.add(line("trackwright.guide.start", position(start)));
        boolean lockNamed = false;
        if (!start.equals(target)) {
            PlacementInfoExtension extension = (PlacementInfoExtension) info;
            boolean valid = extension.trackwright$valid();
            String message = extension.trackwright$message();
            int dx = target.getX() - start.getX();
            int dy = target.getY() - start.getY();
            int dz = target.getZ() - start.getZ();
            lines.add(line("trackwright.guide.offset", signed(dx), signed(dy), signed(dz)));
            double horizontal = Math.sqrt((double) dx * dx + (double) dz * dz);
            lines.add(counted("trackwright.guide.length", "trackwright.guide.length_one", number(horizontal)));
            Integer limit = connectionLimit();
            if (limit != null) {
                lines.add(line("trackwright.guide.reach", number(Math.sqrt(start.distSqr(target))), Integer.toString(limit)));
            }
            if (valid || message != null && !BEFORE_GEOMETRY.contains(message)) {
                addGeometry(lines, info, dx, dz);
                addVerdict(lines, info);
            }
            if (valid) {
                PlanGeometry.Climb climb = PlanGeometry.climb(extension.trackwright$curve(), dx, dy, dz);
                boolean climbs = Math.abs(climb.rise()) >= 0.05;
                if (climbs) {
                    addClimb(lines, climb);
                    addJoin(lines, info, extras);
                }
                if (extras.radius() == null) {
                    lockNamed = addShape(lines, info, extras, climbs && inLine(info, dx, dz));
                }
            }
            QuarterCircle.Judged radius = extras.radius();
            if (radius != null) {
                addRadius(lines, info, radius);
            }
            if (valid || message != null && COST_KNOWN.contains(message)) {
                lines.add(line("trackwright.guide.tracks", Integer.toString(info.requiredTracks)));
                if (info.requiredPavement > 0) {
                    lines.add(line("trackwright.guide.paving", Integer.toString(info.requiredPavement)));
                }
            }
            if (valid && extension.trackwright$bridged()) {
                int through = extension.trackwright$bridgedCells().size();
                lines.add(Component.translatable(
                    through == 1 ? "trackwright.guide.through_blocks_one" : "trackwright.guide.through_blocks",
                    Component.literal(Integer.toString(through)).withStyle(ChatFormatting.WHITE)
                ).withStyle(ChatFormatting.AQUA));
                lines.add(Component.translatable("trackwright.guide.bridge_limits").withStyle(ChatFormatting.GRAY));
            }
            Gap gap = extension.trackwright$gap();
            if (gap != null) {
                addGap(lines, gap);
            }
            addBoreAccess(lines, extension);
            BorePlan bore = extension.trackwright$bore();
            if (bore != null) {
                addBore(lines, bore, tool, !valid || bore.problem() != null);
                if (bore.water() > 0 && (bore.problem() == null || bore.problem().refusal() != BlockMiner.Refusal.WATER)) {
                    lines.add(Component.translatable("trackwright.guide.bore_water").withStyle(ChatFormatting.YELLOW));
                }
            }
            if (valid && extension.trackwright$converts()) {
                lines.add(Component.translatable("trackwright.guide.convert").withStyle(ChatFormatting.AQUA));
            }
            if (extension.trackwright$guessed()) {
                lines.add(Component.translatable("trackwright.guide.out_of_view").withStyle(ChatFormatting.YELLOW));
            }
            HeightColumn column = extras.column();
            if (column != null && !geometryFinal(info)) {
                lines.add(heights(column, target));
            }
        }
        if (extras.locked() && !lockNamed) {
            lines.add(lockLine());
        }
        Component result = result(info);
        if (result != null) {
            lines.add(result);
        }
        return lines;
    }

    private static void addGeometry(List<Component> lines, PlacementInfo info, int dx, int dz) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        double change = PlanGeometry.headingChange(extension.trackwright$axis1(), extension.trackwright$axis2());
        if (!Double.isNaN(change)) {
            if (Math.abs(change) < 0.5) {
                double sideways = PlanGeometry.sideways(extension.trackwright$axis1(), dx, dz);
                if (Double.isNaN(sideways) || Math.abs(sideways) < 0.05) {
                    lines.add(Component.translatable("trackwright.guide.turn_none").withStyle(ChatFormatting.GRAY));
                } else {
                    lines.add(counted("trackwright.guide.shift", "trackwright.guide.shift_one", number(Math.abs(sideways))));
                }
            } else {
                lines.add(line(change > 0 ? "trackwright.guide.turn_right" : "trackwright.guide.turn_left", number(Math.abs(change))));
            }
        }
        BezierConnection curve = extension.trackwright$curve();
        if (curve != null) {
            double radius = PlanGeometry.tightestRadius(curve);
            Geometry geometry = extension.trackwright$valid() ? GeometryRules.of(info) : null;
            if (geometry != null && geometry.loosened() && Double.isFinite(geometry.shownFloor()) && radius < geometry.shownFloor()) {
                radius = geometry.shownFloor();
            }
            if (radius < STRAIGHT_RADIUS) {
                lines.add(counted("trackwright.guide.radius", "trackwright.guide.radius_one", number(radius)));
            }
        }
    }

    private static void addVerdict(List<Component> lines, PlacementInfo info) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        Geometry geometry = GeometryRules.of(info);
        if (geometry != null) {
            if (extension.trackwright$valid() && geometry.loosened()) {
                lines.add(Component.translatable("trackwright.guide.loosened").withStyle(ChatFormatting.AQUA));
            }
            int failed = geometry.failed();
            if ((failed & Geometry.FAILED_R) != 0 && Double.isFinite(geometry.shownFloor())) {
                lines.add(line("trackwright.guide.floor_radius", number(geometry.shownFloor())).copy().withStyle(ChatFormatting.YELLOW));
            }
            if ((failed & Geometry.FAILED_C) != 0 && Double.isFinite(geometry.cap())) {
                lines.add(line("trackwright.guide.floor_climb", Math.round(geometry.cap() * 100) + "%").copy().withStyle(ChatFormatting.YELLOW));
            }
            if ((failed & Geometry.FAILED_J) != 0) {
                lines.add(Component.translatable("trackwright.guide.trains_stuck").withStyle(ChatFormatting.YELLOW));
            }
        }
        if (SLOPE_TURN.equals(extension.trackwright$message())) {
            lines.add(Component.translatable("trackwright.guide.slope_turn_hint").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void addJoin(List<Component> lines, PlacementInfo info, PlanExtras extras) {
        switch (JointPreview.of(Minecraft.getInstance().level, info, extras)) {
            case SMOOTH -> lines.add(Component.translatable("trackwright.guide.joins_smoothly").withStyle(ChatFormatting.GRAY));
            case HOLD -> lines.add(hold("trackwright.guide.hold_join", "trackwright.guide.hold_join_lock"));
            case NONE -> {
            }
        }
    }

    private static boolean inLine(PlacementInfo info, int dx, int dz) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        double change = PlanGeometry.headingChange(extension.trackwright$axis1(), extension.trackwright$axis2());
        if (!Double.isNaN(change) && Math.abs(change) >= 0.5) {
            return false;
        }
        double sideways = PlanGeometry.sideways(extension.trackwright$axis1(), dx, dz);
        return Double.isNaN(sideways) || Math.abs(sideways) < 0.05;
    }

    private static void addClimb(List<Component> lines, PlanGeometry.Climb climb) {
        String rise = number(Math.abs(climb.rise()));
        boolean one = "1".equals(rise);
        String key = climb.rise() > 0
            ? one ? "trackwright.guide.climb_one" : "trackwright.guide.climb"
            : one ? "trackwright.guide.descend_one" : "trackwright.guide.descend";
        lines.add(line(key, rise, number(climb.run()), Math.round(climb.steepest() * 100) + "%"));
    }

    private static boolean addShape(List<Component> lines, PlacementInfo info, PlanExtras extras, boolean climbOnly) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        if (extension.trackwright$curve() == null) {
            return false;
        }
        boolean depends = extras.shapeDependsOnWidest(info);
        if (extras.maximised()) {
            if (extras.locked()) {
                lines.add(Component.translatable(climbOnly ? "trackwright.guide.climb_spread_locked" : "trackwright.guide.widest_turn_locked")
                    .withStyle(ChatFormatting.GRAY));
                return true;
            }
            if (depends) {
                lines.add(Component.translatable(climbOnly ? "trackwright.guide.climb_spread" : "trackwright.guide.widest_turn")
                    .withStyle(ChatFormatting.GRAY));
            }
            return false;
        }
        if (!depends) {
            return false;
        }
        if (climbOnly) {
            lines.add(hold("trackwright.guide.hold_spread", "trackwright.guide.hold_spread_lock"));
            return false;
        }
        lines.add(line("trackwright.guide.tightest_turn", Integer.toString(extension.trackwright$end1Extent()), Integer.toString(extension.trackwright$end2Extent())));
        lines.add(hold("trackwright.guide.hold_widest", "trackwright.guide.hold_widest_lock"));
        return false;
    }

    public static void addRadiusWaiting(List<Component> lines, ItemStack stack) {
        if (!RadiusLock.on()) {
            return;
        }
        int corner = RadiusLock.effectiveCorner(stack);
        Component key = Component.keybind(RadiusLock.KEY_NAME).withStyle(ChatFormatting.WHITE);
        lines.add(Component.translatable("trackwright.guide.radius_lock_on", white(radius(corner)), key, key).withStyle(ChatFormatting.GRAY));
        if (RadiusLock.raised(stack)) {
            lines.add(Component.translatable("trackwright.guide.radius_raised", white(radius(RadiusLock.corner())), white(radius(corner)))
                .withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void addRadius(List<Component> lines, PlacementInfo info, QuarterCircle.Judged judged) {
        int corner = judged.corner();
        Component size = white(radius(corner));
        QuarterCircle.Square square = judged.square();
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        switch (judged.verdict()) {
            case NOT_SHAPED -> {
                double change = PlanGeometry.headingChange(extension.trackwright$axis1(), extension.trackwright$axis2());
                if (extension.trackwright$valid() && extension.trackwright$curve() != null && !Double.isNaN(change) && Math.abs(change) >= 0.5) {
                    lines.add(Component.translatable("trackwright.guide.radius_not_square").withStyle(ChatFormatting.GRAY));
                }
            }
            case EXACT_PLAIN, EXACT_WITH_CTRL -> {
                int first = extension.trackwright$end1Extent();
                int second = extension.trackwright$end2Extent();
                Component line;
                if (first > 0 && second > 0) {
                    line = Component.translatable("trackwright.guide.radius_exact_plain", size, white(Integer.toString(first)), white(Integer.toString(second)));
                } else if (first > 0) {
                    line = Component.translatable(first == 1 ? "trackwright.guide.radius_then_exact_one" : "trackwright.guide.radius_then_exact",
                        white(Integer.toString(first)), size);
                } else if (second > 0) {
                    line = Component.translatable(second == 1 ? "trackwright.guide.radius_exact_then_one" : "trackwright.guide.radius_exact_then",
                        size, white(Integer.toString(second)));
                } else {
                    line = Component.translatable("trackwright.guide.radius_exact", size);
                }
                lines.add(line.copy().withStyle(ChatFormatting.AQUA));
            }
            case TOO_CLOSE, OFF_LINE -> {
                if (square == null) {
                    return;
                }
                boolean close = judged.verdict() == QuarterCircle.Verdict.TOO_CLOSE;
                lines.add(Component.translatable(close ? "trackwright.guide.radius_too_close" : "trackwright.guide.radius_aim", size,
                        white(Integer.toString(corner)), white(Integer.toString(corner)),
                        white(Integer.toString(square.ahead())), white(Integer.toString(square.side())))
                    .withStyle(close ? ChatFormatting.RED : ChatFormatting.YELLOW));
            }
        }
    }

    private static String radius(int corner) {
        return number(QuarterCircle.radius(corner));
    }

    private static void addBoreAccess(List<Component> lines, PlacementInfoExtension extension) {
        BoreAccess access = extension.trackwright$boreAccess();
        String key = switch (access) {
            case NO_TOOL -> "trackwright.guide.bore_hint";
            case OFF -> "trackwright.guide.bore_off";
            case CREATIVE_ONLY -> "trackwright.guide.bore_creative_only";
            case NONE, ALLOWED -> null;
        };
        if (key != null) {
            lines.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
    }

    private static void addGap(List<Component> lines, Gap gap) {
        int blocks = gap.cells().size();
        lines.add(Component.translatable(blocks == 1 ? "trackwright.guide.gaps_one" : "trackwright.guide.gaps", white(Integer.toString(blocks)))
            .withStyle(ChatFormatting.RED));
        lines.add(Component.translatable("trackwright.guide.bore_problem", gap.state().getBlock().getName().withStyle(ChatFormatting.WHITE),
            white(position(gap.pos()))).withStyle(ChatFormatting.RED));
    }

    public static void addBore(List<Component> lines, BorePlan bore, ItemStack tool, boolean refused) {
        int blocks = bore.cells().size();
        boolean one = blocks == 1;
        Component count = white(Integer.toString(blocks));
        Component toolName = tool.getHoverName().copy().withStyle(ChatFormatting.WHITE);
        if (bore.creative()) {
            String key = refused
                ? one ? "trackwright.guide.bore_creative_would_one" : "trackwright.guide.bore_creative_would"
                : one ? "trackwright.guide.bore_creative_one" : "trackwright.guide.bore_creative";
            lines.add(Component.translatable(key, count).withStyle(ChatFormatting.GOLD));
        } else if (bore.usesLeft() < 0) {
            String key = refused
                ? one ? "trackwright.guide.bore_free_would_one" : "trackwright.guide.bore_free_would"
                : one ? "trackwright.guide.bore_free_one" : "trackwright.guide.bore_free";
            lines.add(Component.translatable(key, count, toolName).withStyle(ChatFormatting.GOLD));
        } else {
            String key = refused
                ? one ? "trackwright.guide.bore_would_one" : "trackwright.guide.bore_would"
                : one ? "trackwright.guide.bore_one" : "trackwright.guide.bore";
            lines.add(Component.translatable(key, count, toolName, white(Integer.toString(bore.wear())), white(Integer.toString(bore.usesLeft())))
                .withStyle(ChatFormatting.GOLD));
        }
        if (!bore.creative()) {
            lines.add(Component.translatable(refused ? "trackwright.guide.bore_tunnel_would" : "trackwright.guide.bore_tunnel").withStyle(ChatFormatting.GRAY));
        }
        BlockMiner.Problem problem = bore.problem();
        if (problem != null && problem.refusal() != BlockMiner.Refusal.NOT_LOADED) {
            lines.add(Component.translatable("trackwright.guide.bore_problem", problem.state().getBlock().getName().withStyle(ChatFormatting.WHITE),
                white(position(problem.pos()))).withStyle(ChatFormatting.RED));
        }
        if (bore.trackCells().isEmpty() && !bore.bodyCells().isEmpty()) {
            lines.add(Component.translatable("trackwright.guide.bore_optional").withStyle(ChatFormatting.GRAY));
        }
    }

    public static Component profileLine(BoreProfile profile) {
        return line("trackwright.guide.bore_profile", Integer.toString(profile.width()), Integer.toString(profile.height()),
            Integer.toString(profile.left()), Integer.toString(profile.right()), Integer.toString(profile.up()));
    }

    private static Component white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    private static Component heights(HeightColumn column, BlockPos target) {
        Integer nearest = column.nearest();
        if (nearest == null) {
            return line("trackwright.guide.no_height", Integer.toString(column.lowest()), Integer.toString(column.highest()));
        }
        int change = nearest - target.getY();
        String blocks = Integer.toString(Math.abs(change));
        String key = change > 0
            ? change == 1 ? "trackwright.guide.connects_higher_one" : "trackwright.guide.connects_higher"
            : change == -1 ? "trackwright.guide.connects_lower_one" : "trackwright.guide.connects_lower";
        return line(key, blocks, Integer.toString(nearest));
    }

    private static Component hold(String key, String lockKey) {
        Component sprint = Component.keybind("key.sprint").withStyle(ChatFormatting.WHITE);
        if (WidestTurnLock.bound()) {
            return Component.translatable(lockKey, sprint, Component.keybind(WidestTurnLock.KEY_NAME).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY);
        }
        return Component.translatable(key, sprint).withStyle(ChatFormatting.GRAY);
    }

    private static @Nullable Component result(PlacementInfo info) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        if (extension.trackwright$valid()) {
            return Component.translatable("create.track.valid_connection").withStyle(ChatFormatting.GREEN);
        }
        String message = extension.trackwright$message();
        if (message == null) {
            return null;
        }
        if (COST_KNOWN.contains(message) && extension.trackwright$guessed()) {
            return Component.translatable("trackwright.guide.server_counts").withStyle(ChatFormatting.GRAY);
        }
        String key = "create." + message;
        String fallback = Messages.fallback(key);
        MutableComponent text = fallback != null ? Component.translatableWithFallback(key, fallback) : Component.translatable(key);
        return text.withStyle("track.second_point".equals(message) ? ChatFormatting.WHITE : ChatFormatting.RED);
    }

    public static @Nullable Integer connectionLimit() {
        CServer server = AllConfigs.server();
        if (server == null || server.specification == null || !server.specification.isLoaded()) {
            return null;
        }
        return ConnectionLength.limit(server.trains.maxTrackPlacementLength.get(), RemoteSettings.get());
    }

    private static Component title() {
        return Component.translatable("trackwright.guide.title").withStyle(ChatFormatting.GOLD);
    }

    private static Component counted(String key, String oneKey, String value) {
        return line("1".equals(value) ? oneKey : key, value);
    }

    private static Component line(String key, String... values) {
        Object[] arguments = new Object[values.length];
        for (int i = 0; i < values.length; i++) {
            arguments[i] = Component.literal(values[i]).withStyle(ChatFormatting.WHITE);
        }
        return Component.translatable(key, arguments).withStyle(ChatFormatting.GRAY);
    }

    private static String position(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private static String signed(int value) {
        return value > 0 ? "+" + value : Integer.toString(value);
    }

    private static String number(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.05) {
            return Long.toString((long) rounded);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
