package dev.chaevsfe.trackwright.undo;

import com.simibubi.create.content.trains.track.BezierConnection;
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
}
