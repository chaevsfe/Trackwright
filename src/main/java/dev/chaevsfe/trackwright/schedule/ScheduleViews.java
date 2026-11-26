package dev.chaevsfe.trackwright.schedule;

import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.AllSchedules;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import com.zurrtum.create.content.trains.schedule.Schedule;
import com.zurrtum.create.content.trains.schedule.ScheduleEntry;
import com.zurrtum.create.content.trains.schedule.destination.ScheduleInstruction;
import dev.chaevsfe.trackwright.network.TrackwrightNetwork;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
    private static final String STEP = "Step";
    private static final String TOKEN = "Token";
    private static final String TEXT = "Text";
    private static final String ENTRIES = "Entries";
    private static final String INSTRUCTION = "Instruction";
    private static final String ID = "Id";
    private static final String DATA = "Data";
    private static final String LABEL = "Switch Train Actors: ";
    private static final String ALL = "All actors";
    private static final Map<UUID, Long> TOKENS = new ConcurrentHashMap<>();
    private static final Set<UUID> OPEN = ConcurrentHashMap.newKeySet();
    private static final SecureRandom RANDOM = new SecureRandom();

    private ScheduleViews() {
    }

    public static ItemStack view(ServerPlayer player, ItemStack held) {
        if (player instanceof DeployerPlayer) {
            return held;
        }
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
            ActorStepInstruction instruction = new ActorStepInstruction(ActorSteps.ID);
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
        return LABEL + name(actor) + (on ? " on" : " off");
    }

    private static String name(String actor) {
        if (actor.isEmpty()) {
            return ALL;
        }
        ItemStack stack = ActorSwitch.stackOf(actor);
        if (stack == null || stack.isEmpty()) {
            return actor;
        }
        String key = stack.getItem().getDescriptionId();
        Language language = Language.getInstance();
        return language.has(key) ? language.getOrDefault(key) : actor;
    }
}
