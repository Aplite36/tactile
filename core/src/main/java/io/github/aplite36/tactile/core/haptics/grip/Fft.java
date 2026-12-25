package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Discrete Fourier transforms with numpy's conventions: forward is unscaled, inverse divides by
 * n. Powers of two use an iterative radix-2 transform; any other length goes through Bluestein's
 * chirp, so every length is exact (not zero-padded).
 */
final class Fft {
    /** Plans up to this size are kept (about 2.5 MB at the largest); bigger ones are built per call. */
    private static final int MAX_CACHED = 1 << 17;
    private static final ConcurrentHashMap<Integer, Plan> PLANS = new ConcurrentHashMap<>();

    private Fft() {
    }

    static boolean isPowerOfTwo(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }

    /** In place, any length. */
    static void transform(double[] re, double[] im, boolean inverse) {
        int n = re.length;
        if (n <= 1) return;
        if (isPowerOfTwo(n)) radix2(re, im, inverse, plan(n));
        else bluestein(re, im, inverse);
        if (inverse) scale(re, im, n, 1.0 / n);
    }

    private static void scale(double[] re, double[] im, int n, double s) {
        for (int i = 0; i < n; i++) {
            re[i] *= s;
            im[i] *= s;
        }
    }

    static Plan plan(int n) {
        return n <= MAX_CACHED ? PLANS.computeIfAbsent(n, Plan::new) : new Plan(n);
    }

    /** Bit-reversal swaps and twiddles for one power-of-two size. */
    static final class Plan {
        final int n;
        final int[] swaps;
        /** e^(-2 pi i k / (2h)) for each stage of half-length h, starting at index h - 1. */
        final double[] wRe, wIm;

        Plan(int n) {
            this.n = n;
            int count = 0;
            int[] pairs = new int[n];
            for (int i = 1, j = 0; i < n; i++) {
                int bit = n >> 1;
                for (; (j & bit) != 0; bit >>= 1) j ^= bit;
                j ^= bit;
                if (i < j) {
                    pairs[count++] = i;
                    pairs[count++] = j;
                }
            }
            swaps = Arrays.copyOf(pairs, count);
            wRe = new double[Math.max(1, n)];
            wIm = new double[Math.max(1, n)];
            int last = n / 2;                          // the largest stage, computed directly
            for (int k = 0; k < last; k++) {
                double a = 2 * Math.PI * k / n;
                wRe[last - 1 + k] = Math.cos(a);
                wIm[last - 1 + k] = -Math.sin(a);
            }
            for (int h = last / 2; h >= 1; h >>= 1) {   // smaller stages are every other entry
                for (int k = 0; k < h; k++) {
                    wRe[h - 1 + k] = wRe[2 * h - 1 + 2 * k];
                    wIm[h - 1 + k] = wIm[2 * h - 1 + 2 * k];
                }
            }
        }

        /** e^(-2 pi i k / n), for k below n / 2. */
        double cos(int k) {
            return wRe[n / 2 - 1 + k];
        }

        double minusSin(int k) {
            return wIm[n / 2 - 1 + k];
        }
    }

    /**
     * Unscaled transform of length {@code p.n}: bit-reversed order, then radix-2 stages fused in
     * pairs (radix 4), with one plain radix-2 stage first when log2 n is odd.
     */
    static void radix2(double[] re, double[] im, boolean inverse, Plan p) {
        int n = p.n;
        int[] sw = p.swaps;
        for (int s = 0; s < sw.length; s += 2) {
            int i = sw[s], j = sw[s + 1];
            double t = re[i];
            re[i] = re[j];
            re[j] = t;
            t = im[i];
            im[i] = im[j];
            im[j] = t;
        }
        int h = 1;
        if (Integer.numberOfTrailingZeros(n) % 2 == 1) {
            for (int i = 0; i + 1 < n; i += 2) {
                double ar = re[i], ai = im[i], br = re[i + 1], bi = im[i + 1];
                re[i] = ar + br;
                im[i] = ai + bi;
                re[i + 1] = ar - br;
                im[i + 1] = ai - bi;
            }
            h = 2;
        }
        double sign = inverse ? -1 : 1;
        double[] wRe = p.wRe, wIm = p.wIm;
        for (; 4 * h <= n; h <<= 2) {
            int len = 4 * h, o1 = h - 1, o2 = 2 * h - 1;
            for (int i = 0; i < n; i += len) {
                for (int k = 0; k < h; k++) {
                    double w1r = wRe[o1 + k], w1i = sign * wIm[o1 + k];
                    double w2r = wRe[o2 + k], w2i = sign * wIm[o2 + k];
                    int i0 = i + k, i1 = i0 + h, i2 = i1 + h, i3 = i2 + h;
                    double b1r = re[i1] * w1r - im[i1] * w1i, b1i = re[i1] * w1i + im[i1] * w1r;
                    double b3r = re[i3] * w1r - im[i3] * w1i, b3i = re[i3] * w1i + im[i3] * w1r;
                    double s0r = re[i0] + b1r, s0i = im[i0] + b1i, s1r = re[i0] - b1r, s1i = im[i0] - b1i;
                    double s2r = re[i2] + b3r, s2i = im[i2] + b3i, s3r = re[i2] - b3r, s3i = im[i2] - b3i;
                    double c2r = s2r * w2r - s2i * w2i, c2i = s2r * w2i + s2i * w2r;
                    double t3r = s3r * w2r - s3i * w2i, t3i = s3r * w2i + s3i * w2r;
                    // times -i (forward) or +i (inverse): the second stage's twiddle for k + h
                    double c3r = sign * t3i, c3i = -sign * t3r;
                    re[i0] = s0r + c2r;
                    im[i0] = s0i + c2i;
                    re[i2] = s0r - c2r;
                    im[i2] = s0i - c2i;
                    re[i1] = s1r + c3r;
                    im[i1] = s1i + c3i;
                    re[i3] = s1r - c3r;
                    im[i3] = s1i - c3i;
                }
            }
        }
    }

    private static void bluestein(double[] re, double[] im, boolean inverse) {
        int n = re.length;
        int m = Integer.highestOneBit(2 * n - 1);
        if (m < 2 * n - 1) m <<= 1;
        Plan plan = plan(m);
        double[] cr = new double[n], ci = new double[n];
        chirp(n, cr, ci);
        if (!inverse) for (int k = 0; k < n; k++) ci[k] = -ci[k];
        double[] ar = new double[m], ai = new double[m];
        for (int k = 0; k < n; k++) {
            ar[k] = re[k] * cr[k] - im[k] * ci[k];
            ai[k] = re[k] * ci[k] + im[k] * cr[k];
        }
        double[] br = new double[m], bi = new double[m];
        br[0] = cr[0];
        bi[0] = -ci[0];
        for (int k = 1; k < n; k++) {
            br[k] = br[m - k] = cr[k];
            bi[k] = bi[m - k] = -ci[k];
        }
        radix2(ar, ai, false, plan);
        radix2(br, bi, false, plan);
        for (int i = 0; i < m; i++) {
            double r = ar[i] * br[i] - ai[i] * bi[i];
            ai[i] = ar[i] * bi[i] + ai[i] * br[i];
            ar[i] = r;
        }
        radix2(ar, ai, true, plan);
        double s = 1.0 / m;
        for (int k = 0; k < n; k++) {
            double r = ar[k] * s, i = ai[k] * s;
            re[k] = r * cr[k] - i * ci[k];
            im[k] = r * ci[k] + i * cr[k];
        }
    }

    /** How many rotation steps between exact anchors in {@link #chirp} and {@link #turns}. */
    private static final int ANCHOR = 32;

    /** cos and sin of pi k^2 / n for k below n: exact every few steps, rotated in between. */
    static void chirp(int n, double[] c, double[] s) {
        long twoN = 2L * n;
        double zr = 0, zi = 0, rr = 0, ri = 0;
        double stepR = Math.cos(2 * Math.PI / n), stepI = Math.sin(2 * Math.PI / n);
        for (int k = 0; k < n; k++) {
            if (k % ANCHOR == 0) {
                double a = Math.PI * (((long) k * k) % twoN) / n;   // exact angle, even for long inputs
                zr = Math.cos(a);
                zi = Math.sin(a);
                double b = Math.PI * ((2L * k + 1) % twoN) / n;
                rr = Math.cos(b);
                ri = Math.sin(b);
            }
            c[k] = zr;
            s[k] = zi;
            double t = zr * rr - zi * ri;                // z *= e^(i pi (2k + 1) / n)
            zi = zr * ri + zi * rr;
            zr = t;
            t = rr * stepR - ri * stepI;                 // r *= e^(2 i pi / n)
            ri = rr * stepI + ri * stepR;
            rr = t;
        }
    }

    /** cos and -sin of pi k / h for k below h: exact every few steps, rotated in between. */
    static void turns(int h, double[] c, double[] s) {
        double stepR = Math.cos(Math.PI / h), stepI = -Math.sin(Math.PI / h);
        double zr = 0, zi = 0;
        for (int k = 0; k < h; k++) {
            if (k % ANCHOR == 0) {
                zr = Math.cos(Math.PI * k / h);
                zi = -Math.sin(Math.PI * k / h);
            }
            c[k] = zr;
            s[k] = zi;
            double t = zr * stepR - zi * stepI;
            zi = zr * stepI + zi * stepR;
            zr = t;
        }
    }

    /** numpy.fft.rfft of real {@code x[0 .. n)}, any length: bins 0..n/2. */
    static void rfft(double[] x, int n, double[] outRe, double[] outIm) {
        if (n % 2 != 0 || n < 4) {
            double[] re = Arrays.copyOf(x, n), im = new double[n];
            transform(re, im, false);
            System.arraycopy(re, 0, outRe, 0, n / 2 + 1);
            System.arraycopy(im, 0, outIm, 0, n / 2 + 1);
            return;
        }
        int h = n / 2;
        double[] zr = new double[h], zi = new double[h];
        for (int i = 0; i < h; i++) {
            zr[i] = x[2 * i];
            zi[i] = x[2 * i + 1];
        }
        transform(zr, zi, false);
        Plan tw = isPowerOfTwo(n) ? plan(n) : null;
        unpack(zr, zi, h, tw, outRe, outIm);
    }

    /** Splits the half-length transform of the packed even/odd samples into the real spectrum. */
    private static void unpack(double[] zr, double[] zi, int h, Plan tw, double[] outRe, double[] outIm) {
        double[] wc = null, ws = null;
        if (tw == null) {
            wc = new double[h];
            ws = new double[h];
            turns(h, wc, ws);
        }
        outRe[0] = zr[0] + zi[0];
        outIm[0] = 0;
        outRe[h] = zr[0] - zi[0];
        outIm[h] = 0;
        for (int k = 1; k < h; k++) {
            double er = 0.5 * (zr[k] + zr[h - k]), ei = 0.5 * (zi[k] - zi[h - k]);
            double or = 0.5 * (zi[k] + zi[h - k]), oi = -0.5 * (zr[k] - zr[h - k]);
            double wr = tw != null ? tw.cos(k) : wc[k], wi = tw != null ? tw.minusSin(k) : ws[k];
            outRe[k] = er + or * wr - oi * wi;
            outIm[k] = ei + or * wi + oi * wr;
        }
    }

    /** Real transforms of one power-of-two length, reusing their scratch space (not thread-safe). */
    static final class Real {
        final int n;
        private final int h;
        private final Plan half, full;
        private final double[] zr, zi;

        Real(int n) {
            if (!isPowerOfTwo(n) || n < 4) throw new IllegalArgumentException("power of two from 4 up");
            this.n = n;
            h = n / 2;
            half = plan(h);
            full = plan(n);
            zr = new double[h];
            zi = new double[h];
        }

        /** numpy.fft.rfft of {@code x[0 .. n)}. */
        void forward(double[] x, double[] outRe, double[] outIm) {
            for (int i = 0; i < h; i++) {
                zr[i] = x[2 * i];
                zi[i] = x[2 * i + 1];
            }
            radix2(zr, zi, false, half);
            unpack(zr, zi, h, full, outRe, outIm);
        }

        /**
         * numpy.fft.irfft of bins 0..n/2 to n samples. Like numpy, the imaginary parts of the
         * first and last bins are ignored.
         */
        void inverse(double[] re, double[] im, double[] out) {
            for (int k = 0; k < h; k++) {
                double ar = re[k], ai = k == 0 ? 0 : im[k];
                double br = re[h - k], bi = k == 0 ? 0 : -im[h - k];   // conj(X[h - k])
                double er = 0.5 * (ar + br), ei = 0.5 * (ai + bi);
                double dr = 0.5 * (ar - br), di = 0.5 * (ai - bi);
                double wr = full.cos(k), wi = -full.minusSin(k);
                double or = dr * wr - di * wi, oi = dr * wi + di * wr;   // the odd part, untwiddled
                zr[k] = er - oi;
                zi[k] = ei + or;
            }
            radix2(zr, zi, true, half);
            double s = 1.0 / h;
            for (int i = 0; i < h; i++) {
                out[2 * i] = zr[i] * s;
                out[2 * i + 1] = zi[i] * s;
            }
        }
    }
}
