package com.z32.dash.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TuneTest {
    @Test
    public void overboostFollowsTheEthanolTable() {
        assertEquals(20.0, Tune.overboostPsi(0), 1e-9);     // below the first point: held flat
        assertEquals(20.0, Tune.overboostPsi(10), 1e-9);
        assertEquals(20.0, Tune.overboostPsi(17), 1e-9);
        assertEquals(20.0, Tune.overboostPsi(40), 1e-9);
        assertEquals(20.5, Tune.overboostPsi(45), 1e-9);    // between 40 % (20) and 50 % (21)
        assertEquals(21.0, Tune.overboostPsi(50), 1e-9);
        assertEquals(22.1, Tune.overboostPsi(61), 1e-9);    // the reading in the head unit photo
        assertEquals(23.0, Tune.overboostPsi(70), 1e-9);
        assertEquals(24.0, Tune.overboostPsi(75), 1e-9);
        assertEquals(25.0, Tune.overboostPsi(80), 1e-9);
        assertEquals(25.0, Tune.overboostPsi(100), 1e-9);
        assertEquals(25.0, Tune.overboostPsi(120), 1e-9);   // past the last point: held flat
    }

    @Test
    public void missingEthanolGivesTheLowestCut() {
        assertEquals(20.0, Tune.overboostPsi(Double.NaN), 1e-9);
        assertEquals(Tune.OVERBOOST_PSI, Tune.overboostPsi(Double.NaN), 1e-9);
    }

    @Test
    public void kpaConversionMatchesTheOriginalCut() {
        assertEquals(239.2, Tune.OVERBOOST_KPA, 0.1);       // NSP showed 239 kPa at 17 % ethanol
        assertEquals(Tune.OVERBOOST_KPA, Tune.psiToKpaAbs(20.0), 1e-9);
    }
}
