package dev.chaevsfe.trackwright.track;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.AllTags.AllBlockTags;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockEntityTilt;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPlacement.ConnectingFrom;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.config.ServerConfig;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import dev.chaevsfe.trackwright.network.PickupPayload;
import dev.chaevsfe.trackwright.undo.PickupUndo;
import dev.chaevsfe.trackwright.undo.Refunds;
import dev.chaevsfe.trackwright.undo.UndoJournal;
import dev.chaevsfe.trackwright.undo.UndoMessages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CurvePickup {
    public static final int REQUEST_GAP = 4;
    private static final double AIM_REACH = 1.5;
    private static final double END_SLACK = 1;
    private static final Map<UUID, Long> REQUESTED = new HashMap<>();
    private static final Map<GlobalPos, TrackBlockEntityTilt> EMPTIED = new HashMap<>();
    private static boolean warnedNewer;

    private CurvePickup() {
    }

    public static void register(IEventBus game) {
        game.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> forget(event.getEntity().getUUID()));
        game.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> forget(event.getEntity().getUUID()));
        game.addListener(ServerStoppedEvent.class, event -> {
            REQUESTED.clear();
            EMPTIED.clear();
        });
        game.addListener(ServerTickEvent.Post.class, event -> EMPTIED.clear());
    }

    public static void emptied(TrackBlockEntity entity) {
        Level level = entity.getLevel();
        if (level != null && !level.isClientSide()) {
            EMPTIED.put(GlobalPos.of(level.dimension(), entity.getBlockPos().immutable()), entity.tilt);
        }
    }

    private static @Nullable TrackBlockEntityTilt tilt(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof TrackBlockEntity entity) {
            return entity.isTilted() ? entity.tilt : null;
        }
        return EMPTIED.get(GlobalPos.of(level.dimension(), pos));
    }

    public static void forget(UUID player) {
        REQUESTED.remove(player);
    }

    public static BlockPos freeEnd(BezierConnection primary, BlockPos track, BlockPos target, int segment) {
        return 2 * (segment + 1) <= (int) (primary.getLength() * 2) ? track : target;
    }

    public static boolean holdsTrack(ItemStack stack) {
        return AllBlockTags.TRACKS.matches(stack) && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ITrackBlock
            && !stack.has(AllDataComponents.TRACK_CONNECTING_FROM);
    }

    public static boolean matches(ItemStack stack, BezierConnection connection) {
        return TrackMaterial.fromItem(stack.getItem()) == connection.getMaterial();
    }

    public static boolean canStart(Level level, BlockPos pos, @Nullable BlockPos leaving) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ITrackBlock track)) {
            return false;
        }
        if (state.getBlock() instanceof TrackBlock && track.getTrackAxes(level, pos, state).size() != 1) {
            return false;
        }
        if (level.getBlockEntity(pos) instanceof TrackBlockEntity entity && entity.isTilted()) {
            int left = entity.getConnections().size() - (leaving != null && entity.getConnections().containsKey(leaving) ? 1 : 0);
            return left != 2;
        }
        return true;
    }

    public static boolean aimed(BezierConnection connection, BlockPos first, BlockPos second, Vec3 aim) {
        if (new AABB(first).inflate(END_SLACK).contains(aim) || new AABB(second).inflate(END_SLACK).contains(aim)) {
            return true;
        }
        int steps = Math.max(2, connection.getSegmentCount() * 4);
        double limit = AIM_REACH * AIM_REACH;
        for (int i = 0; i <= steps; i++) {
            if (connection.getPosition((double) i / steps).distanceToSqr(aim) <= limit) {
                return true;
            }
        }
        return false;
    }

    public static @Nullable String pointKinds(Level level, BlockPos first, BlockPos second) {
        List<TrackEdgePoint> points = BridgeConversion.points(level, first, second);
        if (points.isEmpty()) {
            return null;
        }
        Set<String> kinds = new LinkedHashSet<>();
        for (String key : List.of(PickupMessages.POINT_SIGNAL, PickupMessages.POINT_STATION, PickupMessages.POINT_OBSERVER, PickupMessages.POINT_OTHER)) {
            for (TrackEdgePoint point : points) {
                if (kind(point).equals(key)) {
                    kinds.add(key);
                }
            }
        }
        return String.join(",", kinds);
    }

    public static MutableComponent kindsText(String kinds) {
        MutableComponent text = Component.empty();
        boolean first = true;
        for (String key : kinds.split(",")) {
            if (!first) {
                text.append(Component.literal(", "));
            }
            text.append(PickupMessages.component(key));
            first = false;
        }
        return text;
    }

    private static String kind(TrackEdgePoint point) {
        if (point.getType() == EdgePointType.SIGNAL) {
            return PickupMessages.POINT_SIGNAL;
        }
        if (point.getType() == EdgePointType.STATION) {
            return PickupMessages.POINT_STATION;
        }
        if (point.getType() == EdgePointType.OBSERVER) {
            return PickupMessages.POINT_OBSERVER;
        }
        return PickupMessages.POINT_OTHER;
    }

    public static @Nullable BezierConnection copy(Level level, BlockPos at, BlockPos toward) {
        return level.getBlockEntity(at) instanceof TrackBlockEntity track ? track.getConnections().get(toward) : null;
    }

    public static Map<BlockPos, List<BlockPos>> partners(Level level, BlockPos first, BlockPos second) {
        Map<BlockPos, List<BlockPos>> partners = new LinkedHashMap<>();
        for (BlockPos end : List.of(first, second)) {
            BlockPos far = end.equals(first) ? second : first;
            if (!(level.getBlockEntity(end) instanceof TrackBlockEntity track) || !track.isTilted() || track.getConnections().size() - 1 == 2) {
                continue;
            }
            List<BlockPos> others = new ArrayList<>();
            for (BlockPos other : track.getConnections().keySet()) {
                if (!other.equals(far)) {
                    others.add(other.immutable());
                }
            }
            partners.put(end.immutable(), others);
        }
        return partners;
    }

    public static BezierConnection charged(Level level, BezierConnection primary, BlockPos primaryEnd, BlockPos secondaryEnd) {
        TrackBlockEntityTilt first = tilt(level, primaryEnd);
        TrackBlockEntityTilt second = tilt(level, secondaryEnd);
        if (first == null && second == null) {
            return primary;
        }
        BezierConnection flat = primary.clone();
        if (first != null) {
            first.restoreToOriginalCurve(flat);
        }
        if (second != null) {
            BezierConnection turned = flat.secondary();
            second.restoreToOriginalCurve(turned);
            flat = turned.secondary();
        }
        SnrConnections.copy(primary, flat);
        return flat;
    }

    public static void request(ServerPlayer player, PickupPayload payload) {
        if (payload.version() > PickupPayload.VERSION && !warnedNewer) {
            warnedNewer = true;
            Trackwright.LOGGER.info("A client sent pickup format {} and this server reads format {}; only the fields both know are used",
                payload.version(), PickupPayload.VERSION);
        }
        if (player instanceof DeployerFakePlayer || !player.isAlive() || player.isSpectator()) {
            return;
        }
        BlockPos track = payload.track();
        BlockPos target = payload.target();
        BlockPos keep = payload.keep();
        Vec3 aim = payload.aim();
        if (track == null || target == null || keep == null || aim == null || track.equals(target) || !keep.equals(track) && !keep.equals(target)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (throttled(player.getUUID(), level.getServer().getTickCount())) {
            return;
        }
        TrackwrightSettings settings = ServerConfig.get();
        if (!settings.pickUpConnections()) {
            refuse(player, PickupMessages.component(PickupMessages.OFF));
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!holdsTrack(held)) {
            return;
        }
        if (!player.mayBuild()) {
            refuse(player, PickupMessages.component(PickupMessages.NOT_ALLOWED));
            return;
        }
        int reach = ConnectionLength.limit(AllConfigs.server().trains.maxTrackPlacementLength.get(), settings) + ConnectionLength.CURVE_REACH_MARGIN;
        if (far(player, track, reach) || far(player, target, reach)) {
            refuse(player, PickupMessages.component(PickupMessages.TOO_FAR));
            return;
        }
        if (!level.isLoaded(track) || !level.isLoaded(target)) {
            refuse(player, PickupMessages.component(PickupMessages.NOT_LOADED));
            return;
        }
        BezierConnection first = copy(level, track, target);
        BezierConnection second = copy(level, target, track);
        if (first == null || second == null || first.isPrimary() == second.isPrimary()) {
            refuse(player, PickupMessages.component(PickupMessages.GONE));
            return;
        }
        BlockPos primaryEnd = first.isPrimary() ? track : target;
        BlockPos secondaryEnd = first.isPrimary() ? target : track;
        BezierConnection primary = first.isPrimary() ? first : second;
        BezierConnection secondary = first.isPrimary() ? second : first;
        if (!aimed(primary, primaryEnd, secondaryEnd, aim) || !player.canInteractWithBlock(BlockPos.containing(aim), 1.0)) {
            refuse(player, PickupMessages.component(PickupMessages.TOO_FAR));
            return;
        }
        if (!matches(held, primary)) {
            refuse(player, PickupMessages.component(PickupMessages.WRONG_TRACK, primary.getMaterial().asStack().getHoverName()));
            return;
        }
        Map<BlockPos, List<BlockPos>> partners = partners(level, primaryEnd, secondaryEnd);
        Set<BlockPos> touched = new LinkedHashSet<>(List.of(primaryEnd, secondaryEnd));
        for (List<BlockPos> others : partners.values()) {
            touched.addAll(others);
        }
        if (UndoJournal.unsettledHolds(level, primaryEnd, secondaryEnd, touched)) {
            refuse(player, PickupMessages.component(PickupMessages.NOT_READY));
            return;
        }
        BlockPos free = keep.equals(primaryEnd) ? secondaryEnd : primaryEnd;
        if (!canStart(level, keep, free)) {
            refuse(player, PickupMessages.component(canStart(level, free, keep) ? PickupMessages.KEPT_END : PickupMessages.KEPT_END_BOTH));
            return;
        }
        for (List<BlockPos> others : partners.values()) {
            for (BlockPos other : others) {
                if (!level.isLoaded(other)) {
                    refuse(player, PickupMessages.component(PickupMessages.NOT_LOADED));
                    return;
                }
            }
        }
        String kinds = pointKinds(level, primaryEnd, secondaryEnd);
        if (kinds != null) {
            refuse(player, PickupMessages.component(PickupMessages.POINTS, kindsText(kinds)));
            return;
        }
        for (Map.Entry<BlockPos, List<BlockPos>> entry : partners.entrySet()) {
            for (BlockPos other : entry.getValue()) {
                String jointKinds = pointKinds(level, entry.getKey(), other);
                if (jointKinds != null) {
                    refuse(player, PickupMessages.component(PickupMessages.POINTS_JOINT, kindsText(jointKinds)));
                    return;
                }
            }
        }
        if (trainNear(level, primary, primaryEnd, secondaryEnd)) {
            refuse(player, PickupMessages.component(PickupMessages.TRAIN));
            return;
        }
        for (Map.Entry<BlockPos, List<BlockPos>> entry : partners.entrySet()) {
            for (BlockPos other : entry.getValue()) {
                BezierConnection joint = copy(level, entry.getKey(), other);
                if (joint != null && trainNear(level, joint, entry.getKey(), other)) {
                    refuse(player, PickupMessages.component(PickupMessages.TRAIN));
                    return;
                }
            }
        }
        if (BlockMiner.checkPermission(level, player, claimCells(level, primary, primaryEnd, secondaryEnd, track, partners), InteractionHand.MAIN_HAND, false)
            != null) {
            refuse(player, PickupMessages.component(PickupMessages.PROTECTED));
            return;
        }
        pickUp(level, player, primaryEnd, secondaryEnd, keep, primary, secondary, partners);
    }

    private static void pickUp(ServerLevel level, ServerPlayer player, BlockPos primaryEnd, BlockPos secondaryEnd, BlockPos keep, BezierConnection primary,
                               BezierConnection secondary, Map<BlockPos, List<BlockPos>> partners) {
        ItemStack held = player.getMainHandItem();
        BezierConnection paid = charged(level, primary, primaryEnd, secondaryEnd);
        PickupUndo.Capture capture = PickupUndo.begin(level, player, primaryEnd, secondaryEnd, keep, primary, secondary, partners, held.getItem());
        TrackBlockEntity primaryEntity = (TrackBlockEntity) level.getBlockEntity(primaryEnd);
        TrackBlockEntity secondaryEntity = (TrackBlockEntity) level.getBlockEntity(secondaryEnd);
        primaryEntity.removeConnection(secondaryEnd);
        secondaryEntity.removeConnection(primaryEnd);
        TrackPropagator.onRailRemoved(level, primaryEnd, primaryEntity.getBlockState());
        for (BlockPos end : partners.keySet()) {
            if (level.getBlockEntity(end) instanceof TrackBlockEntity entity && entity.isTilted()) {
                entity.tilt.undoSmoothing();
            }
        }
        for (Map.Entry<BlockPos, List<BlockPos>> entry : partners.entrySet()) {
            for (BlockPos other : entry.getValue()) {
                BezierConnection here = copy(level, entry.getKey(), other);
                BezierConnection there = copy(level, other, entry.getKey());
                if (here != null && there != null) {
                    SnrConnections.copy(here, there);
                }
            }
        }
        List<ItemStack> refund = player.isCreative() ? List.of() : Refunds.capture(player, () -> paid.addItemsToPlayer(player));
        ItemStack now = player.getMainHandItem();
        ConnectingFrom written = null;
        if (holdsTrack(now) && matches(now, primary)) {
            TrackBlockItem.select(level, keep, player.getLookAngle(), now);
            written = now.get(AllDataComponents.TRACK_CONNECTING_FROM);
        }
        capture.finish(refund, written);
        AllSoundEvents.WRENCH_REMOVE.playOnServer(level, primaryEnd, 1, level.getRandom().nextFloat() * 0.5f + 0.5f);
        primary.spawnDestroyParticles(level);
        MutableComponent items = UndoMessages.items(refund);
        player.displayClientMessage((items == null ? PickupMessages.component(PickupMessages.DONE_CREATIVE)
            : PickupMessages.component(PickupMessages.DONE, items)).withStyle(ChatFormatting.GREEN), true);
    }

    private static boolean trainNear(Level level, BezierConnection connection, BlockPos first, BlockPos second) {
        AABB box = connection.getBounds().minmax(new AABB(first)).minmax(new AABB(second));
        return BridgeConversion.trainNear(level, first, second, box);
    }

    private static List<BlockPos> claimCells(Level level, BezierConnection primary, BlockPos primaryEnd, BlockPos secondaryEnd, BlockPos nearest,
                                             Map<BlockPos, List<BlockPos>> partners) {
        Set<BlockPos> cells = new LinkedHashSet<>(List.of(primaryEnd, secondaryEnd));
        for (List<BlockPos> others : partners.values()) {
            cells.addAll(others);
        }
        List<BlockPos> markers = new ArrayList<>(BridgeConversion.markerCells(level, primary));
        for (Map.Entry<BlockPos, List<BlockPos>> entry : partners.entrySet()) {
            for (BlockPos other : entry.getValue()) {
                BezierConnection here = copy(level, entry.getKey(), other);
                BezierConnection there = copy(level, other, entry.getKey());
                BezierConnection owner = here != null && here.isPrimary() ? here : there != null && there.isPrimary() ? there : null;
                if (owner != null) {
                    markers.addAll(BridgeConversion.markerCells(level, owner));
                }
            }
        }
        markers.sort(Comparator.comparingDouble(pos -> pos.distSqr(nearest)));
        cells.addAll(markers);
        return new ArrayList<>(cells);
    }

    private static boolean far(ServerPlayer player, BlockPos pos, int reach) {
        return player.position().distanceToSqr(Vec3.atCenterOf(pos)) > (double) reach * reach;
    }

    private static boolean throttled(UUID player, long now) {
        Long last = REQUESTED.get(player);
        if (last != null && now >= last && now - last < REQUEST_GAP) {
            return true;
        }
        REQUESTED.put(player, now);
        return false;
    }

    private static void refuse(ServerPlayer player, MutableComponent message) {
        player.displayClientMessage(message.withStyle(ChatFormatting.RED), true);
        AllSoundEvents.DENY.playFrom(player, 1, 1);
    }
}
