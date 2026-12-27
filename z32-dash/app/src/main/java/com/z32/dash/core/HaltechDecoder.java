package com.z32.dash.core;

/**
 * Haltech CAN broadcast (v2/v3) decoder for the channels the dash shows.
 * 1 Mbit/s, 11-bit IDs, big-endian 16-bit values. Pressures arrive as 0.1 kPa ABSOLUTE,
 * temperatures as 0.1 K. Offsets and scales match haltech_v3_can_z32.xml.
 */
public final class HaltechDecoder {
    private static final double KPA_TO_PSI = Tune.KPA_TO_PSI;
    private static final double ATMOSPHERE_KPA = Tune.ATMOSPHERE_KPA;
    private static final double STOICH_GASOLINE = 14.7;

    private HaltechDecoder() {}

    private static int u16(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    private static int s16(byte[] d, int o) {
        return (short) u16(d, o);
    }

    private static double gaugePsi(int rawTenthKpaAbs) {
        return (rawTenthKpaAbs * 0.1 - ATMOSPHERE_KPA) * KPA_TO_PSI;
    }

    private static double kelvinTenthsToF(int raw) {
        return (raw * 0.1 - 273.15) * 9.0 / 5.0 + 32.0;
    }

    /** Decodes one frame into state. Unknown IDs and short frames are ignored. */
    public static void decode(int id, byte[] d, int len, DashState s, long nowMs) {
        s.countFrame();
        switch (id) {
            case 0x360:
                if (len < 6) return;
                s.set(Channel.RPM, u16(d, 0), nowMs);
                s.set(Channel.MAP_KPA, u16(d, 2) * 0.1, nowMs);
                s.set(Channel.BOOST_PSI, gaugePsi(u16(d, 2)), nowMs);
                s.set(Channel.TPS, u16(d, 4) * 0.1, nowMs);
                break;
            case 0x361:
                if (len < 4) return;
                s.set(Channel.FUEL_PSI, gaugePsi(u16(d, 0)), nowMs);
                s.set(Channel.OIL_PSI, gaugePsi(u16(d, 2)), nowMs);
                break;
            case 0x362:
                if (len < 6) return;
                s.set(Channel.INJ_DUTY, u16(d, 0) * 0.1, nowMs);
                s.set(Channel.TIMING, s16(d, 4) * 0.1, nowMs);
                break;
            case 0x368:
                if (len < 4) return;
                s.set(Channel.AFR1, u16(d, 0) * 0.001 * STOICH_GASOLINE, nowMs);
                s.set(Channel.AFR2, u16(d, 2) * 0.001 * STOICH_GASOLINE, nowMs);
                break;
            case 0x36A:
                if (len < 2) return;
                s.set(Channel.KNOCK, u16(d, 0) * 0.01, nowMs);
                break;
            case 0x370:
                if (len < 2) return;
                s.set(Channel.SPEED_MPH, u16(d, 0) * 0.1 * 0.621371, nowMs);
                break;
            case 0x372:
                if (len < 2) return;
                s.set(Channel.BATTERY, u16(d, 0) * 0.1, nowMs);
                break;
            case 0x3E0:
                if (len < 4) return;
                s.set(Channel.COOLANT_F, kelvinTenthsToF(u16(d, 0)), nowMs);
                s.set(Channel.IAT_F, kelvinTenthsToF(u16(d, 2)), nowMs);
                break;
            case 0x3E1:
                if (len < 6) return;
                s.set(Channel.ETHANOL, u16(d, 4) * 0.1, nowMs);
                break;
            case 0x3E9:
                if (len < 6) return;
                s.set(Channel.AFR_TARGET, u16(d, 4) * 0.001 * STOICH_GASOLINE, nowMs);
                break;
            case 0x470:
                if (len < 8) return;
                s.set(Channel.GEAR, d[7] & 0xFF, nowMs);
                break;
            case 0x471:
                if (len < 2) return;
                s.set(Channel.FUEL_DIFF_PSI, u16(d, 0) * 0.1 * KPA_TO_PSI, nowMs);
                break;
            default:
                break;
        }
    }
}
