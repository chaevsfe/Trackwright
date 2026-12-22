package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RailSplit {
    private static final int STEPS_LEFT_TO_CREATE = 1;
    private static final double PARALLEL = 1 / 64.0;

    private RailSplit() {
    }

    public enum Verdict {
        READY,
        ACROSS,
        TAKEN
    }

    public record Target(BlockPos cell, StraightConnections.Line line) {
    }

    public static final class ShapeQuery extends BlockPlaceContext {
        private ShapeQuery(Player player, ItemStack stack, BlockHitResult hit) {
            super(player, InteractionHand.MAIN_HAND, stack, hit);
        }
    }

    public static boolean matches(ItemStack stack, BezierConnection connection) {
        return CurvePickup.holdsTrack(stack) && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof TrackBlock track
            && track.getMaterial() == connection.getMaterial();
    }

    public static @Nullable Target target(BezierConnection connection, Vec3 aim) {
        if (!StraightConnections.isFlatStraight(connection)) {
            return null;
        }
        BlockPos first = connection.bePositions.getFirst();
        BlockPos second = connection.bePositions.getSecond();
        StraightConnections.Line line = StraightConnections.line(first,
            new Vec3(Integer.signum(second.getX() - first.getX()), 0, Integer.signum(second.getZ() - first.getZ())));
        Integer length = line == null ? null : line.stepOf(second);
        if (length == null) {
            return null;
        }
        Vec3 along = aim.subtract(Vec3.atCenterOf(first));
        double steps = (along.x * line.stepX() + along.z * line.stepZ()) / (line.stepX() * line.stepX() + line.stepZ() * line.stepZ());
        int step = (int) Math.round(steps);
        if (step <= STEPS_LEFT_TO_CREATE || step >= length - STEPS_LEFT_TO_CREATE) {
            return null;
        }
        return new Target(line.at(step), line);
    }

    public static BlockHitResult hit(BlockPos cell) {
        return new BlockHitResult(Vec3.atCenterOf(cell), Direction.UP, cell, false);
    }

    public static Verdict judge(Level level, Player player, ItemStack stack, Target target) {
        BlockPos cell = target.cell();
        ShapeQuery query = new ShapeQuery(player, stack, hit(cell));
        if (!query.replacingClickedOnBlock() || !query.getClickedPos().equals(cell)) {
            return Verdict.TAKEN;
        }
        BlockState picked = Block.byItem(stack.getItem()).getStateForPlacement(query);
        if (picked == null || !picked.hasProperty(TrackBlock.SHAPE)) {
            return Verdict.TAKEN;
        }
        Vec3 axis = picked.getValue(TrackBlock.SHAPE).getAxes().getFirst();
        BlockState flat = PlacementRules.flattened(picked, axis);
        if (!flat.canSurvive(level, cell)
            || !level.isUnobstructed(null, flat.getCollisionShape(level, cell).move(cell.getX(), cell.getY(), cell.getZ()))) {
            return Verdict.TAKEN;
        }
        boolean along = Math.abs(axis.x * target.line().stepZ() - axis.z * target.line().stepX()) < PARALLEL;
        return along ? Verdict.READY : Verdict.ACROSS;
    }
}
