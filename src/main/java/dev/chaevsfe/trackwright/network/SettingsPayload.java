package dev.chaevsfe.trackwright.network;

import dev.chaevsfe.trackwright.TagReads;
import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.config.BoreMode;
import dev.chaevsfe.trackwright.config.BoreProfile;
import dev.chaevsfe.trackwright.config.MarkerMode;
import dev.chaevsfe.trackwright.config.ServerConfig;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SettingsPayload(int version, CompoundTag fields) implements CustomPacketPayload {
    public static final int VERSION = 4;
    public static final Type<SettingsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Trackwright.MOD_ID, "settings"));
    public static final StreamCodec<ByteBuf, SettingsPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, SettingsPayload::version,
        ByteBufCodecs.COMPOUND_TAG, SettingsPayload::fields,
        SettingsPayload::new
    );

    public static SettingsPayload of(TrackwrightSettings settings) {
        CompoundTag fields = new CompoundTag();
        fields.putBoolean(ServerConfig.STRAIGHT_THROUGH_BLOCKS, settings.straightThroughBlocks());
        fields.putInt(ServerConfig.MAX_CONNECTION_LENGTH, settings.maxConnectionLength());
        fields.putBoolean(ServerConfig.PROTECT_TRAIN_PASSENGERS, settings.protectTrainPassengers());
        fields.putString(ServerConfig.BORE_THROUGH_BLOCKS, settings.boreThroughBlocks().id());
        fields.putInt(ServerConfig.BORE_HEADROOM, settings.boreHeadroom());
        fields.putInt(ServerConfig.BORE_WIDTH_MAX, settings.boreWidthMax());
        fields.putInt(ServerConfig.BORE_HEADROOM_MAX, settings.boreHeadroomMax());
        fields.put(ServerConfig.BORE_PROFILE_DEFAULT, profileTag(settings.boreProfileDefault()));
        fields.putBoolean(ServerConfig.BORE_LAVA_CHECK, settings.boreLavaCheck());
        fields.putDouble(ServerConfig.BORE_MAX_HARDNESS, settings.boreMaxHardness());
        fields.putBoolean(ServerConfig.REFUSE_BLOCKED_TRACK_ENDS, settings.refuseBlockedTrackEnds());
        fields.putBoolean(ServerConfig.PROTECT_TRACK_EQUIPMENT, settings.protectTrackEquipment());
        fields.putBoolean(ServerConfig.ROLLERS_SKIP_AIR_PAVING, settings.rollersSkipAirPaving());
        fields.putBoolean(ServerConfig.ROLLERS_CLEAR_POWDER_SNOW, settings.rollersClearPowderSnow());
        fields.putBoolean(ServerConfig.ROLLERS_IGNORE_FLUIDS, settings.rollersIgnoreFluids());
        fields.putBoolean(ServerConfig.CONTRAPTION_CONTROLS_SCHEDULE, settings.contraptionControlsSchedule());
        fields.putBoolean(ServerConfig.TRAIN_DRILLS_FULL_FACE, settings.trainDrillsFullFace());
        fields.putBoolean(ServerConfig.ROLLERS_NEED_GROUND, settings.rollersNeedGround());
        fields.putBoolean(ServerConfig.ROLLER_RESHAPE, settings.rollerReshape());
        fields.putBoolean(ServerConfig.CONTRAPTION_CONTROLS_HOTKEYS, settings.contraptionControlsHotkeys());
        fields.putString(ServerConfig.UNBREAKABLE_MARKERS, settings.unbreakableMarkers().id());
        fields.putString(ServerConfig.CLEAR_TRACK_BED, settings.clearTrackBed().id());
        fields.putBoolean(ServerConfig.BORE_SLOPE_CLEARANCE, settings.boreSlopeClearance());
        fields.putInt(ServerConfig.BORE_FALLING_COLUMN, settings.boreFallingColumn());
        fields.putBoolean(ServerConfig.BORE_WATER_CHECK, settings.boreWaterCheck());
        fields.putDouble(ServerConfig.MIN_TURN_RADIUS, settings.minTurnRadius());
        fields.putInt(ServerConfig.MAX_TURN_ANGLE, settings.maxTurnAngle());
        fields.putInt(ServerConfig.STEEPEST_CLIMB, settings.steepestClimb());
        fields.putBoolean(ServerConfig.SLOPED_S_BENDS, settings.slopedSBends());
        fields.putBoolean(ServerConfig.PICK_UP_CONNECTIONS, settings.pickUpConnections());
        return new SettingsPayload(VERSION, fields);
    }

    public static CompoundTag profileTag(BoreProfile profile) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(ServerConfig.LEFT, profile.left());
        tag.putInt(ServerConfig.RIGHT, profile.right());
        tag.putInt(ServerConfig.UP, profile.up());
        return tag;
    }

    public boolean shapesBore() {
        return fields.contains(ServerConfig.BORE_PROFILE_DEFAULT, Tag.TAG_COMPOUND);
    }

    public TrackwrightSettings settings() {
        int headroom = TagReads.intOr(fields, ServerConfig.BORE_HEADROOM, 0);
        int length = TagReads.intOr(fields, ServerConfig.MAX_CONNECTION_LENGTH, TrackwrightSettings.MIN_CONNECTION_LENGTH);
        CompoundTag profile = fields.contains(ServerConfig.BORE_PROFILE_DEFAULT, Tag.TAG_COMPOUND) ? fields.getCompound(ServerConfig.BORE_PROFILE_DEFAULT) : null;
        BoreProfile defaultProfile = profile == null
            ? new BoreProfile(0, 0, headroom)
            : new BoreProfile(TagReads.intOr(profile, ServerConfig.LEFT, 0), TagReads.intOr(profile, ServerConfig.RIGHT, 0), TagReads.intOr(profile, ServerConfig.UP, headroom));
        return new TrackwrightSettings(
            TagReads.booleanOr(fields, ServerConfig.STRAIGHT_THROUGH_BLOCKS, false),
            length >= TrackwrightSettings.MAX_CONNECTION_LENGTH,
            length,
            TagReads.booleanOr(fields, ServerConfig.PROTECT_TRAIN_PASSENGERS, false),
            BoreMode.byId(TagReads.stringOr(fields, ServerConfig.BORE_THROUGH_BLOCKS, BoreMode.OFF.id())),
            TagReads.intOr(fields, ServerConfig.BORE_WIDTH_MAX, defaultProfile.width()),
            TagReads.intOr(fields, ServerConfig.BORE_HEADROOM_MAX, defaultProfile.up()),
            defaultProfile,
            TagReads.booleanOr(fields, ServerConfig.BORE_LAVA_CHECK, false),
            TagReads.doubleOr(fields, ServerConfig.BORE_MAX_HARDNESS, 0),
            TagReads.booleanOr(fields, ServerConfig.REFUSE_BLOCKED_TRACK_ENDS, false),
            TagReads.booleanOr(fields, ServerConfig.PROTECT_TRACK_EQUIPMENT, false),
            TagReads.booleanOr(fields, ServerConfig.ROLLERS_SKIP_AIR_PAVING, false),
            TagReads.booleanOr(fields, ServerConfig.ROLLERS_CLEAR_POWDER_SNOW, false),
            TagReads.booleanOr(fields, ServerConfig.ROLLERS_IGNORE_FLUIDS, false),
            TagReads.booleanOr(fields, ServerConfig.CONTRAPTION_CONTROLS_SCHEDULE, false),
            TagReads.booleanOr(fields, ServerConfig.TRAIN_DRILLS_FULL_FACE, false),
            TagReads.booleanOr(fields, ServerConfig.ROLLERS_NEED_GROUND, false),
            TagReads.booleanOr(fields, ServerConfig.ROLLER_RESHAPE, false),
            TagReads.booleanOr(fields, ServerConfig.CONTRAPTION_CONTROLS_HOTKEYS, false),
            MarkerMode.byId(TagReads.stringOr(fields, ServerConfig.UNBREAKABLE_MARKERS, MarkerMode.OFF.id())),
            BoreMode.byId(TagReads.stringOr(fields, ServerConfig.CLEAR_TRACK_BED, BoreMode.OFF.id())),
            TagReads.booleanOr(fields, ServerConfig.BORE_SLOPE_CLEARANCE, false),
            TagReads.intOr(fields, ServerConfig.BORE_FALLING_COLUMN, 0),
            TagReads.booleanOr(fields, ServerConfig.BORE_WATER_CHECK, false),
            TagReads.doubleOr(fields, ServerConfig.MIN_TURN_RADIUS, TrackwrightSettings.CREATE_TURN_RADIUS),
            TagReads.intOr(fields, ServerConfig.MAX_TURN_ANGLE, TrackwrightSettings.CREATE_TURN_ANGLE),
            TagReads.intOr(fields, ServerConfig.STEEPEST_CLIMB, 0),
            TagReads.booleanOr(fields, ServerConfig.SLOPED_S_BENDS, false),
            TagReads.booleanOr(fields, ServerConfig.PICK_UP_CONNECTIONS, false)
        );
    }

    public boolean sameVersion() {
        return version == VERSION;
    }

    @Override
    public Type<SettingsPayload> type() {
        return TYPE;
    }
}
