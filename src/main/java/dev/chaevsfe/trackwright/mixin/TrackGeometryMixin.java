package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.simibubi.create.content.trains.track.TrackPlacement;
import dev.chaevsfe.trackwright.track.GeometryRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TrackPlacement.class)
public abstract class TrackGeometryMixin {
    @Inject(method = "tryConnect", at = @At("HEAD"))
    private static void trackwright$beginGeometry(Level level, Player player, BlockPos pos2, BlockState state2, ItemStack stack, boolean girder,
                                                  boolean maximiseTurn, CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir) {
        GeometryRules.begin(level);
    }

    @ModifyExpressionValue(
        method = "tryConnect",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;equal(DD)Z", ordinal = 1)
    )
    private static boolean trackwright$slopedSBend(
        boolean flat,
        @Local(name = "level") Level level,
        @Local(name = "info") TrackPlacement.PlacementInfo info,
        @Local(name = "normedAxis1") Vec3 normedAxis1,
        @Local(name = "normedAxis2") Vec3 normedAxis2,
        @Local(name = "t") double t,
        @Local(name = "u") double u,
        @Local(name = "slope") boolean slope
    ) {
        return GeometryRules.slopedSBend(flat, level, info, normedAxis1, normedAxis2, t, u, slope);
    }

    @ModifyVariable(method = "tryConnect", at = @At("STORE"), name = "targetT")
    private static double trackwright$sBendLength(
        double targetT,
        @Local(name = "level") Level level,
        @Local(name = "info") TrackPlacement.PlacementInfo info,
        @Local(name = "t") double t,
        @Local(name = "slope") boolean slope
    ) {
        return GeometryRules.sBendLength(targetT, level, info, t, slope);
    }

    @ModifyVariable(method = "tryConnect", at = @At("STORE"), name = "minHDistance")
    private static double trackwright$straightClimb(
        double minHDistance,
        @Local(name = "level") Level level,
        @Local(name = "info") TrackPlacement.PlacementInfo info,
        @Local(name = "hDistance") int hDistance,
        @Local(name = "axis1") Vec3 axis1,
        @Local(name = "axis2") Vec3 axis2
    ) {
        return GeometryRules.straightClimb(minHDistance, level, info, hDistance, axis1, axis2);
    }

    @ModifyExpressionValue(method = "tryConnect", at = @At(value = "CONSTANT", args = "floatValue=60.0f"))
    private static float trackwright$wideTurnLow(
        float low,
        @Local(name = "level") Level level,
        @Local(name = "info") TrackPlacement.PlacementInfo info,
        @Local(name = "absAngle") float absAngle,
        @Local(name = "end1") Vec3 end1,
        @Local(name = "end2") Vec3 end2,
        @Local(name = "normedAxis1") Vec3 normedAxis1,
        @Local(name = "normedAxis2") Vec3 normedAxis2
    ) {
        return GeometryRules.wideTurnLow(low, level, info, absAngle, end1, end2, normedAxis1, normedAxis2);
    }

    @ModifyExpressionValue(method = "tryConnect", at = @At(value = "CONSTANT", args = "floatValue=300.0f"))
    private static float trackwright$wideTurnHigh(float high, @Local(name = "info") TrackPlacement.PlacementInfo info) {
        return GeometryRules.wideTurnHigh(high, info);
    }

    @ModifyVariable(method = "tryConnect", at = @At("STORE"), name = "turnSizeToFitAscend")
    private static double trackwright$widestTurn(
        double fitAscend,
        @Local(name = "level") Level level,
        @Local(name = "info") TrackPlacement.PlacementInfo info,
        @Local(name = "turnSize") double turnSize,
        @Local(name = "minTurnSize") LocalDoubleRef minTurnSize,
        @Local(name = "ninety") boolean ninety
    ) {
        return GeometryRules.widestTurn(fitAscend, level, info, turnSize, minTurnSize.get(), ninety, minTurnSize::set);
    }
}
