package dev.chaevsfe.trackwright.undo;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackPlacement.ConnectingFrom;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class PickupRecord extends UndoEntry {
    record Joint(BlockPos at, BlockPos other, BezierConnection atBefore, BezierConnection atLive, BezierConnection otherLive,
                 Optional<Double> angle, BezierConnection atFlat, BezierConnection otherFlat) {
    }

    final BlockPos primaryEnd;
    final BlockPos secondaryEnd;
    final BlockPos kept;
    final BezierConnection primary;
    final BezierConnection secondary;
    final Map<BlockPos, BlockState> afterBlock;
    final Map<BlockPos, Set<BlockPos>> afterKeys;
    final List<Joint> joints;
    final List<ItemStack> refund;
    final @Nullable ConnectingFrom written;
    final Item trackItem;
    final @Nullable String refusal;

    PickupRecord(
        ResourceKey<Level> dimension,
        int placedTick,
        long placedGameTime,
        BlockPos primaryEnd,
        BlockPos secondaryEnd,
        BlockPos kept,
        BezierConnection primary,
        BezierConnection secondary,
        Map<BlockPos, BlockState> afterBlock,
        Map<BlockPos, Set<BlockPos>> afterKeys,
        List<Joint> joints,
        List<ItemStack> refund,
        @Nullable ConnectingFrom written,
        Item trackItem
    ) {
        super(dimension, placedTick, placedGameTime);
        this.primaryEnd = primaryEnd;
        this.secondaryEnd = secondaryEnd;
        this.kept = kept;
        this.primary = primary;
        this.secondary = secondary;
        this.afterBlock = afterBlock;
        this.afterKeys = afterKeys;
        this.joints = joints;
        this.refund = refund;
        this.written = written;
        this.trackItem = trackItem;
        this.refusal = null;
        this.settled = true;
    }
}
