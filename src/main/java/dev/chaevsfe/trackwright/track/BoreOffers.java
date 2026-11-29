package dev.chaevsfe.trackwright.track;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BoreOffers {
    private static final int OFFER_TICKS = 200;
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    private record Offer(ResourceKey<Level> dimension, BlockPos from, BlockPos to, long hash, int count, long expires, BorePlan.Rows rows) {
        boolean covers(ResourceKey<Level> level, BlockPos a, BlockPos b, long planHash, int planCount) {
            return dimension.equals(level) && hash == planHash && count == planCount && (from.equals(a) && to.equals(b) || from.equals(b) && to.equals(a));
        }
    }

    private BoreOffers() {
    }

    public static boolean confirmed(ServerPlayer player, ServerLevel level, BlockPos from, BlockPos to, BorePlan plan) {
        long now = level.getServer().getTickCount();
        long hash = ClearBedPlan.hash(plan.cells());
        int count = plan.cells().size();
        Offer offer = OFFERS.remove(player.getUUID());
        if (offer != null && now >= 0 && now < offer.expires() && offer.covers(level.dimension(), from, to, hash, count)) {
            return true;
        }
        OFFERS.put(player.getUUID(), new Offer(level.dimension(), from.immutable(), to.immutable(), hash, count, now + OFFER_TICKS, plan.rows()));
        return false;
    }

    public static @Nullable BorePlan offered(ServerPlayer player, ServerLevel level, BlockPos from, BlockPos to, BorePlan bore) {
        Offer offer = OFFERS.get(player.getUUID());
        long now = level.getServer().getTickCount();
        if (offer == null || now < 0 || now >= offer.expires() || !offer.dimension().equals(level.dimension())) {
            return null;
        }
        BorePlan.Rows rows;
        if (offer.from().equals(from) && offer.to().equals(to)) {
            rows = offer.rows();
        } else if (offer.from().equals(to) && offer.to().equals(from)) {
            rows = offer.rows().reversed();
        } else {
            return null;
        }
        if (rows.equals(bore.rows())) {
            return null;
        }
        BorePlan plan = bore.retry(level, player.getOffhandItem(), rows);
        if (plan == null || plan.problem() != null || plan.cells().isEmpty()
            || !offer.covers(level.dimension(), from, to, ClearBedPlan.hash(plan.cells()), plan.cells().size())) {
            return null;
        }
        return plan;
    }

    public static void forget(UUID player) {
        OFFERS.remove(player);
    }

    public static void clearAll() {
        OFFERS.clear();
    }
}
