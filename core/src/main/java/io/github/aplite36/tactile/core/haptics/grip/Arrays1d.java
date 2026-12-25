package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Arrays;

/**
 * Small array tools with numpy and scipy.ndimage behaviour: windows, interpolation and the
 * running filters (edges repeat the end samples, scipy's mode "nearest").
 */
final class Arrays1d {
    private Arrays1d() {
    }

    /** numpy.hanning(n + 1)[:n]: the periodic Hann window used by the STFTs. */
    static double[] hann(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        return w;
    }

    /** numpy.interp at one point; {@code xp} increasing, clamped at both ends. */
    static double interp(double x, double[] xp, double[] fp) {
        int n = xp.length;
        if (x <= xp[0]) return fp[0];
        if (x >= xp[n - 1]) return fp[n - 1];
        int i = Arrays.binarySearch(xp, x);
        if (i >= 0) return fp[i];
        int j = -i - 1;                      // xp[j - 1] < x < xp[j]
        double t = (x - xp[j - 1]) / (xp[j] - xp[j - 1]);
        return fp[j - 1] + t * (fp[j] - fp[j - 1]);
    }

    /** numpy.interp at many points, {@code x} and {@code xp} both increasing. */
    static double[] interp(double[] x, double[] xp, double[] fp) {
        double[] out = new double[x.length];
        int n = xp.length, j = 0;
        for (int i = 0; i < x.length; i++) {
            double v = x[i];
            if (v <= xp[0]) {
                out[i] = fp[0];
            } else if (v >= xp[n - 1]) {
                out[i] = fp[n - 1];
            } else {
                while (xp[j + 1] <= v) j++;
                double slope = (fp[j + 1] - fp[j]) / (xp[j + 1] - xp[j]);
                out[i] = slope * (v - xp[j]) + fp[j];
            }
        }
        return out;
    }

    /** numpy.linspace(start, stop, n). */
    static double linspace(double start, double stop, int n, int i) {
        if (i == n - 1) return stop;
        return start + i * ((stop - start) / (n - 1));
    }

    private static int clamp(int i, int n) {
        return i < 0 ? 0 : i >= n ? n - 1 : i;
    }

    /** scipy.ndimage.uniform_filter1d(x, size, mode="nearest"): window [i - size/2, i - size/2 + size). */
    static double[] uniformFilter(double[] x, int size) {
        int n = x.length;
        double[] out = new double[n];
        if (n == 0) return out;
        int left = size / 2;
        double sum = 0;
        for (int j = -left; j < size - left; j++) sum += x[clamp(j, n)];
        out[0] = sum / size;
        for (int i = 1; i < n; i++) {
            sum += x[clamp(i - left + size - 1, n)] - x[clamp(i - left - 1, n)];
            out[i] = sum / size;
        }
        return out;
    }

    /** scipy.ndimage.minimum_filter1d(x, size, mode="nearest"), size odd. */
    static double[] minimumFilter(double[] x, int size) {
        int n = x.length, half = size / 2;
        double[] out = new double[n];
        // monotone deque of indices into the clamped sequence
        int[] dq = new int[n + size];
        int head = 0, tail = 0;
        for (int p = -half; p < n + half; p++) {
            double v = x[clamp(p, n)];
            while (tail > head && x[clamp(dq[tail - 1], n)] >= v) tail--;
            dq[tail++] = p;
            int i = p - half;                 // window [i - half, i + half] is complete
            if (i >= 0) {
                while (dq[head] < i - half) head++;
                out[i] = x[clamp(dq[head], n)];
            }
        }
        return out;
    }

    /** scipy.ndimage.median_filter(x, size, mode="nearest") in 1-D, size odd. */
    static double[] medianFilter(double[] x, int size) {
        int n = x.length, half = size / 2;
        double[] out = new double[n];
        double[] win = new double[size];
        for (int j = 0; j < size; j++) win[j] = x[clamp(j - half, n)];
        Arrays.sort(win);
        out[0] = win[half];
        for (int i = 1; i < n; i++) {
            double gone = x[clamp(i - half - 1, n)], come = x[clamp(i + half, n)];
            if (gone != come) {
                int k = Arrays.binarySearch(win, gone);
                // remove `gone`, then slide `come` into place
                if (come > gone) {
                    while (k + 1 < size && win[k + 1] < come) {
                        win[k] = win[k + 1];
                        k++;
                    }
                } else {
                    while (k > 0 && win[k - 1] > come) {
                        win[k] = win[k - 1];
                        k--;
                    }
                }
                win[k] = come;
            }
            out[i] = win[half];
        }
        return out;
    }
}
