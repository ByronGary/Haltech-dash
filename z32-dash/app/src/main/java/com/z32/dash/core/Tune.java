package com.z32.dash.core;

/** Settings copied from the car's Haltech tune. Change them here when the tune changes. */
public final class Tune {
    private Tune() {}

    public static final double ATMOSPHERE_KPA = 101.3;
    public static final double KPA_TO_PSI = 0.145038;

    /**
     * Overboost cut by flex fuel sensor reading, copied from NSP (Engine Functions -
     * Overboost Cut - Cut Pressure, read 27 Dec 2026 from the 15 Nov 2026 map). Boost
     * control is off on this car, so this cut is the boost the car is run up to and the
     * dash treats it as the limit.
     */
    private static final double[] OVERBOOST_ETHANOL_PCT = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
    private static final double[] OVERBOOST_CUT_PSI = {20, 20, 20, 20, 21, 22, 23, 25, 25, 25};

    /** The lowest cut in the table (20.0 psi). Used when the ethanol reading is missing. */
    public static final double OVERBOOST_PSI = 20.0;
    public static final double OVERBOOST_KPA = OVERBOOST_PSI / KPA_TO_PSI + ATMOSPHERE_KPA;

    /**
     * Overboost cut in gauge psi for an ethanol percentage, interpolated between the table's
     * points the way the ECU does and held flat past either end. NaN gives the lowest cut.
     */
    public static double overboostPsi(double ethanolPct) {
        if (Double.isNaN(ethanolPct)) return OVERBOOST_PSI;
        double[] x = OVERBOOST_ETHANOL_PCT, y = OVERBOOST_CUT_PSI;
        if (ethanolPct <= x[0]) return y[0];
        for (int i = 1; i < x.length; i++) {
            if (ethanolPct <= x[i]) {
                return y[i - 1] + (y[i] - y[i - 1]) * (ethanolPct - x[i - 1]) / (x[i] - x[i - 1]);
            }
        }
        return y[y.length - 1];
    }

    public static double psiToKpaAbs(double gaugePsi) {
        return gaugePsi / KPA_TO_PSI + ATMOSPHERE_KPA;
    }

    /** Fuel differential (rail minus manifold) below this is a warning. Target is 43.5. */
    public static final double FUEL_DIFF_WARN_PSI = 35.0;

    /** The full-screen fuel warning only fires at or above this boost, so decel is ignored. */
    public static final double FUEL_ALARM_MIN_BOOST_PSI = 0.0;
}
