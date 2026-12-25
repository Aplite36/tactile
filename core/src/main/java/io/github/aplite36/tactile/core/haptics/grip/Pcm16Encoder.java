package io.github.aplite36.tactile.core.haptics.grip;

import java.util.function.DoubleSupplier;

/**
 * 16-bit PCM with TPDF dither (two uniform draws, +-1 LSB in all), as in the Grip Player's
 * {@code Pcm16Encoder}. The random source is injectable: it returns doubles in [0, 1), drawn
 * in numpy's order (every sample of the block, left then right, then the second draw for each).
 */
final class Pcm16Encoder {
    private final DoubleSupplier uniform;
    private double[] draws = new double[0];

    Pcm16Encoder(DoubleSupplier uniform) {
        this.uniform = uniform;
    }

    /** Encodes one stereo block. */
    void encode(float[] left, float[] right, int n, short[] outLeft, short[] outRight) {
        int m = 2 * n;
        if (draws.length < 2 * m) draws = new double[2 * m];
        for (int i = 0; i < 2 * m; i++) draws[i] = -0.5 + uniform.getAsDouble();
        for (int i = 0; i < n; i++) {
            outLeft[i] = quantise(left[i] * 32767.0, draws[2 * i] + draws[m + 2 * i]);
            outRight[i] = quantise(right[i] * 32767.0, draws[2 * i + 1] + draws[m + 2 * i + 1]);
        }
    }

    private static short quantise(double scaled, double dither) {
        double q = Math.rint(scaled + dither);
        return (short) (q > 32767 ? 32767 : q < -32768 ? -32768 : q);
    }
}
