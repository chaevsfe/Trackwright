package dev.chaevsfe.trackwright.track;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.Map;

public final class PickupMessages {
    public static final String DONE = "trackwright.pickup.done";
    public static final String DONE_CREATIVE = "trackwright.pickup.done_creative";
    public static final String OFF = "trackwright.pickup.off";
    public static final String NOT_ALLOWED = "trackwright.pickup.not_allowed";
    public static final String NOT_LOADED = "trackwright.pickup.not_loaded";
    public static final String GONE = "trackwright.pickup.gone";
    public static final String TOO_FAR = "trackwright.pickup.too_far";
    public static final String WRONG_TRACK = "trackwright.pickup.wrong_track";
    public static final String KEPT_END = "trackwright.pickup.kept_end";
    public static final String KEPT_END_BOTH = "trackwright.pickup.kept_end_both";
    public static final String POINTS = "trackwright.pickup.points";
    public static final String POINTS_JOINT = "trackwright.pickup.points_joint";
    public static final String POINT_SIGNAL = "trackwright.pickup.point.signal";
    public static final String POINT_STATION = "trackwright.pickup.point.station";
    public static final String POINT_OBSERVER = "trackwright.pickup.point.observer";
    public static final String POINT_OTHER = "trackwright.pickup.point.other";
    public static final String TRAIN = "trackwright.pickup.train";
    public static final String PROTECTED = "trackwright.pickup.protected";
    public static final String NOT_READY = "trackwright.pickup.not_ready";
    public static final String NEEDS_SERVER = "trackwright.guide.pickup_needs_server";

    private static final Map<String, String> FALLBACKS = Map.ofEntries(
        Map.entry(DONE, "Picked up the track and got %s back; let go of sneak to place its free end"),
        Map.entry(DONE_CREATIVE, "Picked up the track; let go of sneak to place its free end"),
        Map.entry(OFF, "Picking up track is off on this server"),
        Map.entry(NOT_ALLOWED, "You cannot change track here"),
        Map.entry(NOT_LOADED, "Part of this track is not loaded"),
        Map.entry(GONE, "That track is no longer there"),
        Map.entry(TOO_FAR, "Walk closer to the track to pick it up"),
        Map.entry(WRONG_TRACK, "Hold %s to pick up this track"),
        Map.entry(KEPT_END, "A curve cannot start at the end you keep; aim nearer the other end"),
        Map.entry(KEPT_END_BOTH, "Neither end of this track can start a curve"),
        Map.entry(POINTS, "Remove the %s on this track first"),
        Map.entry(POINTS_JOINT, "Remove the %s on the track this one bends first"),
        Map.entry(POINT_SIGNAL, "signal"),
        Map.entry(POINT_STATION, "station"),
        Map.entry(POINT_OBSERVER, "observer"),
        Map.entry(POINT_OTHER, "track equipment"),
        Map.entry(TRAIN, "A train is on or next to this track"),
        Map.entry(PROTECTED, "This track is protected"),
        Map.entry(NOT_READY, "This track was just laid; try again in a moment"),
        Map.entry(NEEDS_SERVER, "Picking up track needs a newer Trackwright on the server")
    );

    private PickupMessages() {
    }

    public static MutableComponent component(String key, Object... arguments) {
        return Component.translatableWithFallback(key, FALLBACKS.get(key), arguments);
    }

    public static boolean isOwn(Component component) {
        return component.getContents() instanceof TranslatableContents translatable && FALLBACKS.containsKey(translatable.getKey());
    }
}
