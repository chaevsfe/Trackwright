package dev.chaevsfe.trackwright.config;

import com.google.gson.JsonObject;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import com.zurrtum.create.infrastructure.config.CServer;
import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.track.GeometryRules;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class ServerConfig {
    public static final String FILE_NAME = "trackwright-server.json";
    public static final String STRAIGHT_THROUGH_BLOCKS = "straightThroughBlocks";
    public static final String EXTEND_CONNECTION_LENGTH = "extendConnectionLength";
    public static final String MAX_CONNECTION_LENGTH = "maxConnectionLength";
    public static final String PROTECT_TRAIN_PASSENGERS = "protectTrainPassengers";
    public static final String BORE_THROUGH_BLOCKS = "boreThroughBlocks";
    public static final String BORE_HEADROOM = "boreHeadroom";
    public static final String BORE_WIDTH_MAX = "boreWidthMax";
    public static final String BORE_HEADROOM_MAX = "boreHeadroomMax";
    public static final String BORE_PROFILE_DEFAULT = "boreProfileDefault";
    public static final String LEFT = "left";
    public static final String RIGHT = "right";
    public static final String UP = "up";
    public static final String BORE_LAVA_CHECK = "boreLavaCheck";
    public static final String BORE_MAX_HARDNESS = "boreMaxHardness";
    public static final String REFUSE_BLOCKED_TRACK_ENDS = "refuseBlockedTrackEnds";
    public static final String PROTECT_TRACK_EQUIPMENT = "protectTrackEquipment";
    public static final String ROLLERS_SKIP_AIR_PAVING = "rollersSkipAirPaving";
    public static final String ROLLERS_CLEAR_POWDER_SNOW = "rollersClearPowderSnow";
    public static final String ROLLERS_IGNORE_FLUIDS = "rollersIgnoreFluids";
    public static final String CONTRAPTION_CONTROLS_SCHEDULE = "contraptionControlsSchedule";
    public static final String TRAIN_DRILLS_FULL_FACE = "trainDrillsFullFace";
    public static final String ROLLERS_NEED_GROUND = "rollersNeedGround";
    public static final String ROLLER_RESHAPE = "rollerReshape";
    public static final String CONTRAPTION_CONTROLS_HOTKEYS = "contraptionControlsHotkeys";
    public static final String UNBREAKABLE_MARKERS = "unbreakableMarkers";
    public static final String CLEAR_TRACK_BED = "clearTrackBed";
    public static final String BORE_SLOPE_CLEARANCE = "boreSlopeClearance";
    public static final String BORE_FALLING_COLUMN = "boreFallingColumn";
    public static final String BORE_WATER_CHECK = "boreWaterCheck";
    public static final String MIN_TURN_RADIUS = "minTurnRadius";
    public static final String MAX_TURN_ANGLE = "maxTurnAngle";
    public static final String STEEPEST_CLIMB = "steepestClimb";
    public static final String SLOPED_S_BENDS = "slopedSBends";
    public static final String PICK_UP_CONNECTIONS = "pickUpConnections";
    private static final int CREATE_DEFAULT_LENGTH = 32;
    private static final String TRUE_OR_FALSE = "true or false";
    private static final String WHOLE_NUMBER = "a whole number";
    private static final String NUMBER = "a number";
    private static final String BORE_MODES = "one of off, survival, creative-only";

    private static volatile TrackwrightSettings current;

    private ServerConfig() {
    }

    public static TrackwrightSettings get() {
        TrackwrightSettings settings = current;
        if (settings == null) {
            synchronized (ServerConfig.class) {
                settings = current;
                if (settings == null) {
                    settings = load(path());
                    current = settings;
                }
            }
        }
        return settings;
    }

    public static TrackwrightSettings reload() {
        TrackwrightSettings settings = load(path());
        synchronized (ServerConfig.class) {
            current = settings;
        }
        Trackwright.LOGGER.info("Trackwright server settings: straightThroughBlocks={}, extendConnectionLength={}, protectTrainPassengers={}, boreThroughBlocks={}, boreWidthMax={}, boreHeadroomMax={}, boreProfileDefault={}, boreLavaCheck={}, boreMaxHardness={}, refuseBlockedTrackEnds={}, protectTrackEquipment={}, rollersSkipAirPaving={}, rollersClearPowderSnow={}, rollersIgnoreFluids={}, contraptionControlsSchedule={}, trainDrillsFullFace={}, rollersNeedGround={}, rollerReshape={}, contraptionControlsHotkeys={}, unbreakableMarkers={}, clearTrackBed={}, boreSlopeClearance={}, boreFallingColumn={}, boreWaterCheck={}, minTurnRadius={}, maxTurnAngle={}, steepestClimb={}, slopedSBends={}, pickUpConnections={}",
            settings.straightThroughBlocks(), settings.extendConnectionLength(), settings.protectTrainPassengers(), settings.boreThroughBlocks(),
            settings.boreWidthMax(), settings.boreHeadroomMax(), settings.boreProfileDefault(), settings.boreLavaCheck(), settings.boreMaxHardness(), settings.refuseBlockedTrackEnds(), settings.protectTrackEquipment(),
            settings.rollersSkipAirPaving(), settings.rollersClearPowderSnow(), settings.rollersIgnoreFluids(), settings.contraptionControlsSchedule(),
            settings.trainDrillsFullFace(), settings.rollersNeedGround(), settings.rollerReshape(), settings.contraptionControlsHotkeys(),
            settings.unbreakableMarkers(), settings.clearTrackBed(), settings.boreSlopeClearance(), settings.boreFallingColumn(), settings.boreWaterCheck(),
            settings.minTurnRadius(), settings.maxTurnAngle(), settings.steepestClimb(), settings.slopedSBends(), settings.pickUpConnections());
        Trackwright.LOGGER.info("Trackwright geometry: turns down to radius {} (times the gauge), up to {} degrees; the steepest a click Create refuses may be {}; sloped S-bends {}",
            settings.minTurnRadius(), settings.maxTurnAngle(),
            settings.steepestClimb() > 0 ? settings.steepestClimb() + "% (or Create's own per family where that is steeper)"
                : GeometryRules.steepTurnsLoosen(settings) ? "Create's own per family (45% for turns)"
                : "Create's own per family (45% for turns; turns Create calls only too steep stay refused)",
            settings.slopedSBends() ? "on" : "off");
        int createLength = createLength();
        if (settings.extendConnectionLength()) {
            Trackwright.LOGGER.info("Trackwright {}=true: track connections reach {} blocks; Create's maxTrackPlacementLength ({}) applies only with {} false in config/{}",
                EXTEND_CONNECTION_LENGTH, TrackwrightSettings.MAX_CONNECTION_LENGTH, createLength, EXTEND_CONNECTION_LENGTH, FILE_NAME);
        } else {
            Trackwright.LOGGER.info("Trackwright {}=false: Create's maxTrackPlacementLength ({}) limits track connections", EXTEND_CONNECTION_LENGTH, createLength);
        }
        return settings;
    }

    private static int createLength() {
        try {
            CServer server = AllConfigs.server();
            if (server != null) {
                return server.trains.maxTrackPlacementLength.get();
            }
            Trackwright.LOGGER.warn("Create's server config is not loaded yet, using its default maxTrackPlacementLength {}", CREATE_DEFAULT_LENGTH);
        } catch (RuntimeException e) {
            Trackwright.LOGGER.warn("Could not read Create's maxTrackPlacementLength, using its default {}: {}", CREATE_DEFAULT_LENGTH, e.toString());
        }
        return CREATE_DEFAULT_LENGTH;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static TrackwrightSettings load(Path path) {
        JsonConfigFile.Contents contents = JsonConfigFile.read(path);
        JsonObject json = contents.json();
        TrackwrightSettings defaults = TrackwrightSettings.DEFAULTS;
        boolean complete = true;
        Boolean straight = JsonConfigFile.readBoolean(json, STRAIGHT_THROUGH_BLOCKS);
        Boolean extend = JsonConfigFile.readBoolean(json, EXTEND_CONNECTION_LENGTH);
        Integer legacyLength = JsonConfigFile.readInt(json, MAX_CONNECTION_LENGTH);
        boolean legacyKey = json.has(MAX_CONNECTION_LENGTH);
        Boolean protect = JsonConfigFile.readBoolean(json, PROTECT_TRAIN_PASSENGERS);
        String boreText = JsonConfigFile.readString(json, BORE_THROUGH_BLOCKS);
        Integer headroom = JsonConfigFile.readInt(json, BORE_HEADROOM);
        Integer widthMax = JsonConfigFile.readInt(json, BORE_WIDTH_MAX);
        Integer headroomMax = JsonConfigFile.readInt(json, BORE_HEADROOM_MAX);
        JsonObject profileJson = json.get(BORE_PROFILE_DEFAULT) instanceof JsonObject object ? object : null;
        Boolean lava = JsonConfigFile.readBoolean(json, BORE_LAVA_CHECK);
        Double hardness = JsonConfigFile.readDouble(json, BORE_MAX_HARDNESS);
        Boolean refuseEnds = JsonConfigFile.readBoolean(json, REFUSE_BLOCKED_TRACK_ENDS);
        Boolean equipment = JsonConfigFile.readBoolean(json, PROTECT_TRACK_EQUIPMENT);
        Boolean airPaving = JsonConfigFile.readBoolean(json, ROLLERS_SKIP_AIR_PAVING);
        Boolean powderSnow = JsonConfigFile.readBoolean(json, ROLLERS_CLEAR_POWDER_SNOW);
        Boolean fluids = JsonConfigFile.readBoolean(json, ROLLERS_IGNORE_FLUIDS);
        Boolean controls = JsonConfigFile.readBoolean(json, CONTRAPTION_CONTROLS_SCHEDULE);
        Boolean drillFace = JsonConfigFile.readBoolean(json, TRAIN_DRILLS_FULL_FACE);
        Boolean needGround = JsonConfigFile.readBoolean(json, ROLLERS_NEED_GROUND);
        Boolean reshape = JsonConfigFile.readBoolean(json, ROLLER_RESHAPE);
        Boolean hotkeys = JsonConfigFile.readBoolean(json, CONTRAPTION_CONTROLS_HOTKEYS);
        String markersText = JsonConfigFile.readString(json, UNBREAKABLE_MARKERS);
        String clearText = JsonConfigFile.readString(json, CLEAR_TRACK_BED);
        Boolean slopeClearance = JsonConfigFile.readBoolean(json, BORE_SLOPE_CLEARANCE);
        Integer fallingColumn = JsonConfigFile.readInt(json, BORE_FALLING_COLUMN);
        Boolean waterCheck = JsonConfigFile.readBoolean(json, BORE_WATER_CHECK);
        Double turnRadius = JsonConfigFile.readDouble(json, MIN_TURN_RADIUS);
        Integer turnAngle = JsonConfigFile.readInt(json, MAX_TURN_ANGLE);
        Integer steepest = JsonConfigFile.readInt(json, STEEPEST_CLIMB);
        Boolean slopedS = JsonConfigFile.readBoolean(json, SLOPED_S_BENDS);
        Boolean pickUp = JsonConfigFile.readBoolean(json, PICK_UP_CONNECTIONS);
        unreadable(json, "", STRAIGHT_THROUGH_BLOCKS, straight, TRUE_OR_FALSE);
        unreadable(json, "", EXTEND_CONNECTION_LENGTH, extend, TRUE_OR_FALSE);
        unreadable(json, "", MAX_CONNECTION_LENGTH, legacyLength, WHOLE_NUMBER);
        unreadable(json, "", PROTECT_TRAIN_PASSENGERS, protect, TRUE_OR_FALSE);
        unreadable(json, "", BORE_THROUGH_BLOCKS, boreText, BORE_MODES);
        unreadable(json, "", BORE_HEADROOM, headroom, WHOLE_NUMBER);
        unreadable(json, "", BORE_WIDTH_MAX, widthMax, WHOLE_NUMBER);
        unreadable(json, "", BORE_HEADROOM_MAX, headroomMax, WHOLE_NUMBER);
        unreadable(json, "", BORE_PROFILE_DEFAULT, profileJson, "an object with left, right and up");
        if (profileJson != null) {
            unreadable(profileJson, BORE_PROFILE_DEFAULT + ".", LEFT, JsonConfigFile.readInt(profileJson, LEFT), WHOLE_NUMBER);
            unreadable(profileJson, BORE_PROFILE_DEFAULT + ".", RIGHT, JsonConfigFile.readInt(profileJson, RIGHT), WHOLE_NUMBER);
            unreadable(profileJson, BORE_PROFILE_DEFAULT + ".", UP, JsonConfigFile.readInt(profileJson, UP), WHOLE_NUMBER);
        }
        unreadable(json, "", BORE_LAVA_CHECK, lava, TRUE_OR_FALSE);
        unreadable(json, "", BORE_MAX_HARDNESS, hardness, NUMBER);
        unreadable(json, "", REFUSE_BLOCKED_TRACK_ENDS, refuseEnds, TRUE_OR_FALSE);
        unreadable(json, "", PROTECT_TRACK_EQUIPMENT, equipment, TRUE_OR_FALSE);
        unreadable(json, "", ROLLERS_SKIP_AIR_PAVING, airPaving, TRUE_OR_FALSE);
        unreadable(json, "", ROLLERS_CLEAR_POWDER_SNOW, powderSnow, TRUE_OR_FALSE);
        unreadable(json, "", ROLLERS_IGNORE_FLUIDS, fluids, TRUE_OR_FALSE);
        unreadable(json, "", CONTRAPTION_CONTROLS_SCHEDULE, controls, TRUE_OR_FALSE);
        unreadable(json, "", TRAIN_DRILLS_FULL_FACE, drillFace, TRUE_OR_FALSE);
        unreadable(json, "", ROLLERS_NEED_GROUND, needGround, TRUE_OR_FALSE);
        unreadable(json, "", ROLLER_RESHAPE, reshape, TRUE_OR_FALSE);
        unreadable(json, "", CONTRAPTION_CONTROLS_HOTKEYS, hotkeys, TRUE_OR_FALSE);
        unreadable(json, "", UNBREAKABLE_MARKERS, markersText, "one of off, operators, everyone");
        unreadable(json, "", CLEAR_TRACK_BED, clearText, BORE_MODES);
        unreadable(json, "", BORE_SLOPE_CLEARANCE, slopeClearance, TRUE_OR_FALSE);
        unreadable(json, "", BORE_FALLING_COLUMN, fallingColumn, WHOLE_NUMBER);
        unreadable(json, "", BORE_WATER_CHECK, waterCheck, TRUE_OR_FALSE);
        unreadable(json, "", MIN_TURN_RADIUS, turnRadius, NUMBER);
        unreadable(json, "", MAX_TURN_ANGLE, turnAngle, WHOLE_NUMBER);
        unreadable(json, "", STEEPEST_CLIMB, steepest, WHOLE_NUMBER);
        unreadable(json, "", SLOPED_S_BENDS, slopedS, TRUE_OR_FALSE);
        unreadable(json, "", PICK_UP_CONNECTIONS, pickUp, TRUE_OR_FALSE);
        if (straight == null) {
            straight = defaults.straightThroughBlocks();
            complete = false;
        }
        if (legacyKey) {
            complete = false;
        }
        if (extend == null) {
            complete = false;
            if (legacyLength != null) {
                int legacy = TrackwrightSettings.clampLength(legacyLength);
                int createLength = createLength();
                extend = legacy > createLength;
                Trackwright.LOGGER.info("{} {} from an older config becomes {} {} (Create's maxTrackPlacementLength is {})", MAX_CONNECTION_LENGTH, legacyLength,
                    EXTEND_CONNECTION_LENGTH, extend, createLength);
                if (createLength < legacy && legacy < TrackwrightSettings.MAX_CONNECTION_LENGTH) {
                    Trackwright.LOGGER.warn("Track connections now reach {} instead of {}; to keep {}, set Create's maxTrackPlacementLength to {} and {} to false",
                        TrackwrightSettings.MAX_CONNECTION_LENGTH, legacy, legacy, legacy, EXTEND_CONNECTION_LENGTH);
                }
            } else {
                extend = defaults.extendConnectionLength();
            }
        } else if (legacyKey) {
            Trackwright.LOGGER.info("{} is replaced by {} ({}), so it is removed", MAX_CONNECTION_LENGTH, EXTEND_CONNECTION_LENGTH, extend);
        }
        if (protect == null) {
            protect = defaults.protectTrainPassengers();
            complete = false;
        }
        BoreMode bore;
        if (boreText == null) {
            bore = defaults.boreThroughBlocks();
            complete = false;
        } else {
            bore = BoreMode.byId(boreText);
            if (bore == null) {
                Trackwright.LOGGER.warn("{} \"{}\" is not one of off, survival, creative-only, using off", BORE_THROUGH_BLOCKS, boreText);
                bore = BoreMode.OFF;
            }
        }
        if (widthMax == null) {
            widthMax = defaults.boreWidthMax();
            complete = false;
        } else if (widthMax != TrackwrightSettings.clampWidthMax(widthMax)) {
            Trackwright.LOGGER.warn("{} {} is outside 1..{}, using {}", BORE_WIDTH_MAX, widthMax, TrackwrightSettings.MAX_BORE_WIDTH,
                TrackwrightSettings.clampWidthMax(widthMax));
        }
        if (headroomMax == null) {
            headroomMax = defaults.boreHeadroomMax();
            complete = false;
        } else if (headroomMax != TrackwrightSettings.clampHeadroom(headroomMax)) {
            Trackwright.LOGGER.warn("{} {} is outside 0..{}, using {}", BORE_HEADROOM_MAX, headroomMax, TrackwrightSettings.MAX_BORE_HEADROOM,
                TrackwrightSettings.clampHeadroom(headroomMax));
        }
        BoreProfile profile = profileJson == null ? null : readProfile(profileJson, defaults.boreProfileDefault());
        boolean migrated = false;
        if (profile == null || !complete(profileJson)) {
            complete = false;
        }
        if (profile == null) {
            BoreProfile base = defaults.boreProfileDefault();
            if (headroom != null && headroom != TrackwrightSettings.LEGACY_HEADROOM_DEFAULT) {
                profile = base.withUp(headroom);
                migrated = true;
                Trackwright.LOGGER.info("{} {} from an older config becomes the default up extent of {}", BORE_HEADROOM, headroom, BORE_PROFILE_DEFAULT);
            } else {
                profile = base;
                migrated = headroom != null;
            }
        }
        BoreProfile clamped = profile.clamp(TrackwrightSettings.clampWidthMax(widthMax), TrackwrightSettings.clampHeadroom(headroomMax));
        if (!clamped.equals(profile)) {
            Trackwright.LOGGER.warn("{} {} does not fit {} {} and {} {}, using {}", BORE_PROFILE_DEFAULT, profile, BORE_WIDTH_MAX, widthMax,
                BORE_HEADROOM_MAX, headroomMax, clamped);
        }
        if (lava == null) {
            lava = defaults.boreLavaCheck();
            complete = false;
        }
        if (hardness == null) {
            hardness = defaults.boreMaxHardness();
            complete = false;
        } else if (hardness < 0) {
            Trackwright.LOGGER.warn("{} {} is below 0, using 0 (no limit)", BORE_MAX_HARDNESS, hardness);
        }
        if (refuseEnds == null) {
            refuseEnds = defaults.refuseBlockedTrackEnds();
            complete = false;
        }
        if (equipment == null) {
            equipment = defaults.protectTrackEquipment();
            complete = false;
        }
        if (airPaving == null) {
            airPaving = defaults.rollersSkipAirPaving();
            complete = false;
        }
        if (powderSnow == null) {
            powderSnow = defaults.rollersClearPowderSnow();
            complete = false;
        }
        if (fluids == null) {
            fluids = defaults.rollersIgnoreFluids();
            complete = false;
        }
        if (controls == null) {
            controls = defaults.contraptionControlsSchedule();
            complete = false;
        }
        if (drillFace == null) {
            drillFace = defaults.trainDrillsFullFace();
            complete = false;
        }
        if (needGround == null) {
            needGround = defaults.rollersNeedGround();
            complete = false;
        }
        if (reshape == null) {
            reshape = defaults.rollerReshape();
            complete = false;
        }
        if (hotkeys == null) {
            hotkeys = defaults.contraptionControlsHotkeys();
            complete = false;
        }
        MarkerMode markers;
        if (markersText == null) {
            markers = defaults.unbreakableMarkers();
            complete = false;
        } else {
            markers = MarkerMode.byId(markersText);
            if (markers == null) {
                Trackwright.LOGGER.warn("{} \"{}\" is not one of off, operators, everyone, using off", UNBREAKABLE_MARKERS, markersText);
                markers = MarkerMode.OFF;
            }
        }
        BoreMode clear;
        if (clearText == null) {
            clear = defaults.clearTrackBed();
            complete = false;
        } else {
            clear = BoreMode.byId(clearText);
            if (clear == null) {
                Trackwright.LOGGER.warn("{} \"{}\" is not one of off, survival, creative-only, using off", CLEAR_TRACK_BED, clearText);
                clear = BoreMode.OFF;
            }
        }
        if (slopeClearance == null) {
            slopeClearance = defaults.boreSlopeClearance();
            complete = false;
        }
        if (fallingColumn == null) {
            fallingColumn = defaults.boreFallingColumn();
            complete = false;
        } else if (fallingColumn != TrackwrightSettings.clampFallingColumn(fallingColumn)) {
            Trackwright.LOGGER.warn("{} {} is outside 0..{}, using {}", BORE_FALLING_COLUMN, fallingColumn, TrackwrightSettings.MAX_FALLING_COLUMN,
                TrackwrightSettings.clampFallingColumn(fallingColumn));
        }
        if (waterCheck == null) {
            waterCheck = defaults.boreWaterCheck();
            complete = false;
        }
        if (turnRadius == null) {
            turnRadius = defaults.minTurnRadius();
            complete = false;
        } else if (turnRadius != TrackwrightSettings.clampTurnRadius(turnRadius)) {
            Trackwright.LOGGER.warn("{} {} is outside {}..{}, using {}", MIN_TURN_RADIUS, turnRadius, TrackwrightSettings.MIN_TURN_RADIUS_FLOOR,
                TrackwrightSettings.CREATE_TURN_RADIUS, TrackwrightSettings.clampTurnRadius(turnRadius));
        }
        if (turnAngle == null) {
            turnAngle = defaults.maxTurnAngle();
            complete = false;
        } else if (turnAngle != TrackwrightSettings.clampTurnAngle(turnAngle)) {
            Trackwright.LOGGER.warn("{} {} is not {} or {}, using {}", MAX_TURN_ANGLE, turnAngle, TrackwrightSettings.CREATE_TURN_ANGLE,
                TrackwrightSettings.WIDE_TURN_ANGLE, TrackwrightSettings.clampTurnAngle(turnAngle));
        }
        if (steepest == null) {
            steepest = defaults.steepestClimb();
            complete = false;
        } else if (steepest != TrackwrightSettings.clampSteepestClimb(steepest)) {
            Trackwright.LOGGER.warn("{} {} is outside 0..{}, using {}", STEEPEST_CLIMB, steepest, TrackwrightSettings.MAX_STEEPEST_CLIMB,
                TrackwrightSettings.clampSteepestClimb(steepest));
        }
        if (slopedS == null) {
            slopedS = defaults.slopedSBends();
            complete = false;
        }
        if (pickUp == null) {
            pickUp = defaults.pickUpConnections();
            complete = false;
        }
        TrackwrightSettings settings = new TrackwrightSettings(straight, extend, TrackwrightSettings.reachFloor(extend), protect, bore, widthMax, headroomMax, profile, lava, hardness, refuseEnds,
            equipment, airPaving, powderSnow, fluids, controls, drillFace, needGround, reshape, hotkeys, markers, clear, slopeClearance, fallingColumn, waterCheck,
            turnRadius, turnAngle, steepest, slopedS, pickUp);
        if (contents.writable() && !complete) {
            JsonObject known = new JsonObject();
            known.addProperty(STRAIGHT_THROUGH_BLOCKS, settings.straightThroughBlocks());
            known.addProperty(EXTEND_CONNECTION_LENGTH, settings.extendConnectionLength());
            known.addProperty(PROTECT_TRAIN_PASSENGERS, settings.protectTrainPassengers());
            known.addProperty(BORE_THROUGH_BLOCKS, boreText != null ? boreText : settings.boreThroughBlocks().id());
            known.addProperty(BORE_WIDTH_MAX, widthMax);
            known.addProperty(BORE_HEADROOM_MAX, headroomMax);
            JsonObject profileOut = new JsonObject();
            profileOut.addProperty(LEFT, profile.left());
            profileOut.addProperty(RIGHT, profile.right());
            profileOut.addProperty(UP, profile.up());
            known.add(BORE_PROFILE_DEFAULT, profileOut);
            known.addProperty(BORE_LAVA_CHECK, settings.boreLavaCheck());
            known.addProperty(BORE_MAX_HARDNESS, hardness);
            known.addProperty(REFUSE_BLOCKED_TRACK_ENDS, settings.refuseBlockedTrackEnds());
            known.addProperty(PROTECT_TRACK_EQUIPMENT, settings.protectTrackEquipment());
            known.addProperty(ROLLERS_SKIP_AIR_PAVING, settings.rollersSkipAirPaving());
            known.addProperty(ROLLERS_CLEAR_POWDER_SNOW, settings.rollersClearPowderSnow());
            known.addProperty(ROLLERS_IGNORE_FLUIDS, settings.rollersIgnoreFluids());
            known.addProperty(CONTRAPTION_CONTROLS_SCHEDULE, settings.contraptionControlsSchedule());
            known.addProperty(TRAIN_DRILLS_FULL_FACE, settings.trainDrillsFullFace());
            known.addProperty(ROLLERS_NEED_GROUND, settings.rollersNeedGround());
            known.addProperty(ROLLER_RESHAPE, settings.rollerReshape());
            known.addProperty(CONTRAPTION_CONTROLS_HOTKEYS, settings.contraptionControlsHotkeys());
            known.addProperty(UNBREAKABLE_MARKERS, markersText != null ? markersText : settings.unbreakableMarkers().id());
            known.addProperty(CLEAR_TRACK_BED, clearText != null ? clearText : settings.clearTrackBed().id());
            known.addProperty(BORE_SLOPE_CLEARANCE, settings.boreSlopeClearance());
            known.addProperty(BORE_FALLING_COLUMN, fallingColumn);
            known.addProperty(BORE_WATER_CHECK, settings.boreWaterCheck());
            known.addProperty(MIN_TURN_RADIUS, turnRadius);
            known.addProperty(MAX_TURN_ANGLE, turnAngle);
            known.addProperty(STEEPEST_CLIMB, steepest);
            known.addProperty(SLOPED_S_BENDS, settings.slopedSBends());
            known.addProperty(PICK_UP_CONNECTIONS, settings.pickUpConnections());
            JsonObject existing = json;
            if (migrated || legacyKey) {
                existing = json.deepCopy();
                if (migrated) {
                    existing.remove(BORE_HEADROOM);
                }
                existing.remove(MAX_CONNECTION_LENGTH);
            }
            JsonConfigFile.write(path, known, existing);
        }
        return settings;
    }

    private static void unreadable(JsonObject json, String prefix, String key, Object value, String kind) {
        if (value == null && json.has(key)) {
            Trackwright.LOGGER.warn("{}{} {} is not {}, using the default", prefix, key, json.get(key), kind);
        }
    }

    private static boolean complete(JsonObject profile) {
        return JsonConfigFile.readInt(profile, LEFT) != null && JsonConfigFile.readInt(profile, RIGHT) != null && JsonConfigFile.readInt(profile, UP) != null;
    }

    private static BoreProfile readProfile(JsonObject profile, BoreProfile defaults) {
        Integer left = JsonConfigFile.readInt(profile, LEFT);
        Integer right = JsonConfigFile.readInt(profile, RIGHT);
        Integer up = JsonConfigFile.readInt(profile, UP);
        return new BoreProfile(left != null ? left : defaults.left(), right != null ? right : defaults.right(), up != null ? up : defaults.up());
    }
}
