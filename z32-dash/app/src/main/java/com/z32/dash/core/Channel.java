package com.z32.dash.core;

/**
 * Every value the dash can show. min/max set the bar range on a tile;
 * warnLow/warnHigh (NaN = none) turn the tile red.
 */
public enum Channel {
    RPM("RPM", "", 0, 8000, 0, Double.NaN, 7000),
    MAP_KPA("MAP", "KPA", 0, 250, 0, Double.NaN, Tune.OVERBOOST_KPA),
    BOOST_PSI("BOOST", "PSI", -15, 30, 1, Double.NaN, Tune.OVERBOOST_PSI),
    TPS("THROTTLE", "%", 0, 100, 0, Double.NaN, Double.NaN),
    FUEL_PSI("FUEL PRESS", "PSI", 0, 80, 0, Double.NaN, Double.NaN),
    FUEL_DIFF_PSI("FUEL DIFF", "PSI", 0, 60, 0, Tune.FUEL_DIFF_WARN_PSI, Double.NaN),
    OIL_PSI("OIL PRESS", "PSI", 0, 100, 0, 10, Double.NaN),
    INJ_DUTY("INJ DUTY", "%", 0, 100, 0, Double.NaN, 85),
    TIMING("TIMING", "DEG", -10, 50, 1, Double.NaN, Double.NaN),
    AFR1("AFR 1", "", 9, 20, 1, Double.NaN, Double.NaN),
    AFR2("AFR 2", "", 9, 20, 1, Double.NaN, Double.NaN),
    AFR_TARGET("TARGET AFR", "", 9, 20, 1, Double.NaN, Double.NaN),
    KNOCK("KNOCK", "DB", 0, 50, 1, Double.NaN, Double.NaN),
    SPEED_MPH("SPEED", "MPH", 0, 180, 0, Double.NaN, Double.NaN),
    BATTERY("BATTERY", "V", 10, 16, 1, 12.0, 15.2),
    COOLANT_F("COOLANT", "F", 60, 260, 0, Double.NaN, 220),
    IAT_F("INTAKE AIR", "F", 0, 200, 0, Double.NaN, 150),
    ETHANOL("ETHANOL", "%", 0, 100, 0, Double.NaN, Double.NaN),
    GEAR("GEAR", "", 0, 6, 0, Double.NaN, Double.NaN);

    public final String label;
    public final String unit;
    public final double min;
    public final double max;
    public final int decimals;
    public final double warnLow;
    public final double warnHigh;

    Channel(String label, String unit, double min, double max, int decimals,
            double warnLow, double warnHigh) {
        this.label = label;
        this.unit = unit;
        this.min = min;
        this.max = max;
        this.decimals = decimals;
        this.warnLow = warnLow;
        this.warnHigh = warnHigh;
    }

    public boolean isWarn(double v) {
        return (!Double.isNaN(warnLow) && v < warnLow) || (!Double.isNaN(warnHigh) && v > warnHigh);
    }

    public static final int COUNT = values().length;
}
