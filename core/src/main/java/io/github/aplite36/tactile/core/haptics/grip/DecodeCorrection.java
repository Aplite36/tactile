package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Arrays;
import java.util.Comparator;

/**
 * A static correction for the controller's decoder curve, as in the Grip Player's
 * {@code DecodeCorrection}: from a measured curve (digital level in, measured level out, both in
 * dB) it builds a 256-point table of the gain that makes the output follow the input, at most
 * +-6 dB. A curve within 1.5 dB of straight, or no curve, leaves the signal alone.
 *
 * <p>No measured curve is in use today (the one measurement was rejected as implausible), so
 * the stream runs with this inactive.
 */
final class DecodeCorrection {
    static final int N_LUT = 256;

    boolean enabled = true;
    final boolean active;
    final double[] lutDbX;
    final double[] lutGainDb;

    /** @param curve pairs of {@code {inDb, outDb}}; null or fewer than two points for none */
    DecodeCorrection(double[][] curve) {
        if (curve == null || curve.length < 2) {
            active = false;
            lutDbX = new double[] {-1.0, 0.0};
            lutGainDb = new double[] {0.0, 0.0};
            return;
        }
        double[][] pts = curve.clone();
        Arrays.sort(pts, Comparator.comparingDouble(p -> p[0]));
        int n = pts.length;
        double[] in = new double[n], out = new double[n];
        for (int i = 0; i < n; i++) {
            in[i] = pts[i][0];
            out[i] = pts[i][1];
        }
        int nTop = Math.min(3, n);
        double[] top = new double[nTop];
        for (int i = 0; i < nTop; i++) top[i] = out[n - nTop + i] - in[n - nTop + i];
        double shift = OutputMath.pairwiseSum(top, 0, nTop) / nTop;
        double[] shifted = new double[n];
        double maxDev = 0;
        for (int i = 0; i < n; i++) {
            shifted[i] = out[i] - shift;
            maxDev = Math.max(maxDev, Math.abs(shifted[i] - in[i]));
        }
        if (maxDev < 1.5) {
            active = false;
            lutDbX = new double[] {in[0], in[n - 1]};
            lutGainDb = new double[] {0.0, 0.0};
            return;
        }
        active = true;
        double[] mono = new double[n];
        for (int i = 0; i < n; i++) mono[i] = i == 0 ? shifted[0] : Math.max(mono[i - 1], shifted[i]);
        lutDbX = linspace(in[0], in[n - 1], N_LUT);
        lutGainDb = new double[N_LUT];
        for (int i = 0; i < N_LUT; i++) {
            // the input level needed to produce output level grid[i]
            double inv = OutputMath.interp(lutDbX[i], mono, in, in[0], in[n - 1]);
            lutGainDb[i] = Math.max(-6.0, Math.min(6.0, inv - lutDbX[i]));
        }
    }

    /** True when the correction changes the signal. */
    boolean changesSignal() {
        return enabled && active;
    }

    /** The corrected sample, rounded to float32 as the Python does. Only when {@link #changesSignal}. */
    float apply(double x) {
        double levelDb = 20.0 * Math.log10(Math.max(Math.abs(x), 1e-9));
        double gainDb = OutputMath.interp(levelDb, lutDbX, lutGainDb, 0.0, 0.0);
        return (float) (x * Math.pow(10.0, gainDb / 20.0));
    }

    /** {@code np.linspace(a, b, n)}. */
    static double[] linspace(double a, double b, int n) {
        double[] y = new double[n];
        double step = (b - a) / (n - 1);
        for (int i = 0; i < n; i++) y[i] = i * step + a;
        y[n - 1] = b;
        return y;
    }
}
