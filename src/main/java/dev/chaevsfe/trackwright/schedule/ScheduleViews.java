package dev.chaevsfe.trackwright.schedule;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import dev.chaevsfe.trackwright.TagReads;
import dev.chaevsfe.trackwright.network.TrackwrightNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ScheduleViews {
    public static final String KEY = "Trackwright";
    private static final ResourceLocation RENAME = Create.asResource("rename");
    private static final String STEP = "Step";
    private static final String TOKEN = "Token";
    private static final String TEXT = "Text";
    private static final String ENTRIES = "Entries";
    private static final String INSTRUCTION = "Instruction";
    private static final String ID = "Id";
    private static final String DATA = "Data";
    private static final String LABEL = "Actors: ";
    private static final String ALL = "All";
    private static final String MECHANICAL = "Mechanical ";
    private static final String CUT = ".";
    private static final String SECTION = String.valueOf(ChatFormatting.PREFIX_CODE);
    private static final int TITLE_WIDTH = 119;
    private static final int WIDEST = 10;
    private static final byte[] ADVANCES = {
        4, 2, 4, 6, 6, 6, 6, 2, 4, 4, 4, 6, 2, 6, 2, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 2, 2, 5, 6, 5, 6,
        7, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 4, 6, 6,
        3, 6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6, 6, 6,
        6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6, 4, 2, 4, 7
    };
    private static final Map<UUID, Long> TOKENS = new ConcurrentHashMap<>();
    private static final Set<UUID> OPEN = ConcurrentHashMap.newKeySet();
    private static final SecureRandom RANDOM = new SecureRandom();

    private ScheduleViews() {
    }

    public static ItemStack view(ServerPlayer player, ItemStack held) {
        UUID id = player.getUUID();
        CompoundTag schedule = held.get(AllDataComponents.TRAIN_SCHEDULE);
        if (TrackwrightNetwork.hasTrackwright(player) || schedule == null || !ActorSteps.contains(schedule)) {
            OPEN.remove(id);
            return held;
        }
        long token = TOKENS.computeIfAbsent(id, key -> RANDOM.nextLong());
        OPEN.add(id);
        ItemStack copy = held.copy();
        copy.set(AllDataComponents.TRAIN_SCHEDULE, standIns(schedule, token));
        return copy;
    }

    public static boolean restore(ServerPlayer player, Schedule edited) {
        UUID id = player.getUUID();
        Long token = TOKENS.get(id);
        if (!OPEN.remove(id) || token == null) {
            return false;
        }
        List<ScheduleEntry> entries = new ArrayList<>(edited.entries.size());
        for (ScheduleEntry entry : edited.entries) {
            CompoundTag step = stepOf(entry.instruction, token);
            if (step == null) {
                entries.add(entry);
                continue;
            }
            ActorStepInstruction instruction = new ActorStepInstruction();
            instruction.setData(player.registryAccess(), step);
            entries.add(new ScheduleEntry(instruction, new ArrayList<>()));
        }
        edited.entries = entries;
        return true;
    }

    public static void forget(UUID player) {
        OPEN.remove(player);
        TOKENS.remove(player);
    }

    public static void clearAll() {
        OPEN.clear();
        TOKENS.clear();
    }

    private static CompoundTag standIns(CompoundTag schedule, long token) {
        CompoundTag out = schedule.copy();
        String step = ActorSteps.ID.toString();
        for (Tag tag : out.getList(ENTRIES, Tag.TAG_COMPOUND)) {
            if (!(tag instanceof CompoundTag entry)) {
                continue;
            }
            CompoundTag instruction = entry.getCompound(INSTRUCTION);
            if (!TagReads.stringOr(instruction, ID, "").equals(step)) {
                continue;
            }
            CompoundTag data = instruction.getCompound(DATA);
            CompoundTag ours = new CompoundTag();
            ours.put(STEP, data.copy());
            ours.putLong(TOKEN, token);
            CompoundTag standInData = new CompoundTag();
            standInData.putString(TEXT, label(data));
            standInData.put(KEY, ours);
            CompoundTag standIn = new CompoundTag();
            standIn.putString(ID, RENAME.toString());
            standIn.put(DATA, standInData);
            entry.put(INSTRUCTION, standIn);
            entry.remove("Conditions");
        }
        return out;
    }

    private static CompoundTag stepOf(ScheduleInstruction instruction, long token) {
        if (!RENAME.equals(instruction.getId())) {
            return null;
        }
        CompoundTag ours = instruction.getData().getCompound(KEY);
        if (TagReads.longOr(ours, TOKEN, ~token) != token) {
            return null;
        }
        return ours.getCompound(STEP).copy();
    }

    private static String label(CompoundTag data) {
        String actor = TagReads.stringOr(data, ActorStepInstruction.ACTOR, "");
        boolean on = TagReads.intOr(data, ActorStepInstruction.MODE, ActorStepInstruction.TURN_ON) != ActorStepInstruction.TURN_OFF;
        String mode = on ? " on" : " off";
        return LABEL + fit(name(actor), TITLE_WIDTH - width(LABEL) - width(mode)) + mode;
    }

    private static String name(String actor) {
        if (actor.isEmpty()) {
            return ALL;
        }
        ItemStack stack = ActorSwitch.stackOf(actor);
        if (stack == null || stack.isEmpty()) {
            return path(actor);
        }
        String key = stack.getItem().getDescriptionId();
        Language language = Language.getInstance();
        if (!language.has(key)) {
            return path(actor);
        }
        String name = plain(language.getOrDefault(key));
        if (name.startsWith(MECHANICAL) && name.length() > MECHANICAL.length()) {
            name = name.substring(MECHANICAL.length()).strip();
        }
        return name.isEmpty() ? path(actor) : name;
    }

    private static String path(String actor) {
        ResourceLocation id = ResourceLocation.tryParse(actor);
        return id == null ? plain(actor) : id.getPath();
    }

    private static String plain(String text) {
        return ChatFormatting.stripFormatting(text).replace(SECTION, "").strip();
    }

    private static String fit(String name, int room) {
        int used = width(name);
        if (used <= room) {
            return name;
        }
        int end = name.length();
        used += width(CUT);
        while (end > 0 && used > room) {
            end--;
            used -= advance(name.charAt(end));
        }
        if (end > 0 && Character.isHighSurrogate(name.charAt(end - 1))) {
            end--;
        }
        return name.substring(0, end).stripTrailing() + CUT;
    }

    private static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += advance(text.charAt(i));
        }
        return width;
    }

    private static int advance(char c) {
        int index = c - ' ';
        return index >= 0 && index < ADVANCES.length ? ADVANCES[index] : WIDEST;
    }
}
