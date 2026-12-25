package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Arrays;

/** Loudness and peak control: the Grip Player's levels, the high-note tamer and the limiters. */
final class Levels {
    /** The Grip Player's 100% loudness (RMS). */
    static final double REFERENCE_RMS = 9194.0 / 32767.0;
    /** Every effect's loudness: RMS of its strongest 50 ms. */
    static final double TARGET = 0.30;

    private Levels() {
    }

    /** RMS of the loud half of 50 ms blocks (the median of the louder half). */
    static double loudRms(double[] y, int fs) {
        int b = Math.max(1, (int) (0.05 * fs));
        int n = y.length / b;
        if (n < 2) {
            double s = 0;
            for (double v : y) s += v * v;
            return Math.sqrt(s / y.length) + 1e-9;
        }
        double[] lv = new double[n];
        for (int k = 0; k < n; k++) {
            double s = 0;
            for (int i = k * b; i < (k + 1) * b; i++) s += y[i] * y[i];
            lv[k] = Math.sqrt(s / b);
        }
        Arrays.sort(lv);
        int from = n / 2, len = n - from;
        double med = len % 2 == 1 ? lv[from + len / 2] : 0.5 * (lv[from + len / 2 - 1] + lv[from + len / 2]);
        return med + 1e-9;
    }

    /**
     * gp_effects.tame_highs with its defaults: the band above 700 Hz is compressed 4:1 above -6 dB
     * of the 100% loudness, measured over 150 ms, the gain smoothed over 120 ms. Returns floats
     * widened to double, as the Python hands back float32.
     */
    static double[] tameHighs(double[] y, int rate) {
        double[] lp = Iir.lowpass(700, rate, 0.7071), hp = Iir.highpass(700, rate, 0.7071);
        double[] lo = Iir.sosfilt(new double[][] {lp, lp}, y);
        double[] hi = Iir.sosfilt(new double[][] {hp, hp}, y);
        int n = y.length;
        double[] sq = new double[n];
        for (int i = 0; i < n; i++) sq[i] = hi[i] * hi[i];
        double[] env = Arrays1d.uniformFilter(sq, Math.max(1, (int) (0.15 * rate)));
        double[] gr = new double[n];
        for (int i = 0; i < n; i++) {
            double e = Math.sqrt(Math.max(env[i], 0));
            double levelDb = 20 * Math.log10(Math.max(e, 1e-9) / REFERENCE_RMS);
            gr[i] = -Math.max(0, levelDb + 6.0) * (1 - 1 / 4.0);
        }
        gr = Arrays1d.uniformFilter(gr, Math.max(1, (int) (0.12 * rate)));
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double v = lo[i] + hi[i] * Math.pow(10, gr[i] / 20);
            if (!Double.isFinite(v)) {
                for (int j = 0; j < n; j++) out[j] = (float) y[j];
                return out;
            }
            out[i] = (float) v;
        }
        return out;
    }

    /** Scale so the strongest 50 ms has RMS {@link #TARGET}, then the peak limiter at 0.95. */
    static double[] normalise(double[] y, int fs) {
        int w = Math.max(1, (int) (0.05 * fs));
        double loud;
        if (y.length >= w) {
            double s = 0, best = 0;
            for (int i = 0; i < w; i++) s += y[i] * y[i];
            best = s;
            for (int i = w; i < y.length; i++) {
                s += y[i] * y[i] - y[i - w] * y[i - w];
                if (s > best) best = s;
            }
            loud = Math.sqrt(Math.max(best, 0) / w);
        } else {
            double s = 0;
            for (double v : y) s += v * v;
            loud = Math.sqrt(s / y.length);
        }
        if (loud < 1e-6) return y;
        double k = TARGET / loud;
        double[] out = new double[y.length];
        for (int i = 0; i < y.length; i++) out[i] = y[i] * k;
        return limiter(out, fs, 0.95, 2.0, 40.0);
    }

    /** Gain is the lowest needed within the next (and last) {@code lookMs}, recovering over {@code releaseMs}. */
    static double[] limiter(double[] y, int fs, double limit, double lookMs, double releaseMs) {
        int n = y.length;
        double[] need = new double[n];
        for (int i = 0; i < n; i++) need[i] = Math.min(1.0, limit / Math.max(Math.abs(y[i]), 1e-9));
        int k = Math.max(1, (int) (lookMs / 1000 * fs));
        double[] g = Arrays1d.minimumFilter(need, 2 * k + 1);
        double r = Math.exp(-1.0 / (releaseMs / 1000 * fs));
        double cur = 1.0;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double v = g[i];
            cur = v < cur ? v : r * cur + (1 - r) * v;
            out[i] = y[i] * cur;
        }
        return out;
    }

    /** Soft ceiling: untouched up to 0.9, then smoothly limited to 0.98. */
    static double ceiling(double v) {
        double a = Math.abs(v);
        if (a <= 0.9) return v;
        return Math.signum(v) * (0.9 + 0.08 * Math.tanh((a - 0.9) / 0.08));
    }
}
