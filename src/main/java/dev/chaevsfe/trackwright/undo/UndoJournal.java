package dev.chaevsfe.trackwright.undo;

import com.simibubi.create.content.trains.track.TrackBlock;
import dev.chaevsfe.trackwright.network.TrackwrightNetwork;
import dev.chaevsfe.trackwright.track.BridgePermission;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class UndoJournal {
    public static final int DEPTH = 3;
    public static final int WINDOW_TICKS = 2 * 60 * 20;
    private static final int SETTLE_TICKS = 4;
    private static final int REQUEST_GAP_TICKS = 10;

    private static final Map<UUID, Deque<UndoEntry>> JOURNALS = new HashMap<>();
    private static final Map<UUID, Integer> LAST_REQUEST = new HashMap<>();
    private static final Map<UUID, PlacementRecord> AWAITING_PLACE_EVENT = new HashMap<>();

    private UndoJournal() {
    }

    static void push(ServerPlayer player, UndoEntry record) {
        Deque<UndoEntry> journal = JOURNALS.computeIfAbsent(player.getUUID(), uuid -> new ArrayDeque<>());
        journal.addFirst(record);
        while (journal.size() > DEPTH) {
            journal.removeLast();
        }
        sendState(player);
    }

    static void awaitPlaceEvent(ServerPlayer player, PlacementRecord record) {
        AWAITING_PLACE_EVENT.put(player.getUUID(), record);
    }

    public static void placeEventPosted(BlockEvent.EntityPlaceEvent event) {
        if (AWAITING_PLACE_EVENT.isEmpty() || BridgePermission.planned(event) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PlacementRecord record = AWAITING_PLACE_EVENT.remove(player.getUUID());
        if (record == null || !event.isCanceled()) {
            return;
        }
        List<BlockSnapshot> snapshots = event instanceof BlockEvent.EntityMultiPlaceEvent multi
            ? multi.getReplacedBlockSnapshots()
            : List.of(event.getBlockSnapshot());
        for (BlockSnapshot snapshot : snapshots) {
            PlacementRecord.Cell cell = record.cells.get(snapshot.getPos());
            if (cell != null && cell.placed()) {
                remove(player, record);
                return;
            }
        }
    }

    public static void neighboursUpdated(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(context.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Deque<UndoEntry> journal = JOURNALS.get(player.getUUID());
        if (journal == null) {
            return;
        }
        for (UndoEntry entry : journal) {
            if (entry instanceof PlacementRecord record && record.updatesAfter == context.getItemInHand()) {
                record.updatesAfter = null;
                if (record.dimension.equals(level.dimension())) {
                    readNeighbours(level, record);
                }
            }
        }
    }

    private static void readNeighbours(ServerLevel level, PlacementRecord record) {
        for (Map.Entry<BlockPos, PlacementRecord.Cell> entry : record.cells.entrySet()) {
            BlockPos pos = entry.getKey();
            PlacementRecord.Cell cell = entry.getValue();
            if (cell.placed() || !level.isLoaded(pos)) {
                continue;
            }
            BlockState now = level.getBlockState(pos);
            if (sameBlock(now, cell.after)) {
                cell.after = now;
                cell.afterKey = BlockSnapshots.key(level, pos);
            }
        }
    }

    private static boolean sameBlock(BlockState now, BlockState after) {
        return now.getBlock() == after.getBlock() && (!now.hasProperty(TrackBlock.SHAPE) || !after.hasProperty(TrackBlock.SHAPE)
            || now.getValue(TrackBlock.SHAPE) == after.getValue(TrackBlock.SHAPE));
    }

    static @Nullable UndoEntry newest(ServerPlayer player) {
        Deque<UndoEntry> journal = JOURNALS.get(player.getUUID());
        if (journal == null) {
            return null;
        }
        prune(journal, player.level().getServer().getTickCount());
        UndoEntry here = newestIn(journal, player.level().dimension());
        return here != null ? here : journal.peekFirst();
    }

    private static @Nullable UndoEntry newestIn(Deque<UndoEntry> journal, ResourceKey<Level> dimension) {
        for (UndoEntry record : journal) {
            if (record.dimension.equals(dimension)) {
                return record;
            }
        }
        return null;
    }

    static void remove(ServerPlayer player, UndoEntry record) {
        Deque<UndoEntry> journal = JOURNALS.get(player.getUUID());
        if (journal != null) {
            journal.remove(record);
            if (journal.isEmpty()) {
                JOURNALS.remove(player.getUUID());
            }
        }
        sendState(player);
    }

    public static void forget(UUID player) {
        LAST_REQUEST.remove(player);
        AWAITING_PLACE_EVENT.remove(player);
    }

    public static void clearAll() {
        JOURNALS.clear();
        LAST_REQUEST.clear();
        AWAITING_PLACE_EVENT.clear();
    }

    public static boolean acceptRequest(ServerPlayer player) {
        int now = player.level().getServer().getTickCount();
        Integer last = LAST_REQUEST.get(player.getUUID());
        if (last != null && now - last < REQUEST_GAP_TICKS && now >= last) {
            return false;
        }
        LAST_REQUEST.put(player.getUUID(), now);
        return true;
    }

    public static int ticksLeft(UndoEntry record, int now) {
        return Math.max(0, record.placedTick + WINDOW_TICKS - now);
    }

    public static void tick(MinecraftServer server) {
        AWAITING_PLACE_EVENT.clear();
        if (JOURNALS.isEmpty()) {
            return;
        }
        int now = server.getTickCount();
        Iterator<Deque<UndoEntry>> journals = JOURNALS.values().iterator();
        while (journals.hasNext()) {
            Deque<UndoEntry> journal = journals.next();
            prune(journal, now);
            if (journal.isEmpty()) {
                journals.remove();
                continue;
            }
            for (UndoEntry entry : journal) {
                if (entry.settled || !(entry instanceof PlacementRecord record)) {
                    continue;
                }
                ServerLevel level = server.getLevel(record.dimension);
                if (level == null || level.getGameTime() - record.placedGameTime >= SETTLE_TICKS) {
                    settle(level, record);
                }
            }
        }
    }

    public static boolean unsettledHolds(ServerLevel level, BlockPos first, BlockPos second, Collection<BlockPos> touched) {
        for (Deque<UndoEntry> journal : JOURNALS.values()) {
            for (UndoEntry entry : journal) {
                if (entry.settled || !(entry instanceof PlacementRecord record) || !record.dimension.equals(level.dimension())) {
                    continue;
                }
                Set<BlockPos> fromFirst = record.newCurves.get(first);
                Set<BlockPos> fromSecond = record.newCurves.get(second);
                if (fromFirst != null && fromFirst.contains(second) || fromSecond != null && fromSecond.contains(first)) {
                    return true;
                }
                for (BlockPos pos : touched) {
                    PlacementRecord.Cell cell = record.cells.get(pos);
                    if (cell != null && cell.placed()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void prune(Deque<UndoEntry> journal, int now) {
        journal.removeIf(record -> now - record.placedTick > WINDOW_TICKS);
    }

    private static void settle(@Nullable ServerLevel level, PlacementRecord record) {
        record.settled = true;
        if (level == null) {
            return;
        }
        for (Map.Entry<BlockPos, PlacementRecord.Cell> entry : record.cells.entrySet()) {
            BlockPos pos = entry.getKey();
            PlacementRecord.Cell cell = entry.getValue();
            if (!cell.placed() || !level.isLoaded(pos)) {
                continue;
            }
            BlockState now = level.getBlockState(pos);
            if (cell.optional()) {
                continue;
            }
            boolean sameCurves = BlockSnapshots.connections(level, pos).equals(cell.afterConnections);
            if (sameBlock(now, cell.after) && sameCurves) {
                cell.after = now;
                cell.afterKey = BlockSnapshots.key(level, pos);
            } else {
                record.changed = true;
            }
        }
    }

    public static void sendState(ServerPlayer player) {
        sendState(player, false);
    }

    static void sendResult(ServerPlayer player) {
        sendState(player, true);
    }

    private static void sendState(ServerPlayer player, boolean result) {
        Deque<UndoEntry> journal = JOURNALS.get(player.getUUID());
        ResourceKey<Level> dimension = player.level().dimension();
        int placements = 0;
        if (journal != null) {
            for (UndoEntry record : journal) {
                if (record.dimension.equals(dimension)) {
                    placements++;
                }
            }
        }
        UndoEntry newest = journal == null ? null : newestIn(journal, dimension);
        int now = player.level().getServer().getTickCount();
        TrackwrightNetwork.sendUndoState(player, placements, newest == null ? 0 : ticksLeft(newest, now), result);
    }
}
