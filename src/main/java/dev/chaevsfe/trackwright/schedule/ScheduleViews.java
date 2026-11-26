package dev.chaevsfe.trackwright.schedule;

import com.google.common.collect.MapMaker;
import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.AllSchedules;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import com.zurrtum.create.content.trains.schedule.Schedule;
import com.zurrtum.create.content.trains.schedule.ScheduleEntry;
import com.zurrtum.create.content.trains.schedule.destination.ScheduleInstruction;
import dev.chaevsfe.trackwright.network.TrackwrightNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ScheduleViews {
    public static final String KEY = "Trackwright";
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
    private static final Map<ServerPlayer, Long> TOKENS = new MapMaker().weakKeys().makeMap();
    private static final Set<ServerPlayer> OPEN = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());
    private static final SecureRandom RANDOM = new SecureRandom();

    private ScheduleViews() {
    }

    public static ItemStack view(ServerPlayer player, ItemStack held) {
        if (player instanceof DeployerPlayer) {
            return held;
        }
        CompoundTag schedule = held.get(AllDataComponents.TRAIN_SCHEDULE);
        if (TrackwrightNetwork.hasTrackwright(player) || schedule == null || !ActorSteps.contains(schedule)) {
            OPEN.remove(player);
            return held;
        }
        long token = TOKENS.computeIfAbsent(player, key -> RANDOM.nextLong());
        OPEN.add(player);
        ItemStack copy = held.copy();
        copy.set(AllDataComponents.TRAIN_SCHEDULE, standIns(schedule, token));
        return copy;
    }

    public static boolean restore(ServerPlayer player, Schedule edited) {
        Long token = TOKENS.get(player);
        if (!OPEN.remove(player) || token == null) {
            return false;
        }
        List<ScheduleEntry> entries = new ArrayList<>(edited.entries.size());
        for (ScheduleEntry entry : edited.entries) {
            CompoundTag step = stepOf(entry.instruction, token);
            if (step == null) {
                entries.add(entry);
                continue;
            }
            ActorStepInstruction instruction = new ActorStepInstruction(ActorSteps.ID);
            instruction.setData(player.registryAccess(), step);
            entries.add(new ScheduleEntry(instruction, new ArrayList<>()));
        }
        edited.entries = entries;
        return true;
    }

    public static void forget(ServerPlayer player) {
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
        for (Tag tag : out.getListOrEmpty(ENTRIES)) {
            if (!(tag instanceof CompoundTag entry)) {
                continue;
            }
            CompoundTag instruction = entry.getCompoundOrEmpty(INSTRUCTION);
            if (!instruction.getStringOr(ID, "").equals(step)) {
                continue;
            }
            CompoundTag data = instruction.getCompoundOrEmpty(DATA);
            CompoundTag ours = new CompoundTag();
            ours.put(STEP, data.copy());
            ours.putLong(TOKEN, token);
            CompoundTag standInData = new CompoundTag();
            standInData.putString(TEXT, label(data));
            standInData.put(KEY, ours);
            CompoundTag standIn = new CompoundTag();
            standIn.putString(ID, AllSchedules.RENAME.toString());
            standIn.put(DATA, standInData);
            entry.put(INSTRUCTION, standIn);
            entry.remove("Conditions");
        }
        return out;
    }

    private static CompoundTag stepOf(ScheduleInstruction instruction, long token) {
        if (!AllSchedules.RENAME.equals(instruction.getId())) {
            return null;
        }
        CompoundTag ours = instruction.getData().getCompoundOrEmpty(KEY);
        if (ours.getLongOr(TOKEN, ~token) != token) {
            return null;
        }
        return ours.getCompoundOrEmpty(STEP).copy();
    }

    private static String label(CompoundTag data) {
        String actor = data.getStringOr(ActorStepInstruction.ACTOR, "");
        boolean on = data.getIntOr(ActorStepInstruction.MODE, ActorStepInstruction.TURN_ON) != ActorStepInstruction.TURN_OFF;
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
        Identifier id = Identifier.tryParse(actor);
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
