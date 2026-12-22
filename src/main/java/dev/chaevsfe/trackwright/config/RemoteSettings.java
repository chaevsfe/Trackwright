package dev.chaevsfe.trackwright.config;

import org.jspecify.annotations.Nullable;

public final class RemoteSettings {
    public static final int FLUSH_FLOOR_FORMAT = 4;
    public static final int SPLIT_FORMAT = 4;
    private static volatile @Nullable TrackwrightSettings received;
    private static volatile int format;

    private RemoteSettings() {
    }

    public static @Nullable TrackwrightSettings get() {
        return received;
    }

    public static boolean cutsFlushFloor() {
        return format >= FLUSH_FLOOR_FORMAT;
    }

    public static boolean splitsStraights() {
        TrackwrightSettings settings = received;
        return settings != null && settings.straightThroughBlocks() && format >= SPLIT_FORMAT;
    }

    public static void set(TrackwrightSettings settings, int settingsFormat) {
        format = settingsFormat;
        received = settings;
    }

    public static void clear() {
        received = null;
        format = 0;
    }
}
