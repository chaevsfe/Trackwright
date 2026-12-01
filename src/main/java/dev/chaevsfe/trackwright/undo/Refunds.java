package dev.chaevsfe.trackwright.undo;

import com.zurrtum.create.AllDataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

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

    static int count(Inventory inventory, ItemStack stack) {
        int found = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack here = inventory.getItem(slot);
            if (!here.isEmpty() && ItemStack.isSameItemSameComponents(stripped(here), stack)) {
                found += here.getCount();
            }
        }
        return found;
    }

    static @Nullable ItemStack missing(Inventory inventory, List<ItemStack> refund) {
        for (ItemStack stack : refund) {
            if (count(inventory, stack) < stack.getCount()) {
                return stack;
            }
        }
        return null;
    }

    static void take(ServerPlayer player, List<ItemStack> refund) {
        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        for (ItemStack stack : refund) {
            int left = stack.getCount();
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
                    if (slot == selected ^ pass == 1) {
                        continue;
                    }
                    ItemStack here = inventory.getItem(slot);
                    if (here.isEmpty() || !ItemStack.isSameItemSameComponents(stripped(here), stack)) {
                        continue;
                    }
                    int taken = Math.min(left, here.getCount());
                    here.shrink(taken);
                    left -= taken;
                }
            }
        }
        inventory.setChanged();
    }
}
