package com.z32.dash.core;

/** Latest value and update time per channel. Written by the CAN thread, read by the UI. */
public final class DashState {
    private final double[] values = new double[Channel.COUNT];
    private final long[] updatedMs = new long[Channel.COUNT];
    private long frames;

    public synchronized void set(Channel c, double v, long nowMs) {
        values[c.ordinal()] = v;
        updatedMs[c.ordinal()] = nowMs;
    }

    public synchronized void countFrame() {
        frames++;
    }

    public synchronized long frames() {
        return frames;
    }

    /** Copies the current values and timestamps into the caller's arrays (length Channel.COUNT). */
    public synchronized void snapshot(double[] outValues, long[] outUpdatedMs) {
        System.arraycopy(values, 0, outValues, 0, values.length);
        System.arraycopy(updatedMs, 0, outUpdatedMs, 0, updatedMs.length);
    }

    public synchronized void clear() {
        java.util.Arrays.fill(values, 0);
        java.util.Arrays.fill(updatedMs, 0);
        frames = 0;
    }
}
