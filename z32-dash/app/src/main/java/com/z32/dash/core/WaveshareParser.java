package com.z32.dash.core;

/**
 * Parser for the Waveshare USB-CAN-A "variable length" serial protocol:
 *   0xAA, type, id (2 bytes standard / 4 bytes extended, low byte first), data[dlc], 0x55
 *   type = 0xC0 | (extended ? 0x20 : 0) | (remote ? 0x10 : 0) | dlc
 * 0xAA and 0x55 can also appear inside the data, so a frame is only accepted when the
 * end byte sits exactly where the length says it should; otherwise the parser drops one
 * byte and looks for the next start.
 */
public final class WaveshareParser {
    public interface Listener {
        void onFrame(int id, byte[] data, int len);
    }

    private final byte[] buf = new byte[8192];
    private int n;
    private final byte[] frameData = new byte[8];
    private long dropped;

    /** Bytes skipped while hunting for a frame start. Non-zero means noise or lost sync. */
    public long droppedBytes() {
        return dropped;
    }

    public void feed(byte[] in, int count, Listener listener) {
        int offset = 0;
        while (offset < count) {
            int chunk = Math.min(count - offset, buf.length - n);
            System.arraycopy(in, offset, buf, n, chunk);
            n += chunk;
            offset += chunk;
            drain(listener);
        }
    }

    private void drain(Listener listener) {
        int p = 0;
        while (true) {
            if (n - p < 2) break;
            if ((buf[p] & 0xFF) != 0xAA) { p++; dropped++; continue; }
            int type = buf[p + 1] & 0xFF;
            int dlc = type & 0x0F;
            if ((type & 0xC0) != 0xC0 || dlc > 8) { p++; dropped++; continue; }
            boolean extended = (type & 0x20) != 0;
            int idLen = extended ? 4 : 2;
            int total = 2 + idLen + dlc + 1;
            if (n - p < total) break;
            if ((buf[p + total - 1] & 0xFF) != 0x55) { p++; dropped++; continue; }
            int id = 0;
            for (int i = idLen - 1; i >= 0; i--) {
                id = (id << 8) | (buf[p + 2 + i] & 0xFF);
            }
            boolean remote = (type & 0x10) != 0;
            if (!remote) {
                System.arraycopy(buf, p + 2 + idLen, frameData, 0, dlc);
                listener.onFrame(id, frameData, dlc);
            }
            p += total;
        }
        if (p > 0) {
            System.arraycopy(buf, p, buf, 0, n - p);
            n -= p;
        }
        if (n == buf.length) { n = 0; dropped += buf.length; }
    }

    /**
     * The 20-byte command that sets the adapter's CAN speed and mode. This goes to the
     * adapter over serial; nothing is transmitted on the CAN bus.
     *
     * @param silent true = adapter listens without acknowledging frames (needs another
     *               node on the bus to acknowledge); false = normal mode
     */
    public static byte[] configCommand1Mbit(boolean silent) {
        byte[] c = new byte[20];
        c[0] = (byte) 0xAA;
        c[1] = (byte) 0x55;
        c[2] = 0x12;                    // use the variable-length protocol
        c[3] = 0x01;                    // CAN speed: 1 Mbit/s
        c[4] = 0x01;                    // standard 11-bit frames
        // c[5..8] filter id, c[9..12] mask: all zero = accept everything
        c[13] = (byte) (silent ? 0x02 : 0x00);
        c[14] = 0x01;
        int sum = 0;
        for (int i = 2; i < 19; i++) sum += c[i] & 0xFF;
        c[19] = (byte) sum;
        return c;
    }

    /** Encodes a standard data frame the way the adapter sends it. Used by demo, replay and tests. */
    public static int encode(int id, byte[] data, int len, byte[] out, int at) {
        out[at++] = (byte) 0xAA;
        out[at++] = (byte) (0xC0 | len);
        out[at++] = (byte) (id & 0xFF);
        out[at++] = (byte) ((id >> 8) & 0xFF);
        System.arraycopy(data, 0, out, at, len);
        at += len;
        out[at++] = 0x55;
        return at;
    }
}
