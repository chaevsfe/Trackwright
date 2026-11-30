package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

public final class Gauge {
    private static final String WIDE_GAUGE = "com.railwayteam.railways.content.custom_tracks.wide_gauge.WideGaugeTrackBlock";
    private static final String NARROW_GAUGE = "com.railwayteam.railways.content.custom_tracks.narrow_gauge.NarrowGaugeTrackBlock";
    private static final String PHANTOM = "com.railwayteam.railways.content.custom_tracks.phantom.PhantomTrackBlock";
    private static final String PHANTOM_NARROW = "com.railwayteam.railways.content.custom_tracks.phantom.PhantomNarrowGaugeTrackBlock";
    private static final String PHANTOM_WIDE = "com.railwayteam.railways.content.custom_tracks.phantom.PhantomWideGaugeTrackBlock";

    private Gauge() {
    }

    public static double factor(@Nullable TrackMaterial material) {
        if (material == null) {
            return 1;
        }
        Block block = material.getBlock();
        for (Class<?> type = block == null ? null : block.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            String name = type.getName();
            if (WIDE_GAUGE.equals(name) || PHANTOM_WIDE.equals(name)) {
                return 2;
            }
            if (NARROW_GAUGE.equals(name) || PHANTOM.equals(name) || PHANTOM_NARROW.equals(name)) {
                return 0.5;
            }
        }
        return 1;
    }
}
