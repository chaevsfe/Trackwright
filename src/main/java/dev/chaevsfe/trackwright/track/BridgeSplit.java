package dev.chaevsfe.trackwright.track;

import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.catnip.data.Couple;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import com.zurrtum.create.content.trains.track.BezierConnection;
import com.zurrtum.create.content.trains.track.ITrackBlock;
import com.zurrtum.create.content.trains.track.TrackBlock;
import com.zurrtum.create.content.trains.track.TrackBlockEntity;
import dev.chaevsfe.trackwright.config.Sides;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public final class BridgeSplit {
    private static final int SCAN_REACH = TrackwrightSettings.MAX_CONNECTION_LENGTH;
    private static final int STACK = 64;
    private static final String NOT_ENOUGH_TRACKS = "not_enough_tracks";
    private static final String NOT_ENOUGH_PAVEMENT = "not_enough_pavement";
    private static final String CASING_GET = "railways$getTrackCasing";
    private static final String CASING_SET = "railways$setTrackCasing";
    private static final String ALTERNATE_GET = "railways$isAlternate";
    private static final String ALTERNATE_SET = "railways$setAlternate";

    private static final List<Resend> RESENDS = new ArrayList<>();
    private static @Nullable Pending pending;

    private BridgeSplit() {
    }

    public record Decision(@Nullable BlockState state, @Nullable Component refusal) {
    }

    private record Bridge(BlockPos a, BlockPos b, BezierConnection connection, int stepA, int stepB) {
    }

    private record Plan(Bridge bridge, @Nullable BezierConnection first, @Nullable BezierConnection second, int tracks, int girders,
                        @Nullable Block casing, boolean alternate, int casings) {
        boolean keepsEntity() {
            return first != null || second != null;
        }
    }

    private record Pending(Level level, BlockPos pos, Player player, long time, Thread thread, BlockState state, Plan plan) {
    }

    private record Resend(ServerLevel level, BlockPos pos) {
    }

    public static void forget() {
        pending = null;
    }

    public static Decision decide(Level level, BlockState state, BlockPlaceContext context, StraightConnections.Line line) {
        TrackwrightSettings settings = Sides.forLevel(level);
        Player player = context.getPlayer();
        ItemStack held = context.getItemInHand();
        if (settings == null || !settings.straightThroughBlocks() || player == null || player instanceof DeployerPlayer
            || held.has(AllDataComponents.TRACK_CONNECTING_FROM) || !(state.getBlock() instanceof TrackBlock track)) {
            return refuse(Messages.OVERLAPS_STRAIGHT);
        }
        Bridge bridge = find(level, line);
        if (bridge == null || track.getMaterial() != bridge.connection().getMaterial()) {
            return refuse(Messages.OVERLAPS_STRAIGHT);
        }
        if (!loaded(level, bridge.a()) || !loaded(level, bridge.b())) {
            return refuse(Messages.BORE_NOT_LOADED);
        }
        if (!(level.getBlockEntity(bridge.b()) instanceof TrackBlockEntity other) || other.getConnections().get(bridge.a()) == null) {
            return refuse(Messages.OVERLAPS_STRAIGHT);
        }
        String conversion = BridgeConversion.refusal(level, bridge.a(), bridge.b());
        if (conversion != null) {
            return refuse(conversion);
        }
        if (BlockMiner.symmetryWandInHotbar(player, true)) {
            return refuse(Messages.BORE_SYMMETRY);
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            BlockMiner.Problem problem = BlockMiner.checkPermission(serverLevel, serverPlayer, List.of(bridge.a(), bridge.b()), InteractionHand.MAIN_HAND,
                false);
            if (problem != null) {
                return new Decision(null, Messages.lineProtectedAt(problem.pos()));
            }
        }
        BlockPos pos = context.getClickedPos().immutable();
        Plan plan = plan(bridge, pos);
        if (!player.isCreative()) {
            String cost = cannotPay(player, held, plan);
            if (cost != null) {
                return refuse(cost);
            }
        }
        BlockState decided = state.setValue(TrackBlock.HAS_BE, plan.keepsEntity());
        if (!level.isClientSide()) {
            pending = new Pending(level, pos, player, level.getGameTime(), Thread.currentThread(), decided, plan);
        }
        return new Decision(decided, null);
    }

    public static void placed(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide()) {
            return;
        }
        Pending current = pending;
        if (current == null || current.thread() != Thread.currentThread()) {
            return;
        }
        pending = null;
        if (current.level() != level || !current.pos().equals(pos) || current.player() != placer || current.time() != level.getGameTime()
            || state != current.state()) {
            return;
        }
        split(level, pos, current.plan(), current.player(), stack);
    }

    private static void split(Level level, BlockPos pos, Plan plan, Player player, ItemStack stack) {
        Bridge bridge = plan.bridge();
        if (!(level.getBlockEntity(bridge.a()) instanceof TrackBlockEntity a) || !(level.getBlockEntity(bridge.b()) instanceof TrackBlockEntity b)) {
            return;
        }
        if (a.getConnections().get(bridge.b()) == null || b.getConnections().get(bridge.a()) == null) {
            return;
        }
        TrackBlockEntity middle = level.getBlockEntity(pos) instanceof TrackBlockEntity found ? found : null;
        if (plan.keepsEntity() && middle == null) {
            return;
        }
        if (plan.first() != null) {
            join(a, middle, plan.first(), plan);
        }
        if (plan.second() != null) {
            join(middle, b, plan.second(), plan);
        }
        a.removeConnection(bridge.b());
        b.removeConnection(bridge.a());
        List<TrackBlockEntity> ends = new ArrayList<>(List.of(a, b));
        if (middle != null) {
            ends.add(middle);
        }
        for (TrackBlockEntity end : ends) {
            if (end.isRemoved()) {
                continue;
            }
            for (BezierConnection connection : List.copyOf(end.getConnections().values())) {
                if (connection.isPrimary()) {
                    end.manageFakeTracksAlong(connection, false);
                }
            }
        }
        if (!player.isCreative()) {
            settle(player, stack, plan);
        }
        if (middle != null && level instanceof ServerLevel serverLevel) {
            RESENDS.add(new Resend(serverLevel, pos.immutable()));
        }
    }

    public static void tick(MinecraftServer server) {
        if (RESENDS.isEmpty()) {
            return;
        }
        List<Resend> due = List.copyOf(RESENDS);
        RESENDS.clear();
        for (Resend resend : due) {
            ServerLevel level = resend.level();
            if (level.getServer() == server && level.isLoaded(resend.pos()) && level.getBlockEntity(resend.pos()) instanceof TrackBlockEntity) {
                BlockState state = level.getBlockState(resend.pos());
                level.sendBlockUpdated(resend.pos(), state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    public static void clear() {
        RESENDS.clear();
        pending = null;
    }

    private static void join(TrackBlockEntity from, TrackBlockEntity to, BezierConnection piece, Plan plan) {
        BezierConnection back = piece.secondary();
        if (plan.casing() != null) {
            call(piece, CASING_SET, plan.casing());
            call(piece, ALTERNATE_SET, plan.alternate());
            call(back, CASING_SET, plan.casing());
            call(back, ALTERNATE_SET, plan.alternate());
        }
        from.addConnection(piece);
        to.addConnection(back);
    }

    private static @Nullable Bridge find(Level level, StraightConnections.Line line) {
        Bridge found = null;
        for (int k = -SCAN_REACH; k <= SCAN_REACH; k++) {
            if (k == 0) {
                continue;
            }
            BlockPos pos = line.at(k);
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof ITrackBlock) || !state.hasProperty(TrackBlock.HAS_BE) || !state.getValue(TrackBlock.HAS_BE)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof TrackBlockEntity track)) {
                continue;
            }
            for (BezierConnection connection : track.getConnections().values()) {
                if (!StraightConnections.isFlatStraight(connection)) {
                    continue;
                }
                Integer other = line.stepOf(connection.getKey());
                if (other == null || Math.min(k, other) >= 0 || Math.max(k, other) <= 0) {
                    continue;
                }
                if (found == null) {
                    found = new Bridge(pos, connection.getKey(), connection, k, other);
                } else if (!found.a().equals(connection.getKey()) || !found.b().equals(pos)) {
                    return null;
                }
            }
        }
        return found;
    }

    private static Plan plan(Bridge bridge, BlockPos pos) {
        BezierConnection whole = bridge.connection();
        Vec3 fromA = whole.starts.getFirst().subtract(Vec3.atBottomCenterOf(bridge.a()));
        Vec3 fromB = whole.starts.getSecond().subtract(Vec3.atBottomCenterOf(bridge.b()));
        Vec3 base = Vec3.atBottomCenterOf(pos);
        BezierConnection first = Math.abs(bridge.stepA()) <= 1 ? null
            : piece(whole, bridge.a(), pos, whole.starts.getFirst(), base.add(fromB));
        BezierConnection second = Math.abs(bridge.stepB()) <= 1 ? null
            : piece(whole, pos, bridge.b(), base.add(fromA), whole.starts.getSecond());
        int tracks = trackCost(first) + trackCost(second) - whole.getTrackItemCost();
        int girders = girderCost(first) + girderCost(second) - whole.getGirderItemCost();
        Block casing = call(whole, CASING_GET) instanceof Block block ? block : null;
        boolean alternate = call(whole, ALTERNATE_GET) instanceof Boolean value && value;
        int casings = casing == null ? 0 : (first != null ? 1 : 0) + (second != null ? 1 : 0) - 1;
        return new Plan(bridge, first, second, tracks, girders, casing, alternate, casings);
    }

    private static BezierConnection piece(BezierConnection whole, BlockPos from, BlockPos to, Vec3 start, Vec3 end) {
        return new BezierConnection(Couple.create(from, to), Couple.create(start, end), Couple.create(whole.axes.getFirst(), whole.axes.getSecond()),
            Couple.create(whole.normals.getFirst(), whole.normals.getSecond()), whole.primary, whole.hasGirder, whole.getMaterial());
    }

    private static int trackCost(@Nullable BezierConnection connection) {
        return connection == null ? 0 : connection.getTrackItemCost();
    }

    private static int girderCost(@Nullable BezierConnection connection) {
        return connection == null ? 0 : connection.getGirderItemCost();
    }

    private static @Nullable String cannotPay(Player player, ItemStack held, Plan plan) {
        if (count(player, held.getItem()) < 1 + Math.max(plan.tracks(), 0)) {
            return NOT_ENOUGH_TRACKS;
        }
        if (plan.girders() > 0 && count(player, AllItems.METAL_GIRDER) < plan.girders()) {
            return NOT_ENOUGH_PAVEMENT;
        }
        if (plan.casings() > 0 && plan.casing() != null && count(player, plan.casing().asItem()) < plan.casings()) {
            return NOT_ENOUGH_PAVEMENT;
        }
        return null;
    }

    private static void settle(Player player, ItemStack held, Plan plan) {
        adjust(player, held, held.getItem(), plan.tracks());
        adjust(player, held, AllItems.METAL_GIRDER, plan.girders());
        if (plan.casing() != null) {
            adjust(player, held, plan.casing().asItem(), plan.casings());
        }
    }

    private static void adjust(Player player, ItemStack held, Item item, int amount) {
        Inventory inventory = player.getInventory();
        if (amount < 0) {
            for (int left = -amount; left > 0; left -= STACK) {
                inventory.placeItemBackInInventory(new ItemStack(item, Math.min(STACK, left)), false, Prediction.SERVER_ONLY);
            }
            resync(player, held);
            return;
        }
        int left = amount;
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == held || !stack.is(item)) {
                continue;
            }
            int taken = Math.min(left, stack.getCount());
            stack.shrink(taken);
            left -= taken;
        }
        if (left > 0 && held.is(item)) {
            held.shrink(Math.min(left, held.getCount() - 1));
        }
    }

    private static void resync(Player player, ItemStack held) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot) != held) {
                continue;
            }
            int found = slot;
            for (AbstractContainerMenu menu : new LinkedHashSet<>(List.of(player.inventoryMenu, player.containerMenu))) {
                menu.findSlot(inventory, found).ifPresent(index -> menu.setRemoteSlot(index, ItemStack.EMPTY));
            }
        }
    }

    private static int count(Player player, Item item) {
        Inventory inventory = player.getInventory();
        int found = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                found += stack.getCount();
            }
        }
        return found;
    }

    private static boolean loaded(Level level, BlockPos pos) {
        return level.isClientSide()
            ? level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))
            : level.isLoaded(pos);
    }

    private static Decision refuse(String message) {
        return new Decision(null, Messages.overlay(message));
    }

    private static @Nullable Object call(Object target, String name, Object... arguments) {
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != arguments.length) {
                continue;
            }
            try {
                return method.invoke(target, arguments);
            } catch (ReflectiveOperationException | IllegalArgumentException e) {
                return null;
            }
        }
        return null;
    }
}
