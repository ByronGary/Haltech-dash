package com.z32.dash.core;

/**
 * Decides when the full-screen fuel pressure warning shows: fuel differential below the
 * warning level while the engine is in boost. Decel drops (vacuum) do not trigger it.
 * The low reading must last CONFIRM_MS so one bad frame cannot trip it, and the warning
 * stays up for HOLD_MS after the pressure recovers so a short dip is still seen.
 * Not thread safe: call it from one thread (the UI poll).
 */
public final class FuelAlarm {
    public static final long CONFIRM_MS = 150;
    public static final long HOLD_MS = 3000;

    private long lowSince = -1;
    private long lastLow = -1;
    private boolean active;
    private boolean acknowledged;
    private double minPsi = Double.NaN;

    /**
     * @param fresh false when either reading has gone quiet; a stale value never triggers
     * @return true while the warning should be on screen
     */
    public boolean update(long nowMs, boolean fresh, double diffPsi, double boostPsi) {
        boolean low = fresh && diffPsi < Tune.FUEL_DIFF_WARN_PSI && boostPsi >= Tune.FUEL_ALARM_MIN_BOOST_PSI;
        if (low) {
            if (lowSince < 0) lowSince = nowMs;
            lastLow = nowMs;
            if (nowMs - lowSince >= CONFIRM_MS) {
                minPsi = active ? Math.min(minPsi, diffPsi) : diffPsi;
                active = true;
            }
        } else {
            lowSince = -1;
            if (active && nowMs - lastLow >= HOLD_MS) {
                active = false;
                acknowledged = false; // re-arm for the next event
                minPsi = Double.NaN;
            }
        }
        return showing();
    }

    public boolean showing() {
        return active && !acknowledged;
    }

    /** Lowest differential seen during the current event, NaN when there is none. */
    public double minPsi() {
        return minPsi;
    }

    /** Driver tapped the warning: hide it until this event is over. */
    public void acknowledge() {
        if (active) acknowledged = true;
    }
}
