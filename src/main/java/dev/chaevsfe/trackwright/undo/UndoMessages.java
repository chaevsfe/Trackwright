package dev.chaevsfe.trackwright.undo;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class UndoMessages {
    public static final String DONE = "trackwright.undo.done";
    public static final String RETURNED = "trackwright.undo.returned";
    public static final String ITEMS = "trackwright.undo.items";
    public static final String NOTHING = "trackwright.undo.nothing";
    public static final String OTHER_DIMENSION = "trackwright.undo.other_dimension";
    public static final String NOT_LOADED = "trackwright.undo.not_loaded";
    public static final String TOO_FAR = "trackwright.undo.too_far";
    public static final String NOT_ALLOWED = "trackwright.undo.not_allowed";
    public static final String PROTECTED = "trackwright.undo.protected";
    public static final String SYMMETRY = "trackwright.undo.symmetry";
    public static final String CHANGED = "trackwright.undo.changed";
    public static final String JOINED = "trackwright.undo.joined";
    public static final String TRAIN = "trackwright.undo.train";
    public static final String POINTS = "trackwright.undo.points";
    public static final String IN_THE_WAY = "trackwright.undo.in_the_way";
    public static final String CONVERTED = "trackwright.undo.converted";
    public static final String PLAYERS_ONLY = "trackwright.undo.players_only";
    public static final String PUT_BACK = "trackwright.undo.put_back";
    public static final String PUT_BACK_FREE = "trackwright.undo.put_back_free";
    public static final String REFUND_MISSING = "trackwright.undo.refund_missing";
    public static final String PICKUP_CHANGED = "trackwright.undo.pickup_changed";
    public static final String PICKUP_IN_WAY = "trackwright.undo.pickup_in_way";
    public static final String PICKUP_TRAIN = "trackwright.undo.pickup_train";

    private static final Map<String, String> FALLBACKS = Map.ofEntries(
        Map.entry(DONE, "Undid your last track placement"),
        Map.entry(RETURNED, "Undid your last track placement and returned %s"),
        Map.entry(ITEMS, "%s %s"),
        Map.entry(NOTHING, "Nothing to undo: no track laid or picked up by you in the last 2 minutes"),
        Map.entry(OTHER_DIMENSION, "Your last track placement is in another dimension"),
        Map.entry(NOT_LOADED, "Part of your last track placement is not loaded"),
        Map.entry(TOO_FAR, "Walk closer to your last track placement to undo it"),
        Map.entry(NOT_ALLOWED, "You cannot change blocks here"),
        Map.entry(PROTECTED, "Part of your last track placement is protected"),
        Map.entry(SYMMETRY, "Put the Wand of Symmetry out of your hotbar first"),
        Map.entry(CHANGED, "Your last track placement has changed since you laid it"),
        Map.entry(JOINED, "Another track now joins your last track placement"),
        Map.entry(TRAIN, "A train is on your last track placement"),
        Map.entry(POINTS, "Remove the stations, signals and observers on your last track placement first"),
        Map.entry(IN_THE_WAY, "Something is standing where blocks would be put back"),
        Map.entry(CONVERTED, "Track laid over a straight through blocks cannot be undone"),
        Map.entry(PLAYERS_ONLY, "Only a player can undo a track placement"),
        Map.entry(PUT_BACK, "Put back the track you picked up and took %s"),
        Map.entry(PUT_BACK_FREE, "Put back the track you picked up"),
        Map.entry(REFUND_MISSING, "You no longer have the %s that picking up this track gave you"),
        Map.entry(PICKUP_CHANGED, "The ends of the track you picked up have changed"),
        Map.entry(PICKUP_IN_WAY, "Track now stands where the track you picked up was"),
        Map.entry(PICKUP_TRAIN, "A train is where the track you picked up would go back")
    );

    private UndoMessages() {
    }

    public static MutableComponent text(String key, Object... arguments) {
        return Component.translatableWithFallback(key, FALLBACKS.get(key), arguments);
    }

    static MutableComponent refusal(String key, Object... arguments) {
        return text(key, arguments).withStyle(ChatFormatting.RED);
    }

    static MutableComponent done(List<ItemStack> returned) {
        MutableComponent items = items(returned);
        if (items == null) {
            return text(DONE).withStyle(ChatFormatting.GREEN);
        }
        return text(RETURNED, items).withStyle(ChatFormatting.GREEN);
    }

    public static @Nullable MutableComponent items(List<ItemStack> stacks) {
        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (ItemStack stack : stacks) {
            int index = -1;
            for (int i = 0; i < kinds.size(); i++) {
                if (ItemStack.isSameItemSameComponents(kinds.get(i), stack)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                kinds.add(stack);
                counts.add(stack.getCount());
            } else {
                counts.set(index, counts.get(index) + stack.getCount());
            }
        }
        if (kinds.isEmpty()) {
            return null;
        }
        MutableComponent items = Component.empty();
        for (int i = 0; i < kinds.size(); i++) {
            if (i > 0) {
                items.append(Component.literal(", "));
            }
            items.append(text(ITEMS, Component.literal(Integer.toString(counts.get(i))), kinds.get(i).getHoverName()));
        }
        return items;
    }
}
