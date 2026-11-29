package dev.chaevsfe.trackwright.mixin;

import com.zurrtum.create.content.trains.track.TrackPlacement;
import dev.chaevsfe.trackwright.track.BoreAccess;
import dev.chaevsfe.trackwright.track.BorePlan;
import dev.chaevsfe.trackwright.track.Gap;
import dev.chaevsfe.trackwright.track.Geometry;
import dev.chaevsfe.trackwright.track.PlacementInfoExtension;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;

@Mixin(TrackPlacement.PlacementInfo.class)
public abstract class PlacementInfoMixin implements PlacementInfoExtension {
    @Unique
    private boolean trackwright$bridged;
    @Unique
    private List<BlockPos> trackwright$bridgedCells = List.of();
    @Unique
    private boolean trackwright$guessed;
    @Unique
    private @Nullable BorePlan trackwright$bore;
    @Unique
    private BoreAccess trackwright$boreAccess = BoreAccess.NONE;
    @Unique
    private boolean trackwright$converts;
    @Unique
    private @Nullable Gap trackwright$gap;
    @Unique
    private @Nullable BlockPos trackwright$protectedAt;
    @Unique
    private @Nullable Geometry trackwright$geometry;

    @Override
    public boolean trackwright$bridged() {
        return trackwright$bridged;
    }

    @Override
    public void trackwright$setBridged(boolean bridged) {
        trackwright$bridged = bridged;
    }

    @Override
    public List<BlockPos> trackwright$bridgedCells() {
        return trackwright$bridgedCells;
    }

    @Override
    public void trackwright$setBridgedCells(List<BlockPos> cells) {
        trackwright$bridgedCells = List.copyOf(cells);
    }

    @Override
    public boolean trackwright$guessed() {
        return trackwright$guessed;
    }

    @Override
    public void trackwright$setGuessed(boolean guessed) {
        trackwright$guessed = guessed;
    }

    @Override
    public @Nullable BorePlan trackwright$bore() {
        return trackwright$bore;
    }

    @Override
    public void trackwright$setBore(@Nullable BorePlan bore) {
        trackwright$bore = bore;
    }

    @Override
    public BoreAccess trackwright$boreAccess() {
        return trackwright$boreAccess;
    }

    @Override
    public void trackwright$setBoreAccess(BoreAccess access) {
        trackwright$boreAccess = access;
    }

    @Override
    public boolean trackwright$converts() {
        return trackwright$converts;
    }

    @Override
    public void trackwright$setConverts(boolean converts) {
        trackwright$converts = converts;
    }

    @Override
    public @Nullable Gap trackwright$gap() {
        return trackwright$gap;
    }

    @Override
    public void trackwright$setGap(@Nullable Gap gap) {
        trackwright$gap = gap;
    }

    @Override
    public @Nullable BlockPos trackwright$protectedAt() {
        return trackwright$protectedAt;
    }

    @Override
    public void trackwright$setProtectedAt(@Nullable BlockPos pos) {
        trackwright$protectedAt = pos == null ? null : pos.immutable();
    }

    @Override
    public @Nullable Geometry trackwright$geometry() {
        return trackwright$geometry;
    }

    @Override
    public void trackwright$setGeometry(@Nullable Geometry geometry) {
        trackwright$geometry = geometry;
    }
}
