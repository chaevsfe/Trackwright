package dev.chaevsfe.trackwright.undo;

import com.simibubi.create.AllDataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class Refunds {
    private static final double DROP_REACH = 4;

    private Refunds() {
    }

    public static List<ItemStack> capture(ServerPlayer player, Runnable give) {
        Inventory inventory = player.getInventory();
        List<ItemStack> before = tally(inventory);
        AABB box = player.getBoundingBox().inflate(DROP_REACH);
        Set<ItemEntity> around = Collections.newSetFromMap(new IdentityHashMap<>());
        around.addAll(player.level().getEntitiesOfClass(ItemEntity.class, box));
        give.run();
        List<ItemStack> refund = new ArrayList<>();
        for (ItemStack kind : tally(inventory)) {
            int gained = kind.getCount() - countIn(before, kind);
            if (gained > 0) {
                merge(refund, kind.copyWithCount(gained));
            }
        }
        for (ItemEntity entity : player.level().getEntitiesOfClass(ItemEntity.class, box)) {
            if (!around.contains(entity) && !entity.getItem().isEmpty()) {
                merge(refund, stripped(entity.getItem()));
            }
        }
        return List.copyOf(refund);
    }

    static ItemStack stripped(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.remove(AllDataComponents.TRACK_CONNECTING_FROM);
        copy.remove(AllDataComponents.TRACK_EXTENDED_CURVE);
        return copy;
    }

    static List<ItemStack> tally(Inventory inventory) {
        List<ItemStack> kinds = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                merge(kinds, stripped(stack));
            }
        }
        return kinds;
    }

    static void merge(List<ItemStack> kinds, ItemStack stack) {
        for (ItemStack kind : kinds) {
            if (ItemStack.isSameItemSameComponents(kind, stack)) {
                kind.grow(stack.getCount());
                return;
            }
        }
        kinds.add(stack.copy());
    }

    static int countIn(List<ItemStack> kinds, ItemStack stack) {
        for (ItemStack kind : kinds) {
            if (ItemStack.isSameItemSameComponents(kind, stack)) {
                return kind.getCount();
            }
        }
        return 0;
    }
}
