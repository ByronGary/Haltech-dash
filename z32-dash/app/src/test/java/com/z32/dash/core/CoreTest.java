package com.z32.dash.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Values below come from the car: hot idle frames in the October CAN capture, checked against NSP. */
public class CoreTest {
    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    private static double value(DashState s, Channel c) {
        double[] v = new double[Channel.COUNT];
        long[] t = new long[Channel.COUNT];
        s.snapshot(v, t);
        return v[c.ordinal()];
    }

    @Test
    public void decodesIdleFrames() {
        DashState s = new DashState();
        HaltechDecoder.decode(0x360, bytes(3, 149, 1, 144, 0, 0, 0, 0), 8, s, 1);
        HaltechDecoder.decode(0x361, bytes(13, 177, 10, 130, 0, 0, 0, 0), 8, s, 1);
        HaltechDecoder.decode(0x3E0, bytes(13, 205, 12, 50, 12, 63, 9, 28), 8, s, 1);
        HaltechDecoder.decode(0x3E1, bytes(0, 0, 0, 0, 0, 170, 0, 0), 8, s, 1);
        HaltechDecoder.decode(0x471, bytes(12, 58, 0, 0, 3, 245, 0, 0), 8, s, 1);
        assertEquals(917, value(s, Channel.RPM), 0.01);
        assertEquals(40.0, value(s, Channel.MAP_KPA), 0.01);
        assertEquals(-8.89, value(s, Channel.BOOST_PSI), 0.01);
        assertEquals(36.14, value(s, Channel.FUEL_PSI), 0.01);
        assertEquals(24.32, value(s, Channel.OIL_PSI), 0.01);
        assertEquals(176.27, value(s, Channel.COOLANT_F), 0.01);
        assertEquals(17.0, value(s, Channel.ETHANOL), 0.01);
        assertEquals(45.40, value(s, Channel.FUEL_DIFF_PSI), 0.01);
    }

    @Test
    public void parserSurvivesJunkAndSplitReads() {
        byte[] stream = new byte[64];
        int n = 0;
        stream[n++] = 0x55;
        stream[n++] = (byte) 0xAA;
        stream[n++] = 0x01;
        n = WaveshareParser.encode(0x360, bytes(3, 149, 1, 144, 0, 0, 0, 0), 8, stream, n);
        n = WaveshareParser.encode(0x36A, bytes(0xAA, 0x55, 0, 0, 0, 0), 6, stream, n);
        final int[] ids = new int[4];
        final int[] count = {0};
        WaveshareParser p = new WaveshareParser();
        for (int i = 0; i < n; i++) {
            p.feed(new byte[] {stream[i]}, 1, (id, data, len) -> ids[count[0]++] = id);
        }
        assertEquals(2, count[0]);
        assertEquals(0x360, ids[0]);
        assertEquals(0x36A, ids[1]);
        assertEquals(3, p.droppedBytes());
    }

    @Test
    public void configCommandChecksum() {
        byte[] c = WaveshareParser.configCommand1Mbit(false);
        assertEquals(20, c.length);
        assertEquals(0x15, c[19] & 0xFF);
    }
}
