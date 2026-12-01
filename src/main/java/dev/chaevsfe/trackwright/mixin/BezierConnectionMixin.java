package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.track.BezierConnection;
import dev.chaevsfe.trackwright.track.SnrConnections;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BezierConnection.class)
public abstract class BezierConnectionMixin {
    @WrapMethod(method = "addItemsToPlayer")
    private void trackwright$refundAsCharged(Player player, Operation<Void> original) {
        BezierConnection self = (BezierConnection) (Object) this;
        if (self.isPrimary()) {
            original.call(player);
            return;
        }
        trackwright$charged(self).addItemsToPlayer(player);
    }

    @WrapMethod(method = "spawnItems")
    private void trackwright$dropAsCharged(Level level, Operation<Void> original) {
        BezierConnection self = (BezierConnection) (Object) this;
        if (self.isPrimary()) {
            original.call(level);
            return;
        }
        trackwright$charged(self).spawnItems(level);
    }

    @Unique
    private static BezierConnection trackwright$charged(BezierConnection copy) {
        BezierConnection twin = copy.secondary();
        SnrConnections.copy(copy, twin);
        return twin;
    }
}
