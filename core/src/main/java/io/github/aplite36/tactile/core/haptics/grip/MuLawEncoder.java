package io.github.aplite36.tactile.core.haptics.grip;

/**
 * G.711 u-law with first-order noise shaping (error feedback), as in the Grip Player's
 * {@code MuLawEncoder}. Each channel keeps the last quantisation error and subtracts 0.85 of
 * it from the next sample, which pushes the noise up in frequency, away from what the grips
 * reproduce best. The error is capped at half a step so it can't run away at the edges.
 */
final class MuLawEncoder {
    /** The u-law byte for silence. */
    static final byte SILENCE = (byte) 0xFF;

    static final int[] DECODE = new int[256];
    /** Index = 16-bit sample + 32768. */
    static final byte[] ENCODE = new byte[65536];
    private static final int[] STEP = new int[256];
    private static final double C = 0.85;

    static {
        for (int b = 0; b < 256; b++) {
            int u = ~b & 0xFF;
            int t = (((u & 0x0F) << 3) + 0x84) << ((u & 0x70) >> 4);
            DECODE[b] = (u & 0x80) != 0 ? 0x84 - t : t - 0x84;
        }
        for (int x = -32768; x < 32768; x++) ENCODE[x + 32768] = (byte) encodeInt(x);
        for (int code = 0; code < 256; code++) {
            int lo = code > 0 ? DECODE[code - 1] : DECODE[code];
            int hi = code < 255 ? DECODE[code + 1] : DECODE[code];
            STEP[code] = Math.max(1, Math.abs(hi - lo) / 2);
        }
    }

    private final double[] ePrev;
    boolean noiseShaping = true;

    MuLawEncoder(int channels) {
        ePrev = new double[channels];
    }

    /** The u-law byte for a 16-bit sample (gp_core's {@code _ulaw_encode_int}). */
    static int encodeInt(int x) {
        int sign = x < 0 ? 0x80 : 0;
        int m = Math.min(Math.abs(x), 32635) + 0x84;
        int exp = 31 - Integer.numberOfLeadingZeros(m) - 7;
        exp = Math.max(0, Math.min(7, exp));
        int mant = (m >> (exp + 3)) & 0x0F;
        return ~(sign | (exp << 4) | mant) & 0xFF;
    }

    /** Encodes {@code n} samples of one channel into {@code out} from {@code off}. */
    void encode(float[] x, int n, int channel, byte[] out, int off) {
        if (!noiseShaping) {
            for (int i = 0; i < n; i++) {
                // as gp_core.ulaw_encode: the scaling happens in float32
                float s = (float) Math.rint(x[i] * 32767.0f);
                int xi = (int) Math.max(-32767f, Math.min(32767f, s));
                out[off + i] = ENCODE[xi + 32768];
            }
            return;
        }
        double e = ePrev[channel];
        for (int i = 0; i < n; i++) {
            double v = x[i] - C * e;
            double r = Math.rint(v * 32767.0);
            int xi = r > 32767 ? 32767 : r < -32768 ? -32768 : (int) r;
            int code = ENCODE[xi + 32768] & 0xFF;
            double q = DECODE[code] / 32767.0;
            e = q - v;
            double st = STEP[code] / 32767.0;
            if (e > st) e = st;
            else if (e < -st) e = -st;
            out[off + i] = (byte) code;
        }
        ePrev[channel] = e;
    }

    /** Forgets the carried error, for a fresh start after silence. */
    void reset() {
        java.util.Arrays.fill(ePrev, 0.0);
    }

    double carriedError(int channel) {
        return ePrev[channel];
    }
}
