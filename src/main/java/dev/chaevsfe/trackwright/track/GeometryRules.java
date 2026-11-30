package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackPlacement.PlacementInfo;
import dev.chaevsfe.trackwright.config.Sides;
import dev.chaevsfe.trackwright.config.TrackwrightSettings;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GeometryRules {
    public static final double OFF_RADIUS = TrackwrightSettings.CREATE_TURN_RADIUS;
    public static final double FLOOR_MARGIN = 0.1;
    public static final double TURN_CAP = 0.45;
    public static final double EPS_T = 1.0E-6;
    private static final float WIDE_LOW = 30.0f;
    private static final float WIDE_HIGH = 330.0f;
    private static final float CREATE_HIGH = 300.0f;
    private static final double NINETY_TURN = 7;
    private static final double OTHER_TURN = 3.25;
    private static final double FLAT = 1.0E-6;
    private static final double CAP_SLACK = 1.0E-9;
    private static final String TOO_SHARP = "too_sharp";
    private static final String TOO_STEEP = "too_steep";
    private static final String TURN_90 = "turn_90";
    private static final String ASCENDING_S_CURVE = "ascending_s_curve";
    private static volatile @Nullable Geometry last;

    private GeometryRules() {
    }

    public static @Nullable Geometry last() {
        Geometry current = last;
        return current == null ? null : current.copy();
    }

    public static void clearLast() {
        last = null;
    }

    public static boolean tightens(TrackwrightSettings settings) {
        return settings.minTurnRadius() < OFF_RADIUS;
    }

    public static boolean steepTurnsLoosen(TrackwrightSettings settings) {
        return settings.steepestClimb() > 0 || tightens(settings);
    }

    public static double turnCap(TrackwrightSettings settings) {
        return Math.max(TURN_CAP, settings.steepestClimb() / 100.0);
    }

    public static double slopedSCap(TrackwrightSettings settings, double rise) {
        return Math.max(PlanGeometry.createStraightSteepest((int) Math.round(rise)), settings.steepestClimb() / 100.0);
    }

    public static double climbCap(TrackwrightSettings settings) {
        return settings.steepestClimb() / 100.0;
    }

    public static @Nullable Geometry of(PlacementInfo info) {
        return ((PlacementInfoExtension) info).trackwright$geometry();
    }

    private static Geometry state(PlacementInfo info) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        Geometry geometry = extension.trackwright$geometry();
        if (geometry == null) {
            geometry = new Geometry();
            extension.trackwright$setGeometry(geometry);
        }
        return geometry;
    }

    private static Geometry loosen(PlacementInfo info, String key, boolean jumbly) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        Geometry geometry = state(info);
        geometry.refusal(key, jumbly, extension.trackwright$end1Extent(), extension.trackwright$end2Extent(), extension.trackwright$curve());
        return geometry;
    }

    public static void begin(Level level) {
        if (!level.isClientSide()) {
            last = null;
        }
    }

    public static boolean slopedSBend(boolean flat, Level level, PlacementInfo info, Vec3 normedAxis1, Vec3 normedAxis2, double t, double u,
                                      boolean slope) {
        if (flat) {
            return true;
        }
        TrackwrightSettings settings = Sides.forLevel(level);
        if (settings == null || !settings.slopedSBends() || slope || normedAxis1.y != 0 || normedAxis2.y != 0) {
            return false;
        }
        boolean shorter = t < targetT(u);
        if (shorter && !tightens(settings)) {
            return false;
        }
        Geometry geometry = loosen(info, ASCENDING_S_CURVE, false);
        geometry.flag(Geometry.SLOPED_S);
        if (shorter) {
            geometry.flag(Geometry.S_BEND);
        }
        return true;
    }

    public static double sBendLength(double targetT, Level level, PlacementInfo info, double t, boolean slope) {
        Geometry geometry = of(info);
        if (geometry != null && geometry.has(Geometry.SLOPED_S)) {
            return t;
        }
        if (t >= targetT || slope) {
            return targetT;
        }
        TrackwrightSettings settings = Sides.forLevel(level);
        if (settings == null || !tightens(settings)) {
            return targetT;
        }
        loosen(info, TOO_SHARP, false).flag(targetT - t < EPS_T ? Geometry.EPS_S : Geometry.S_BEND);
        return t;
    }

    public static double straightClimb(double minHDistance, Level level, PlacementInfo info, int hDistance, Vec3 axis1, Vec3 axis2) {
        if (hDistance >= minHDistance) {
            return minHDistance;
        }
        TrackwrightSettings settings = Sides.forLevel(level);
        if (settings == null || settings.steepestClimb() <= 0 || axis1.y != 0 || axis2.y != 0) {
            return minHDistance;
        }
        loosen(info, TOO_STEEP, false).flag(Geometry.CLIMB);
        return hDistance;
    }

    public static float wideTurnLow(float low, Level level, PlacementInfo info, float absAngle, Vec3 end1, Vec3 end2, Vec3 normedAxis1,
                                    Vec3 normedAxis2) {
        if (!(absAngle < low || absAngle > CREATE_HIGH)) {
            return low;
        }
        TrackwrightSettings settings = Sides.forLevel(level);
        if (settings == null || settings.maxTurnAngle() < TrackwrightSettings.WIDE_TURN_ANGLE) {
            return low;
        }
        double[] intersect = VecHelper.intersect(end1, end2, normedAxis1, normedAxis2, Direction.Axis.Y);
        if (intersect == null || intersect[0] < 0 || intersect[1] < 0) {
            return low;
        }
        loosen(info, TURN_90, true).wide(true);
        return WIDE_LOW;
    }

    public static float wideTurnHigh(float high, PlacementInfo info) {
        Geometry geometry = of(info);
        return geometry != null && geometry.wide() ? WIDE_HIGH : high;
    }

    public static double widestTurn(double fitAscend, Level level, PlacementInfo info, double turnSize, double minTurnSize, boolean ninety,
                                    MinTurn minTurn) {
        TrackwrightSettings settings = Sides.forLevel(level);
        if (settings == null) {
            return fitAscend;
        }
        Geometry existing = of(info);
        boolean wide = existing != null && existing.wide();
        boolean sharp = turnSize < minTurnSize;
        boolean steep = turnSize < fitAscend;
        if (!(wide || sharp && tightens(settings) || steep && !sharp && steepTurnsLoosen(settings))) {
            return fitAscend;
        }
        Geometry geometry = loosen(info, sharp ? TOO_SHARP : TOO_STEEP, false);
        geometry.flag(Geometry.TURN);
        geometry.turnGauge(minTurnSize / (ninety ? NINETY_TURN : OTHER_TURN));
        if (sharp) {
            minTurn.set(turnSize);
        }
        return turnSize;
    }

    @FunctionalInterface
    public interface MinTurn {
        void set(double value);
    }

    public static boolean refusedAgain(Level level, PlacementInfo info, Vec3 axis1, Vec3 axis2) {
        Geometry geometry = of(info);
        if (geometry == null || geometry.flags() == 0) {
            return false;
        }
        TrackwrightSettings settings = Sides.forLevel(level);
        BezierConnection curve = ((PlacementInfoExtension) info).trackwright$curve();
        if (settings == null || curve == null) {
            remember(level, geometry);
            return false;
        }
        boolean turn = geometry.has(Geometry.TURN);
        double gauge = turn && Double.isFinite(geometry.turnGauge()) ? geometry.turnGauge() : Gauge.factor(info.trackMaterial);
        double tightest = PlanGeometry.tightestRadius(curve);
        PlanGeometry.Climb climb = PlanGeometry.climb(curve, 0, 0, 0);
        int failed = 0;
        double floor = Double.NaN;
        double shownFloor = Double.NaN;
        if (turn || geometry.has(Geometry.S_BEND)) {
            floor = (settings.minTurnRadius() - FLOOR_MARGIN) * gauge;
            shownFloor = settings.minTurnRadius() * gauge;
            if (tightest < floor) {
                failed |= Geometry.FAILED_R;
            }
        }
        double cap = Double.NaN;
        if (Math.abs(climb.rise()) > FLAT) {
            cap = turn ? turnCap(settings)
                : geometry.has(Geometry.SLOPED_S) ? slopedSCap(settings, climb.rise())
                : geometry.has(Geometry.CLIMB) ? climbCap(settings)
                : 0;
            if (climb.steepest() > cap + CAP_SLACK) {
                failed |= Geometry.FAILED_C;
            }
        }
        if (!Joins.passable(level, curve, axis1, axis2, info.trackMaterial)) {
            failed |= Geometry.FAILED_J;
        }
        geometry.measured(failed, tightest, climb.steepest(), climb.rise(), floor, shownFloor, cap, gauge);
        remember(level, geometry);
        return failed != 0;
    }

    public static PlacementInfo restore(PlacementInfo info) {
        PlacementInfoExtension extension = (PlacementInfoExtension) info;
        Geometry geometry = of(info);
        extension.trackwright$setValid(false);
        if (geometry == null || geometry.createKey() == null) {
            return info;
        }
        extension.trackwright$setEnd1Extent(geometry.createEnd1Extent());
        extension.trackwright$setEnd2Extent(geometry.createEnd2Extent());
        extension.trackwright$setCurve(geometry.createCurve());
        info.withMessage(geometry.createKey());
        return geometry.createJumbly() ? info.tooJumbly() : info;
    }

    private static void remember(Level level, Geometry geometry) {
        if (!level.isClientSide()) {
            last = geometry.copy();
        }
    }

    private static double targetT(double u) {
        return u <= 1 ? 3 : u * 2;
    }
}
