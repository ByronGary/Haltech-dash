package com.z32.dash.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FuelAlarmTest {
    private static final double OK = 44.0, LOW = 28.0, BOOST = 12.0, VACUUM = -9.0;

    @Test
    public void lowInBoostTriggersAfterConfirmTime() {
        FuelAlarm a = new FuelAlarm();
        assertFalse(a.update(0, true, LOW, BOOST));
        assertFalse(a.update(100, true, LOW, BOOST));
        assertTrue(a.update(150, true, LOW, BOOST));
        assertEquals(28.0, a.minPsi(), 0.001);
    }

    @Test
    public void oneBadFrameDoesNotTrigger() {
        FuelAlarm a = new FuelAlarm();
        assertFalse(a.update(0, true, LOW, BOOST));
        assertFalse(a.update(33, true, OK, BOOST));
        assertFalse(a.update(200, true, LOW, BOOST)); // the clock restarts
        assertFalse(a.update(300, true, LOW, BOOST));
        assertTrue(a.update(350, true, LOW, BOOST));
    }

    @Test
    public void decelDropsAndStaleDataAreIgnored() {
        FuelAlarm a = new FuelAlarm();
        for (long t = 0; t <= 5000; t += 33) {
            assertFalse(a.update(t, true, 2.5, VACUUM));   // pump-off reading on decel
            assertFalse(a.update(t, false, 2.5, BOOST));   // stale channel
        }
        assertFalse(a.update(6000, true, 34.9, -0.1));     // just under atmospheric
    }

    @Test
    public void thresholdsAreExclusiveAndInclusive() {
        FuelAlarm a = new FuelAlarm();
        a.update(0, true, 35.0, BOOST);
        assertFalse(a.update(500, true, 35.0, BOOST));     // exactly at the warning level is fine
        a.update(1000, true, 34.9, 0.0);
        assertTrue(a.update(1200, true, 34.9, 0.0));       // 0 psi boost counts as in boost
    }

    @Test
    public void holdsAfterRecoveryAndTracksLowest() {
        FuelAlarm a = new FuelAlarm();
        a.update(0, true, 33.0, BOOST);
        assertTrue(a.update(200, true, 33.0, BOOST));
        assertTrue(a.update(300, true, 21.0, BOOST));
        assertTrue(a.update(400, true, 30.0, BOOST));
        assertEquals(21.0, a.minPsi(), 0.001);
        assertTrue(a.update(500, true, OK, BOOST));         // recovered, still showing
        assertTrue(a.update(3399, true, OK, BOOST));
        assertFalse(a.update(3400, true, OK, BOOST));       // 3 s after the last low reading
        assertTrue(Double.isNaN(a.minPsi()));
    }

    @Test
    public void tapHidesThisEventAndTheNextOneShowsAgain() {
        FuelAlarm a = new FuelAlarm();
        a.update(0, true, LOW, BOOST);
        assertTrue(a.update(200, true, LOW, BOOST));
        a.acknowledge();
        assertFalse(a.update(300, true, LOW, BOOST));       // still low, stays hidden
        assertFalse(a.update(4000, true, OK, BOOST));       // event over, re-armed
        a.update(5000, true, LOW, BOOST);
        assertTrue(a.update(5200, true, LOW, BOOST));
    }

    @Test
    public void tapWithNoWarningDoesNothing() {
        FuelAlarm a = new FuelAlarm();
        a.acknowledge();
        a.update(0, true, LOW, BOOST);
        assertTrue(a.update(200, true, LOW, BOOST));
    }
}
