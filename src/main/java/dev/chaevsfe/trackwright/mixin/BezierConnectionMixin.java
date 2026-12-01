package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.track.BezierConnection;
import dev.chaevsfe.trackwright.track.CurvePickup;
import dev.chaevsfe.trackwright.track.SnrConnections;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BezierConnection.class)
public abstract class BezierConnectionMixin {
    @Unique
    private static boolean trackwright$paying;

    @WrapMethod(method = "addItemsToPlayer")
    private void trackwright$refundAsCharged(Player player, Operation<Void> original) {
        BezierConnection self = (BezierConnection) (Object) this;
        BezierConnection paid = trackwright$paying ? self : trackwright$charged(self, player.level());
        if (paid == self) {
            original.call(player);
            return;
        }
        trackwright$paying = true;
        try {
            paid.addItemsToPlayer(player);
        } finally {
            trackwright$paying = false;
        }
    }

    @WrapMethod(method = "spawnItems")
    private void trackwright$dropAsCharged(Level level, Operation<Void> original) {
        BezierConnection self = (BezierConnection) (Object) this;
        BezierConnection paid = trackwright$paying ? self : trackwright$charged(self, level);
        if (paid == self) {
            original.call(level);
            return;
        }
        trackwright$paying = true;
        try {
            paid.spawnItems(level);
        } finally {
            trackwright$paying = false;
        }
    }

    @Unique
    private static BezierConnection trackwright$charged(BezierConnection copy, Level level) {
        BezierConnection primary = copy;
        if (!copy.isPrimary()) {
            primary = copy.secondary();
            SnrConnections.copy(copy, primary);
        }
        return CurvePickup.charged(level, primary, primary.bePositions.getFirst(), primary.getKey());
    }
}
