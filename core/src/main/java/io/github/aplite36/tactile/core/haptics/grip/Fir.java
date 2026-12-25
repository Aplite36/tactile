package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Windowed-sinc FIR design and polyphase resampling, as scipy.signal does them. */
final class Fir {
    private static final Map<Long, double[]> RESAMPLE_TAPS = new ConcurrentHashMap<>();

    private Fir() {
    }

    /** scipy.signal.kaiser_beta. */
    static double kaiserBeta(double atten) {
        if (atten > 50) return 0.1102 * (atten - 8.7);
        if (atten > 21) return 0.5842 * Math.pow(atten - 21, 0.4) + 0.07886 * (atten - 21);
        return 0;
    }

    /** scipy.signal.kaiserord: tap count for this attenuation (dB) and width (fraction of Nyquist). */
    static int kaiserTaps(double atten, double width) {
        return (int) Math.ceil((atten - 7.95) / 2.285 / (Math.PI * width) + 1);
    }

    /** Modified Bessel function of the first kind, order 0 (power series). */
    static double besselI0(double x) {
        double q = x * x / 4, term = 1, sum = 1;
        for (int k = 1; k < 500; k++) {
            term *= q / ((double) k * k);
            sum += term;
            if (term < sum * 1e-17) break;
        }
        return sum;
    }

    /** Symmetric Kaiser window (scipy.signal.windows.kaiser with sym=True). */
    static double[] kaiser(int n, double beta) {
        double[] w = new double[n];
        if (n == 1) {
            w[0] = 1;
            return w;
        }
        double alpha = (n - 1) / 2.0, den = besselI0(beta);
        for (int i = 0; i < n; i++) {
            double r = (i - alpha) / alpha;
            w[i] = besselI0(beta * Math.sqrt(Math.max(0, 1 - r * r))) / den;
        }
        return w;
    }

    /**
     * scipy.signal.firwin(n, cutoff, window=("kaiser", beta)) for a low-pass, with the cutoff as a
     * fraction of Nyquist, scaled to unity gain at DC.
     */
    static double[] firwinLowpass(int n, double cutoff, double beta) {
        double[] h = new double[n];
        double[] win = kaiser(n, beta);
        double alpha = 0.5 * (n - 1), sum = 0;
        for (int i = 0; i < n; i++) {
            double m = i - alpha;
            h[i] = cutoff * sinc(cutoff * m) * win[i];
            sum += h[i];
        }
        for (int i = 0; i < n; i++) h[i] /= sum;
        return h;
    }

    static double sinc(double x) {
        if (x == 0) return 1;
        double y = Math.PI * x;
        return Math.sin(y) / y;
    }

    /**
     * scipy.signal.minimum_phase(h, method="homomorphic"): half the length, about the square root
     * of the magnitude response, with the energy at the start.
     */
    static double[] minimumPhase(double[] h) {
        int nFft = 1 << (int) Math.ceil(Math.log(2.0 * (h.length - 1) / 0.01) / Math.log(2));
        double[] re = new double[nFft], im = new double[nFft];
        System.arraycopy(h, 0, re, 0, h.length);
        Fft.transform(re, im, false);
        double minPos = Double.POSITIVE_INFINITY;
        for (int i = 0; i < nFft; i++) {
            re[i] = Math.hypot(re[i], im[i]);
            im[i] = 0;
            if (re[i] > 0 && re[i] < minPos) minPos = re[i];
        }
        double eps = 1e-7 * minPos;
        for (int i = 0; i < nFft; i++) re[i] = 0.5 * Math.log(re[i] + eps);
        Fft.transform(re, im, true);
        int stop = nFft / 2;
        for (int i = 0; i < nFft; i++) {
            double w = i == 0 ? 1 : i < stop ? 2 : i == stop ? 1 + nFft % 2 : 0;
            re[i] *= w;
            im[i] = 0;                                 // the real part only, as scipy takes
        }
        Fft.transform(re, im, false);
        for (int i = 0; i < nFft; i++) {
            double mag = Math.exp(re[i]);
            double r = mag * Math.cos(im[i]);
            im[i] = mag * Math.sin(im[i]);
            re[i] = r;
        }
        Fft.transform(re, im, true);
        int nOut = h.length / 2 + h.length % 2;
        double[] out = new double[nOut];
        System.arraycopy(re, 0, out, 0, nOut);
        return out;
    }

    /**
     * scipy.signal.resample_poly(x, up, down, window=("kaiser", beta)) with zero padding: output
     * length ceil(n * up / down).
     */
    static double[] resamplePoly(double[] x, int up, int down, double beta) {
        int g = gcd(up, down);
        up /= g;
        down /= g;
        if (up == 1 && down == 1) return x.clone();
        int nIn = x.length;
        long nOutL = (long) nIn * up;
        int nOut = (int) (nOutL / down + (nOutL % down != 0 ? 1 : 0));
        int maxRate = Math.max(up, down);
        int halfLen = 10 * maxRate;
        final int u = up;
        double[] h = RESAMPLE_TAPS.computeIfAbsent(((long) up << 32) | down, key -> {
            double[] t = firwinLowpass(2 * halfLen + 1, 1.0 / maxRate, beta);
            for (int i = 0; i < t.length; i++) t[i] *= u;
            return t;
        });
        int nPrePad = down - halfLen % down;
        int nPreRemove = (halfLen + nPrePad) / down;
        // padded filter hp[j] = h[j - nPrePad]; y[k] = sum_q hp[k * down - q * up] x[q]
        int len = h.length;
        double[] out = new double[nOut];
        for (int i = 0; i < nOut; i++) {
            long m = (long) (i + nPreRemove) * down - nPrePad;   // index into h for q = 0
            // need 0 <= m - q * up < len
            long qLo = m - (len - 1) <= 0 ? 0 : (m - (len - 1) + up - 1) / up;
            long qHi = Math.min(nIn - 1, Math.floorDiv(m, up));
            double acc = 0;
            for (long q = qLo; q <= qHi; q++) acc += h[(int) (m - q * up)] * x[(int) q];
            out[i] = acc;
        }
        return out;
    }

    static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return a;
    }
}
