package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Arrays;

/**
 * Recursive filters as second-order sections: each row is {b0, b1, b2, 1, a1, a2}, like
 * scipy.signal's sos arrays. Biquads follow the RBJ audio EQ cookbook.
 */
final class Iir {
    /** The two Q values that make a 4th-order Butterworth from two RBJ biquads. */
    static final double BUTTER4_Q1 = 0.5412, BUTTER4_Q2 = 1.3066;

    private Iir() {
    }

    static double[] lowpass(double f, double fs, double q) {
        double w = 2 * Math.PI * f / fs, al = Math.sin(w) / (2 * q), c = Math.cos(w);
        return norm((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al);
    }

    static double[] highpass(double f, double fs, double q) {
        double w = 2 * Math.PI * f / fs, al = Math.sin(w) / (2 * q), c = Math.cos(w);
        return norm((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al);
    }

    private static double[] norm(double b0, double b1, double b2, double a0, double a1, double a2) {
        return new double[] {b0 / a0, b1 / a0, b2 / a0, 1, a1 / a0, a2 / a0};
    }

    /**
     * scipy.signal.butter(order, f, fs=fs, output="sos") for a low-pass of even order: bilinear
     * transform with pre-warping, the gain in the first section, and the poles nearest the unit
     * circle last (zpk2sos's ordering).
     */
    static double[][] butterLowpass(int order, double f, double fs) {
        if (order % 2 != 0) throw new IllegalArgumentException("even orders only");
        double warped = 2 * fs * Math.tan(Math.PI * f / fs);
        int sections = order / 2;
        double[][] sos = new double[sections][];
        double gain = 1;
        // Analogue poles warped * exp(i pi (2k + order + 1) / (2 order)); the upper half plane, k = 0..sections-1
        double[] pr = new double[sections], pi = new double[sections];
        for (int k = 0; k < sections; k++) {
            double theta = Math.PI * (2 * k + 1 + order) / (2.0 * order);
            double sr = warped * Math.cos(theta), si = warped * Math.sin(theta);
            // z = (2 fs + s) / (2 fs - s)
            double nr = 2 * fs + sr, ni = si, dr = 2 * fs - sr, di = -si;
            double dd = dr * dr + di * di;
            pr[k] = (nr * dr + ni * di) / dd;
            pi[k] = (ni * dr - nr * di) / dd;
            // the analogue gain warped^order spread over the sections, times the bilinear factor
            // 1 / |2 fs - s|^2 for each conjugate pair
            gain *= warped * warped / dd;
        }
        Integer[] order2 = new Integer[sections];
        for (int k = 0; k < sections; k++) order2[k] = k;
        // farthest from the unit circle first
        Arrays.sort(order2, (a, b) -> Double.compare(Math.hypot(pr[a], pi[a]), Math.hypot(pr[b], pi[b])));
        for (int s = 0; s < sections; s++) {
            int k = order2[s];
            double a1 = -2 * pr[k], a2 = pr[k] * pr[k] + pi[k] * pi[k];
            double g = s == 0 ? gain : 1;
            sos[s] = new double[] {g, 2 * g, g, 1, a1, a2};
        }
        return sos;
    }

    /** scipy.signal.sosfilt from rest (direct form II transposed per section). */
    static double[] sosfilt(double[][] sos, double[] x) {
        double[] y = x.clone();
        for (double[] s : sos) {
            double b0 = s[0], b1 = s[1], b2 = s[2], a1 = s[4], a2 = s[5];
            double z0 = 0, z1 = 0;
            for (int i = 0; i < y.length; i++) {
                double xn = y[i];
                double out = b0 * xn + z0;
                z0 = b1 * xn - a1 * out + z1;
                z1 = b2 * xn - a2 * out;
                y[i] = out;
            }
        }
        return y;
    }

    static double[] sosfilt(double[][] sos, float[] x) {
        double[] d = new double[x.length];
        for (int i = 0; i < d.length; i++) d[i] = x[i];
        return sosfilt(sos, d);
    }
}
