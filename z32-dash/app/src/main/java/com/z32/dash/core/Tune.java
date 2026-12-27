package com.z32.dash.core;

/** Settings copied from the car's Haltech tune. Change them here when the tune changes. */
public final class Tune {
    private Tune() {}

    /**
     * Overboost cut, kPa absolute. Boost control is off on this car, so this is the boost
     * the car is run up to: the dash treats it as the limit and goes red past it.
     */
    public static final double OVERBOOST_KPA = 239.0;

    public static final double ATMOSPHERE_KPA = 101.3;
    public static final double KPA_TO_PSI = 0.145038;

    /** The same limit as gauge psi (20.0). */
    public static final double OVERBOOST_PSI = (OVERBOOST_KPA - ATMOSPHERE_KPA) * KPA_TO_PSI;

    /** Fuel differential (rail minus manifold) below this is a warning. Target is 43.5. */
    public static final double FUEL_DIFF_WARN_PSI = 35.0;

    /** The full-screen fuel warning only fires at or above this boost, so decel is ignored. */
    public static final double FUEL_ALARM_MIN_BOOST_PSI = 0.0;
}
