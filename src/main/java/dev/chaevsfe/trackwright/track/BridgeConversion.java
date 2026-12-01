package dev.chaevsfe.trackwright.track;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.GlobalRailwayManager;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackPropagator;
import dev.chaevsfe.trackwright.mixin.TrackGraphAccessor;
import net.createmod.catnip.data.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BridgeConversion {
    private static final double CARRIAGE_REACH = 2;

    private BridgeConversion() {
    }

    public static @Nullable BezierConnection existing(Level level, BlockPos pos1, BlockPos pos2) {
        if (!level.isLoaded(pos1) || !(level.getBlockEntity(pos1) instanceof TrackBlockEntity track)) {
            return null;
        }
        BezierConnection connection = track.getConnections().get(pos2);
        return StraightConnections.isFlatStraight(connection) ? connection : null;
    }

    public static List<BlockPos> fakeTracks(Level level, BlockPos pos1, BlockPos pos2) {
        BezierConnection connection = existing(level, pos1, pos2);
        if (connection == null) {
            return List.of();
        }
        List<BlockPos> cells = new ArrayList<>(markerCells(level, connection));
        cells.sort(Comparator.comparingDouble(pos -> pos.distSqr(pos1)));
        return cells;
    }

    public static List<BlockPos> markerCells(Level level, BezierConnection connection) {
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos pos : pathCells(level, connection)) {
            if (AllBlocks.FAKE_TRACK.has(level.getBlockState(pos))) {
                cells.add(pos);
            }
        }
        return cells;
    }

    public static List<BlockPos> pathCells(Level level, BezierConnection connection) {
        BlockPos origin = connection.bePositions.getFirst();
        List<BlockPos> cells = new ArrayList<>();
        for (Map.Entry<Pair<Integer, Integer>, Double> column : LoadedColumns.filter(level, origin, connection.rasterise()).entrySet()) {
            cells.add(new BlockPos(column.getKey().getFirst(), Mth.floor(column.getValue()), column.getKey().getSecond()).offset(origin).above());
        }
        return cells;
    }

    public static @Nullable String refusal(Level level, BlockPos pos1, BlockPos pos2) {
        GlobalRailwayManager railways = railways(level);
        if (railways == null) {
            return null;
        }
        Set<TrackEdge> edges = edges(railways, pos1, pos2);
        for (TrackEdge edge : edges) {
            if (edge.getEdgeData().hasPoints()) {
                return Messages.CONVERT_POINTS;
            }
        }
        if (edges.isEmpty() || level.isClientSide() || railways.trains == null) {
            return null;
        }
        if (!level.getEntitiesOfClass(CarriageContraptionEntity.class, new AABB(pos1).minmax(new AABB(pos2)).inflate(CARRIAGE_REACH)).isEmpty()) {
            return Messages.CONVERT_TRAIN;
        }
        return trainOn(railways, edges) ? Messages.CONVERT_TRAIN : null;
    }

    public static List<TrackEdgePoint> points(Level level, BlockPos pos1, BlockPos pos2) {
        GlobalRailwayManager railways = railways(level);
        if (railways == null) {
            return List.of();
        }
        List<TrackEdgePoint> points = new ArrayList<>();
        for (TrackEdge edge : edges(railways, pos1, pos2)) {
            if (edge.getEdgeData().hasPoints()) {
                points.addAll(edge.getEdgeData().getPoints());
            }
        }
        return points;
    }

    public static boolean trainNear(Level level, BlockPos pos1, BlockPos pos2, AABB box) {
        if (!level.getEntitiesOfClass(CarriageContraptionEntity.class, box.inflate(CARRIAGE_REACH)).isEmpty()) {
            return true;
        }
        GlobalRailwayManager railways = railways(level);
        return railways != null && railways.trains != null && trainOn(railways, edges(railways, pos1, pos2));
    }

    private static @Nullable GlobalRailwayManager railways(Level level) {
        GlobalRailwayManager railways = Create.RAILWAYS == null ? null : Create.RAILWAYS.sided(level);
        return railways == null || railways.trackNetworks == null ? null : railways;
    }

    private static Set<TrackEdge> edges(GlobalRailwayManager railways, BlockPos pos1, BlockPos pos2) {
        Set<TrackEdge> edges = Collections.newSetFromMap(new IdentityHashMap<>());
        for (TrackGraph graph : railways.trackNetworks.values()) {
            for (Map<TrackNode, TrackEdge> from : ((TrackGraphAccessor) graph).trackwright$connectionsByNode().values()) {
                for (TrackEdge edge : from.values()) {
                    if (edge.isTurn() && joins(edge.getTurn(), pos1, pos2)) {
                        edges.add(edge);
                    }
                }
            }
        }
        return edges;
    }

    private static boolean trainOn(GlobalRailwayManager railways, Set<TrackEdge> edges) {
        if (edges.isEmpty() || railways.trains == null) {
            return false;
        }
        for (Train train : railways.trains.values()) {
            boolean[] on = {false};
            train.forEachTravellingPoint(point -> on[0] |= point.edge != null && edges.contains(point.edge));
            if (on[0]) {
                return true;
            }
        }
        return false;
    }

    public static void remove(ServerLevel level, ServerPlayer player, BlockPos pos1, BlockPos pos2) {
        if (!(level.getBlockEntity(pos1) instanceof TrackBlockEntity first)) {
            return;
        }
        BezierConnection connection = first.getConnections().get(pos2);
        if (!StraightConnections.isFlatStraight(connection)) {
            return;
        }
        first.removeConnection(pos2);
        if (level.getBlockEntity(pos2) instanceof TrackBlockEntity second) {
            second.removeConnection(pos1);
        }
        TrackPropagator.onRailRemoved(level, pos1, first.getBlockState());
        if (!player.isCreative()) {
            connection.addItemsToPlayer(player);
        }
        connection.spawnDestroyParticles(level);
    }

    private static boolean joins(@Nullable BezierConnection turn, BlockPos pos1, BlockPos pos2) {
        if (turn == null) {
            return false;
        }
        BlockPos first = turn.bePositions.getFirst();
        BlockPos second = turn.bePositions.getSecond();
        return first.equals(pos1) && second.equals(pos2) || first.equals(pos2) && second.equals(pos1);
    }
}
