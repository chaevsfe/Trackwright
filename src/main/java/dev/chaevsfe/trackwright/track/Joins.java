package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Joins {
    private Joins() {
    }

    public static boolean passable(Level level, BezierConnection curve, Vec3 axis1, Vec3 axis2, TrackMaterial material) {
        Vec3 start1 = curve.starts.getFirst();
        Vec3 start2 = curve.starts.getSecond();
        TrackNode back1 = node(level, start1.subtract(axis1), curve.normals.getFirst());
        TrackNode end1 = node(level, start1, curve.normals.getFirst());
        TrackNode end2 = node(level, start2, curve.normals.getSecond());
        TrackNode back2 = node(level, start2.subtract(axis2), curve.normals.getSecond());
        TrackEdge into = new TrackEdge(back1, end1, null, material);
        TrackEdge along = new TrackEdge(end1, end2, curve, material);
        TrackEdge out = new TrackEdge(end2, back2, null, material);
        return into.canTravelTo(along) && along.canTravelTo(out);
    }

    private static TrackNode node(Level level, Vec3 at, Vec3 normal) {
        return new TrackNode(new TrackNodeLocation(at).in(level), 0, normal);
    }
}
