package dev.chaevsfe.trackwright.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import org.jspecify.annotations.Nullable;

public final class Geometry {
    public static final int TURN = 1;
    public static final int S_BEND = 2;
    public static final int SLOPED_S = 4;
    public static final int CLIMB = 8;
    public static final int EPS_S = 16;
    public static final int FAILED_R = 1;
    public static final int FAILED_C = 2;
    public static final int FAILED_J = 4;
    private static final String[] FLAG_NAMES = {"TURN", "S_BEND", "SLOPED_S", "CLIMB", "EPS_S"};
    private static final String[] CHECK_NAMES = {"R", "C", "J"};

    private int flags;
    private @Nullable String createKey;
    private boolean createJumbly;
    private int createEnd1Extent;
    private int createEnd2Extent;
    private @Nullable BezierConnection createCurve;
    private boolean wide;
    private double turnGauge = Double.NaN;
    private boolean checked;
    private int failed;
    private double tightest = Double.NaN;
    private double steepest = Double.NaN;
    private double rise = Double.NaN;
    private double floor = Double.NaN;
    private double shownFloor = Double.NaN;
    private double cap = Double.NaN;
    private double gauge = Double.NaN;

    Geometry() {
    }

    Geometry copy() {
        Geometry copy = new Geometry();
        copy.flags = flags;
        copy.createKey = createKey;
        copy.createJumbly = createJumbly;
        copy.createEnd1Extent = createEnd1Extent;
        copy.createEnd2Extent = createEnd2Extent;
        copy.createCurve = createCurve;
        copy.wide = wide;
        copy.turnGauge = turnGauge;
        copy.checked = checked;
        copy.failed = failed;
        copy.tightest = tightest;
        copy.steepest = steepest;
        copy.rise = rise;
        copy.floor = floor;
        copy.shownFloor = shownFloor;
        copy.cap = cap;
        copy.gauge = gauge;
        return copy;
    }

    void flag(int flag) {
        flags |= flag;
    }

    void refusal(String key, boolean jumbly, int end1Extent, int end2Extent, @Nullable BezierConnection curve) {
        if (createKey != null) {
            return;
        }
        createKey = key;
        createJumbly = jumbly;
        createEnd1Extent = end1Extent;
        createEnd2Extent = end2Extent;
        createCurve = curve;
    }

    void wide(boolean wide) {
        this.wide = wide;
    }

    boolean wide() {
        return wide;
    }

    void turnGauge(double gauge) {
        turnGauge = gauge;
    }

    double turnGauge() {
        return turnGauge;
    }

    @Nullable BezierConnection createCurve() {
        return createCurve;
    }

    void measured(int failed, double tightest, double steepest, double rise, double floor, double shownFloor, double cap, double gauge) {
        this.checked = true;
        this.failed = failed;
        this.tightest = tightest;
        this.steepest = steepest;
        this.rise = rise;
        this.floor = floor;
        this.shownFloor = shownFloor;
        this.cap = cap;
        this.gauge = gauge;
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    public int flags() {
        return flags;
    }

    public String flagNames() {
        return names(flags, FLAG_NAMES);
    }

    public boolean loosened() {
        return (flags & ~EPS_S) != 0;
    }

    public boolean checked() {
        return checked;
    }

    public int failed() {
        return failed;
    }

    public String failedNames() {
        return names(failed, CHECK_NAMES);
    }

    public boolean refused() {
        return failed != 0;
    }

    public double tightest() {
        return tightest;
    }

    public double steepest() {
        return steepest;
    }

    public double rise() {
        return rise;
    }

    public double floor() {
        return floor;
    }

    public double shownFloor() {
        return shownFloor;
    }

    public double cap() {
        return cap;
    }

    public double gauge() {
        return gauge;
    }

    public @Nullable String createKey() {
        return createKey;
    }

    public boolean createJumbly() {
        return createJumbly;
    }

    public int createEnd1Extent() {
        return createEnd1Extent;
    }

    public int createEnd2Extent() {
        return createEnd2Extent;
    }

    private static String names(int bits, String[] names) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if ((bits & (1 << i)) != 0) {
                if (!out.isEmpty()) {
                    out.append(',');
                }
                out.append(names[i]);
            }
        }
        return out.toString();
    }
}
