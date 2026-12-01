package dev.chaevsfe.trackwright.undo;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.mining.BlockMiner;
import dev.chaevsfe.trackwright.track.BridgeConversion;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackPlacement.ConnectingFrom;
import dev.chaevsfe.trackwright.track.SnrConnections;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class PickupUndo {
    private PickupUndo() {
    }

    private record Started(BlockPos at, BlockPos other, BezierConnection atBefore, BezierConnection atLive, BezierConnection otherLive,
                           Optional<Double> angle) {
    }

    public static final class Capture {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final BlockPos primaryEnd;
        private final BlockPos secondaryEnd;
        private final BlockPos kept;
        private final BezierConnection primary;
        private final BezierConnection secondary;
        private final List<Started> joints;
        private final Set<BlockPos> cells;
        private final Item trackItem;

        private Capture(ServerLevel level, ServerPlayer player, BlockPos primaryEnd, BlockPos secondaryEnd, BlockPos kept, BezierConnection primary,
                        BezierConnection secondary, List<Started> joints, Set<BlockPos> cells, Item trackItem) {
            this.level = level;
            this.player = player;
            this.primaryEnd = primaryEnd;
            this.secondaryEnd = secondaryEnd;
            this.kept = kept;
            this.primary = primary;
            this.secondary = secondary;
            this.joints = joints;
            this.cells = cells;
            this.trackItem = trackItem;
        }

        public void finish(List<ItemStack> refund, @Nullable ConnectingFrom written) {
            Map<BlockPos, BlockState> afterBlock = new LinkedHashMap<>();
            Map<BlockPos, Set<BlockPos>> afterKeys = new LinkedHashMap<>();
            for (BlockPos cell : cells) {
                afterBlock.put(cell, level.getBlockState(cell));
                afterKeys.put(cell, BlockSnapshots.connections(level, cell));
            }
            List<PickupRecord.Joint> done = new ArrayList<>();
            for (Started joint : joints) {
                done.add(new PickupRecord.Joint(joint.at(), joint.other(), joint.atBefore(), joint.atLive(), joint.otherLive(), joint.angle(),
                    snapshot(level, joint.at(), joint.other()), snapshot(level, joint.other(), joint.at())));
            }
            PickupRecord record = new PickupRecord(level.dimension(), level.getServer().getTickCount(), level.getGameTime(), primaryEnd, secondaryEnd, kept,
                primary, secondary, afterBlock, afterKeys, List.copyOf(done), List.copyOf(refund), written, trackItem);
            UndoJournal.push(player, record);
        }
    }

    public static Capture begin(ServerLevel level, ServerPlayer player, BlockPos primaryEnd, BlockPos secondaryEnd, BlockPos kept, BezierConnection primary,
                                BezierConnection secondary, Map<BlockPos, List<BlockPos>> partners, Item trackItem) {
        Set<BlockPos> cells = new LinkedHashSet<>(List.of(primaryEnd, secondaryEnd));
        List<Started> joints = new ArrayList<>();
        for (Map.Entry<BlockPos, List<BlockPos>> entry : partners.entrySet()) {
            BlockPos at = entry.getKey();
            if (!(level.getBlockEntity(at) instanceof TrackBlockEntity track)) {
                continue;
            }
            for (BlockPos other : entry.getValue()) {
                BezierConnection atLive = track.getConnections().get(other);
                BezierConnection otherLive = level.getBlockEntity(other) instanceof TrackBlockEntity far ? far.getConnections().get(at) : null;
                if (atLive == null || otherLive == null) {
                    continue;
                }
                BezierConnection atBefore = atLive.clone();
                SnrConnections.copy(atLive, atBefore);
                joints.add(new Started(at.immutable(), other.immutable(), atBefore, atLive, otherLive, track.tilt.smoothingAngle));
                cells.add(other.immutable());
            }
        }
        return new Capture(level, player, primaryEnd.immutable(), secondaryEnd.immutable(), kept.immutable(), primary, secondary, joints, cells, trackItem);
    }

    static @Nullable BezierConnection snapshot(ServerLevel level, BlockPos at, BlockPos other) {
        if (!(level.getBlockEntity(at) instanceof TrackBlockEntity track)) {
            return null;
        }
        BezierConnection live = track.getConnections().get(other);
        if (live == null) {
            return null;
        }
        BezierConnection copy = live.clone();
        SnrConnections.copy(live, copy);
        return copy;
    }

    static TrackUndo.Result undo(ServerPlayer player, PickupRecord record) {
        MutableComponent refusal = refusal(player, record);
        if (refusal != null) {
            return new TrackUndo.Result(false, refusal);
        }
        ServerLevel level = player.serverLevel();
        if (!apply(level, player, record)) {
            return new TrackUndo.Result(false, UndoMessages.refusal(UndoMessages.PICKUP_CHANGED));
        }
        UndoJournal.remove(player, record);
        MutableComponent items = UndoMessages.items(record.refund);
        return new TrackUndo.Result(true, (items == null ? UndoMessages.text(UndoMessages.PUT_BACK_FREE) : UndoMessages.text(UndoMessages.PUT_BACK, items))
            .withStyle(ChatFormatting.GREEN));
    }

    private static @Nullable MutableComponent refusal(ServerPlayer player, PickupRecord record) {
        if (record.refusal != null) {
            return UndoMessages.refusal(record.refusal);
        }
        ServerLevel level = player.serverLevel();
        if (!level.dimension().equals(record.dimension)) {
            return UndoMessages.refusal(UndoMessages.OTHER_DIMENSION);
        }
        if (!player.isAlive() || !player.mayBuild()) {
            return UndoMessages.refusal(UndoMessages.NOT_ALLOWED);
        }
        for (BlockPos cell : record.afterBlock.keySet()) {
            if (!level.isLoaded(cell)) {
                return UndoMessages.refusal(UndoMessages.NOT_LOADED);
            }
        }
        if (!withinReach(player, record)) {
            return UndoMessages.refusal(UndoMessages.TOO_FAR);
        }
        if (changed(level, record)) {
            return UndoMessages.refusal(UndoMessages.PICKUP_CHANGED);
        }
        List<BlockPos> path = BridgeConversion.pathCells(level, record.primary);
        for (BlockPos cell : path) {
            if (!cell.equals(record.primaryEnd) && !cell.equals(record.secondaryEnd) && level.getBlockState(cell).getBlock() instanceof ITrackBlock) {
                return UndoMessages.refusal(UndoMessages.PICKUP_IN_WAY);
            }
        }
        if (train(level, record)) {
            return UndoMessages.refusal(UndoMessages.PICKUP_TRAIN);
        }
        if (BlockMiner.symmetryWandInHotbar(player)) {
            return UndoMessages.refusal(UndoMessages.SYMMETRY);
        }
        if (!TrackUndo.permitted(level, player, permissionCells(level, record, path))) {
            return UndoMessages.refusal(UndoMessages.PROTECTED);
        }
        ItemStack missing = Refunds.missing(player.getInventory(), record.refund);
        if (missing != null) {
            return UndoMessages.refusal(UndoMessages.REFUND_MISSING, UndoMessages.items(List.of(missing)));
        }
        return null;
    }

    private static boolean withinReach(ServerPlayer player, PickupRecord record) {
        Vec3 eye = player.getEyePosition();
        double limit = TrackUndo.REACH * TrackUndo.REACH;
        return Vec3.atCenterOf(record.primaryEnd).distanceToSqr(eye) <= limit || Vec3.atCenterOf(record.secondaryEnd).distanceToSqr(eye) <= limit;
    }

    private static boolean changed(ServerLevel level, PickupRecord record) {
        for (Map.Entry<BlockPos, BlockState> entry : record.afterBlock.entrySet()) {
            BlockPos cell = entry.getKey();
            BlockState now = level.getBlockState(cell);
            BlockState after = entry.getValue();
            if (now.getBlock() != after.getBlock()) {
                return true;
            }
            if (now.hasProperty(TrackBlock.SHAPE) != after.hasProperty(TrackBlock.SHAPE)
                || now.hasProperty(TrackBlock.SHAPE) && now.getValue(TrackBlock.SHAPE) != after.getValue(TrackBlock.SHAPE)) {
                return true;
            }
            if (!BlockSnapshots.connections(level, cell).equals(record.afterKeys.get(cell))) {
                return true;
            }
        }
        for (PickupRecord.Joint joint : record.joints) {
            if (!same(level, joint.at(), joint.other(), joint.atFlat()) || !same(level, joint.other(), joint.at(), joint.otherFlat())) {
                return true;
            }
        }
        return false;
    }

    private static boolean same(ServerLevel level, BlockPos at, BlockPos other, @Nullable BezierConnection snapshot) {
        BezierConnection live = level.getBlockEntity(at) instanceof TrackBlockEntity track ? track.getConnections().get(other) : null;
        if (live == null || snapshot == null) {
            return live == snapshot;
        }
        return live.equalsSansMaterial(snapshot) && live.getMaterial() == snapshot.getMaterial() && live.hasGirder == snapshot.hasGirder
            && SnrConnections.sameExtras(live, snapshot);
    }

    private static boolean train(ServerLevel level, PickupRecord record) {
        AABB box = record.primary.getBounds().minmax(new AABB(record.primaryEnd)).minmax(new AABB(record.secondaryEnd));
        if (GraphGuard.trainAt(level, box, Set.of(record.primaryEnd, record.secondaryEnd))) {
            return true;
        }
        for (PickupRecord.Joint joint : record.joints) {
            BezierConnection live = level.getBlockEntity(joint.at()) instanceof TrackBlockEntity track ? track.getConnections().get(joint.other()) : null;
            AABB around = (live != null ? live.getBounds() : joint.atBefore().getBounds()).minmax(new AABB(joint.at())).minmax(new AABB(joint.other()));
            if (BridgeConversion.trainNear(level, joint.at(), joint.other(), around)) {
                return true;
            }
        }
        return false;
    }

    private static List<BlockPos> permissionCells(ServerLevel level, PickupRecord record, List<BlockPos> path) {
        Set<BlockPos> cells = new LinkedHashSet<>(record.afterBlock.keySet());
        for (BlockPos cell : path) {
            if (level.getBlockState(cell).canBeReplaced()) {
                cells.add(cell);
            }
        }
        for (PickupRecord.Joint joint : record.joints) {
            BezierConnection here = level.getBlockEntity(joint.at()) instanceof TrackBlockEntity at ? at.getConnections().get(joint.other()) : null;
            BezierConnection there = level.getBlockEntity(joint.other()) instanceof TrackBlockEntity other ? other.getConnections().get(joint.at()) : null;
            BezierConnection owner = here != null && here.isPrimary() ? here : there != null && there.isPrimary() ? there : null;
            if (owner != null) {
                cells.addAll(BridgeConversion.markerCells(level, owner));
            }
            BezierConnection graded = joint.atBefore().isPrimary() ? joint.atBefore() : joint.otherLive();
            for (BlockPos cell : BridgeConversion.pathCells(level, graded)) {
                if (level.getBlockState(cell).canBeReplaced()) {
                    cells.add(cell);
                }
            }
        }
        return new ArrayList<>(cells);
    }

    private static boolean apply(ServerLevel level, ServerPlayer player, PickupRecord record) {
        Refunds.take(player, record.refund);
        ItemStack held = player.getMainHandItem();
        ConnectingFrom cleared = null;
        if (record.written != null && sameSelection(held.get(AllDataComponents.TRACK_CONNECTING_FROM), record.written)) {
            cleared = held.get(AllDataComponents.TRACK_CONNECTING_FROM);
            held.remove(AllDataComponents.TRACK_CONNECTING_FROM);
            held.remove(AllDataComponents.TRACK_EXTENDED_CURVE);
        }
        for (PickupRecord.Joint joint : record.joints) {
            if (level.getBlockEntity(joint.other()) instanceof TrackBlockEntity other && other.getConnections().containsKey(joint.at())) {
                other.removeConnection(joint.at());
            }
            if (level.getBlockEntity(joint.at()) instanceof TrackBlockEntity at && at.getConnections().containsKey(joint.other())) {
                at.removeConnection(joint.other());
            }
            TrackPropagator.onRailRemoved(level, joint.at(), level.getBlockState(joint.at()));
        }
        for (BlockPos cell : record.afterBlock.keySet()) {
            BlockState now = level.getBlockState(cell);
            if (now.hasProperty(TrackBlock.HAS_BE) && !now.getValue(TrackBlock.HAS_BE)) {
                level.setBlock(cell, now.setValue(TrackBlock.HAS_BE, true), Block.UPDATE_ALL);
            }
        }
        boolean joined = true;
        for (PickupRecord.Joint joint : record.joints) {
            SnrConnections.copy(joint.atLive(), joint.atBefore());
            if (!(level.getBlockEntity(joint.at()) instanceof TrackBlockEntity at) || !(level.getBlockEntity(joint.other()) instanceof TrackBlockEntity other)) {
                joined = false;
                continue;
            }
            at.addConnection(joint.atBefore());
            other.addConnection(joint.otherLive());
            at.tilt.smoothingAngle = joint.angle();
            at.notifyUpdate();
            joined &= at.getConnections().get(joint.other()) == joint.atBefore() && other.getConnections().get(joint.at()) == joint.otherLive();
        }
        TrackBlockEntity primaryEntity = level.getBlockEntity(record.primaryEnd) instanceof TrackBlockEntity found ? found : null;
        TrackBlockEntity secondaryEntity = level.getBlockEntity(record.secondaryEnd) instanceof TrackBlockEntity found ? found : null;
        if (primaryEntity != null) {
            primaryEntity.addConnection(record.primary);
        }
        if (secondaryEntity != null) {
            secondaryEntity.addConnection(record.secondary);
        }
        boolean back = primaryEntity != null && secondaryEntity != null && primaryEntity.getConnections().get(record.secondaryEnd) == record.primary
            && secondaryEntity.getConnections().get(record.primaryEnd) == record.secondary;
        if (!back) {
            if (primaryEntity != null && primaryEntity.getConnections().get(record.secondaryEnd) == record.primary) {
                primaryEntity.removeConnection(record.secondaryEnd);
            }
            if (secondaryEntity != null && secondaryEntity.getConnections().get(record.primaryEnd) == record.secondary) {
                secondaryEntity.removeConnection(record.primaryEnd);
            }
            for (ItemStack stack : record.refund) {
                player.getInventory().placeItemBackInInventory(stack.copy());
            }
            if (cleared != null && !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM)) {
                player.getMainHandItem().set(AllDataComponents.TRACK_CONNECTING_FROM, cleared);
            }
        }
        for (BlockPos cell : record.afterBlock.keySet()) {
            TrackPropagator.onRailAdded(level, cell, level.getBlockState(cell));
        }
        if (!back || !joined) {
            Trackwright.LOGGER.warn("Putting back a picked-up track for {} at {} left {}", player.getScoreboardName(), record.primaryEnd,
                back ? "a joint different from before" : "the track off; its refund was returned");
        }
        return back;
    }

    static boolean sameSelection(@Nullable ConnectingFrom now, ConnectingFrom written) {
        return now != null && now.pos().equals(written.pos()) && close(now.axis(), written.axis()) && close(now.normal(), written.normal())
            && close(now.end(), written.end());
    }

    private static boolean close(Vec3 a, Vec3 b) {
        return Math.abs(a.x - b.x) <= 1e-9 && Math.abs(a.y - b.y) <= 1e-9 && Math.abs(a.z - b.z) <= 1e-9;
    }
}
