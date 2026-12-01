package dev.chaevsfe.trackwright.undo;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

abstract class UndoEntry {
    final ResourceKey<Level> dimension;
    final int placedTick;
    final long placedGameTime;
    boolean settled;

    UndoEntry(ResourceKey<Level> dimension, int placedTick, long placedGameTime) {
        this.dimension = dimension;
        this.placedTick = placedTick;
        this.placedGameTime = placedGameTime;
    }
}
