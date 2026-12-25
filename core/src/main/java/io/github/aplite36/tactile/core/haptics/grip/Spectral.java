package io.github.aplite36.tactile.core.haptics.grip;

import java.util.ArrayList;
import java.util.List;

/**
 * The converter's spectral steps, all at the input rate: lowering chimes as notes, measuring how
 * tonal a sound is, folding the highs down, and the auto-lower decision.
 */
final class Spectral {
    static final double FOLD_LO = 200, FOLD_HI = 900;
    static final double AUTO_CENTRE = 550;
    private static final double TWO_PI = 2 * Math.PI;

    private Spectral() {
    }

    /** Power of two nearest {@code seconds * fs} (in log terms): the STFT frame length. */
    static int frameLength(double seconds, double fs) {
        return 1 << (int) Math.rint(Math.log(seconds * fs) / Math.log(2));
    }

    /** STFT frame count: frames start at -n/2 (centred) and the end is padded by n + hop. */
    static int frameCount(int length, int n, int hop) {
        return 1 + (length + n / 2 + n + hop - n) / hop;
    }

    /** Copies Hann-windowed frame {@code t} of {@code x} into {@code frame}. */
    static void windowedFrame(double[] x, double[] win, int t, int hop, double[] frame) {
        int n = frame.length, start = t * hop - n / 2;
        for (int i = 0; i < n; i++) {
            int j = start + i;
            frame[i] = j >= 0 && j < x.length ? x[j] * win[i] : 0;
        }
    }

    /** |X|^2 of each STFT frame (Hann window, frames x bins). */
    static double[][] stftPower(double[] x, int n, int hop) {
        double[] win = Arrays1d.hann(n);
        int m = frameCount(x.length, n, hop), bins = n / 2 + 1;
        Fft.Real fft = new Fft.Real(n);
        double[][] p = new double[m][bins];
        double[] frame = new double[n], re = new double[bins], im = new double[bins];
        for (int t = 0; t < m; t++) {
            windowedFrame(x, win, t, hop, frame);
            fft.forward(frame, re, im);
            for (int k = 0; k < bins; k++) p[t][k] = re[k] * re[k] + im[k] * im[k];
        }
        return p;
    }

    /** Overlap-add of inverse STFT frames, normalised by the summed squared window. */
    static final class OverlapAdd {
        private final int n, hop;
        private final double[] win, out, norm, frame;
        private final Fft.Real fft;

        OverlapAdd(int n, int hop, int frames) {
            this.n = n;
            this.hop = hop;
            win = Arrays1d.hann(n);
            out = new double[hop * (frames - 1) + n];
            norm = new double[out.length];
            frame = new double[n];
            fft = new Fft.Real(n);
        }

        void add(int t, double[] re, double[] im) {
            fft.inverse(re, im, frame);
            int o = t * hop;
            for (int i = 0; i < n; i++) {
                out[o + i] += frame[i] * win[i];
                norm[o + i] += win[i] * win[i];
            }
        }

        /** The signal, {@code length} samples from the first frame's centre. */
        double[] result(int length) {
            double[] y = new double[length];
            for (int i = 0; i < length; i++) {
                int j = n / 2 + i;
                y[i] = j < out.length ? out[j] / Math.max(norm[j], 1e-6) : 0;
            }
            return y;
        }
    }

    /** |rfft(x)|^2 of the whole signal, at its exact length. */
    static double[] powerSpectrum(double[] x) {
        int n = x.length, bins = n / 2 + 1;
        double[] re = new double[bins], im = new double[bins];
        Fft.rfft(x, n, re, im);
        double[] p = new double[bins];
        for (int k = 0; k < bins; k++) p[k] = re[k] * re[k] + im[k] * im[k];
        return p;
    }

    /** numpy.fft.rfftfreq(n, 1 / fs) step. */
    private static double binStep(int n, double fs) {
        return 1.0 / (n * (1.0 / fs));
    }

    /**
     * Semitones to lower a sound that mostly sits above what the grips get: 0 unless over 60% of
     * its energy is above 1250 Hz, else 12 log2(centroid / 550 Hz), at most 42.
     */
    static double autoLower(double[] power, int n, double fs) {
        double step = binStep(n, fs);
        double tot = 0, above = 0, moment = 0;
        for (int k = 0; k < power.length; k++) {
            double f = k * step;
            tot += power[k];
            if (f > 1250) above += power[k];
            moment += f * power[k];
        }
        tot += 1e-12;
        if (above / tot < 0.6) return 0;
        double c = moment / tot;
        return Math.min(42, Math.max(0, Math.rint(12 * Math.log(c / AUTO_CENTRE) / Math.log(2))));
    }

    /**
     * 0..1: how much of the sound above {@code lo} Hz, in its loud frames, sits in sharp peaks at
     * least 10 dB over the spectrum around them. Chimes score near 1, crunch and hiss near 0.
     */
    static double tonality(double[] x, double fs, double lo) {
        int n = frameLength(0.046, fs);
        double[][] p = stftPower(x, n, n / 4);
        int bins = n / 2 + 1, cut = (int) (lo / (fs / n));
        int frames = p.length;
        double[] e = new double[frames];
        double eMax = 0;
        for (int t = 0; t < frames; t++) {
            double sum = 0;
            for (int k = 0; k < bins; k++) {
                if (k < cut) p[t][k] = 0;
                sum += p[t][k];
            }
            e[t] = sum;
            eMax = Math.max(eMax, sum);
        }
        if (eMax <= 0) return 0;
        double total = 0;
        int count = 0;
        boolean[] pk = new boolean[bins];
        for (int t = 0; t < frames; t++) {
            if (!(e[t] > 0.1 * eMax)) continue;
            double[] row = p[t];
            double[] med = Arrays1d.medianFilter(row, 21);
            for (int k = 0; k < bins; k++) pk[k] = row[k] > 10 * med[k];
            double inPeaks = 0, all = 0;
            for (int k = 0; k < bins; k++) {
                boolean near = pk[k] || pk[(k - 1 + bins) % bins] || pk[(k + 1) % bins];
                if (near) inPeaks += row[k];
                all += row[k];
            }
            total += inPeaks / (all + 1e-12);
            count++;
        }
        return count == 0 ? 0 : total / count;
    }

    /**
     * Lower the pitch by {@code semitones} without changing the timing: the 16 strongest peaks of
     * each STFT frame (23 ms Hann, 1/8 hop), linked frame to frame into partials (nearest within
     * 4%), replayed by an oscillator bank at the lowered frequencies with the same amplitudes.
     */
    static double[] lowerNotes(double[] x, double fs, double semitones) {
        if (semitones <= 0) return x;
        final int maxPartials = 16;
        double r = Math.pow(2, -semitones / 12);
        int n = frameLength(0.023, fs);
        int hop = n / 8;
        double[][] mag = stftPower(x, n, hop);
        int frames = mag.length, bins = n / 2 + 1;
        double magMax = 0;
        for (double[] row : mag) {
            for (int k = 0; k < bins; k++) {
                row[k] = Math.sqrt(row[k]);
                if (row[k] > magMax) magMax = row[k];
            }
        }
        double winSum = 0;
        for (double w : Arrays1d.hann(n)) winSum += w;
        double ampK = 2.0 / winSum;
        double floor = magMax * Math.pow(10, -60 / 20.0);
        double binHz = fs / n;
        double[] out = new double[hop * frames + n];
        List<Partial> tracks = new ArrayList<>(), next = new ArrayList<>();
        int[] top = new int[maxPartials];
        List<double[]> peaks = new ArrayList<>();
        for (int t = 0; t < frames; t++) {
            double[] m = mag[t];
            double rowMax = 0;
            for (double v : m) rowMax = Math.max(rowMax, v);
            double thr = Math.max(floor, rowMax * Math.pow(10, -40 / 20.0));
            // the strongest local peaks, strongest first (kept sorted by insertion)
            int count = 0;
            for (int k = 1; k < bins - 1; k++) {
                double v = m[k];
                if (!(v > m[k - 1] && v >= m[k + 1] && v > thr)) continue;
                if (count == maxPartials && v <= m[top[count - 1]]) continue;
                int i = count < maxPartials ? count++ : count - 1;
                while (i > 0 && m[top[i - 1]] < v) {
                    top[i] = top[i - 1];
                    i--;
                }
                top[i] = k;
            }
            peaks.clear();
            for (int i = 0; i < count; i++) {
                int k = top[i];                                // parabolic interpolation, log magnitude
                double a = Math.log(m[k - 1] + 1e-12), b = Math.log(m[k] + 1e-12), c = Math.log(m[k + 1] + 1e-12);
                double d = 0.5 * (a - c) / (a - 2 * b + c + 1e-12);
                double f = (k + d) * binHz * r;
                if (40 < f && f < 0.45 * fs) peaks.add(new double[] {f, Math.exp(b - 0.25 * (a - c) * d) * ampK});
            }
            peaks.sort((p, q) -> Double.compare(q[1], p[1]));   // stable, loudest first
            next.clear();
            boolean[] used = new boolean[tracks.size()];
            for (double[] peak : peaks) {
                double f = peak[0], a = peak[1];
                int best = -1;
                double bd = 0;
                for (int i = 0; i < tracks.size(); i++) {
                    if (used[i]) continue;
                    double dd = Math.abs(tracks.get(i).f - f);
                    if (dd < Math.max(0.04 * f, 25 * r) && (best < 0 || dd < bd)) {
                        best = i;
                        bd = dd;
                    }
                }
                if (best < 0) {
                    next.add(new Partial(f, f, 0, a, 0));
                } else {
                    used[best] = true;
                    Partial tr = tracks.get(best);
                    next.add(new Partial(tr.f, f, tr.a, a, tr.ph));
                }
            }
            for (int i = 0; i < tracks.size(); i++) {      // partials that ended fade out over one step
                Partial tr = tracks.get(i);
                if (!used[i] && tr.a > 0) next.add(new Partial(tr.f, tr.f, tr.a, 0, tr.ph));
            }
            for (Partial q : next) synth(out, t * hop, hop, fs, q);
            tracks.clear();
            for (Partial q : next) if (q.a > 0) tracks.add(q);
        }
        double[] y = new double[x.length];
        int from = n / 2;
        for (int i = 0; i < y.length; i++) y[i] = from + i < out.length ? out[from + i] : 0;
        return y;
    }

    /**
     * Adds one partial's step to {@code out}, its frequency and amplitude moving linearly, and
     * leaves its phase at the end of the step in {@code q.ph}.
     */
    private static void synth(double[] out, int o, int hop, double fs, Partial q) {
        // phase increment at sample i: 2 pi (f0 + (f1 - f0) i / hop) / fs, run as a rotating phasor
        double d0 = TWO_PI * q.f0 / fs;
        double dd = TWO_PI * (q.f - q.f0) / hop / fs;
        double first = q.ph + d0;
        double zr = Math.cos(first), zi = Math.sin(first);
        double rr = Math.cos(d0 + dd), ri = Math.sin(d0 + dd);
        double sr = Math.cos(dd), si = Math.sin(dd);
        double a0 = q.a0, da = (q.a - q.a0) / hop;
        for (int i = 0; i < hop; i++) {
            out[o + i] += (a0 + da * i) * zi;
            double nr = zr * rr - zi * ri;
            zi = zr * ri + zi * rr;
            zr = nr;
            double tr = rr * sr - ri * si;
            ri = rr * si + ri * sr;
            rr = tr;
        }
        double ph = q.ph + hop * d0 + dd * hop * (hop - 1) / 2.0;
        ph %= TWO_PI;
        q.ph = ph < 0 ? ph + TWO_PI : ph;
    }

    /** One partial over one STFT step: from (f0, a0) to (f, a), starting at phase ph. */
    private static final class Partial {
        final double f0, f, a0, a;
        double ph;

        Partial(double f0, double f, double a0, double a, double ph) {
            this.f0 = f0;
            this.f = f;
            this.a0 = a0;
            this.a = a;
            this.ph = ph;
        }
    }

    /**
     * The part of the sound above {@code top} Hz folded down into lo..to: each moment (12 ms Hann,
     * 1/8 hop), the energy of each slice of top..12 kHz is played in the matching slice of lo..to
     * (log to log), with random phase, then scaled to the energy of the band it came from.
     * {@code power} is {@link #powerSpectrum} of x if already known, else null. Returns the
     * folded part only, same length, at fs.
     */
    static double[] bringDownHighs(double[] x, double[] power, double fs, double top, double lo, double to) {
        double hi = Math.min(12000.0, 0.48 * fs);
        double split = top;
        if (hi <= split * 1.2) return new double[x.length];
        int n = frameLength(0.012, fs);
        int hop = n / 8;
        int bins = n / 2 + 1;
        double[] f = new double[bins];
        for (int k = 0; k < bins; k++) f[k] = k * fs / n;
        double[] edges = new double[bins + 1];
        for (int k = 0; k <= bins; k++) edges[k] = k * fs / n - fs / (2 * n);
        int tLo = -1, tHi = -1;
        for (int k = 0; k < bins; k++) {
            if (f[k] >= lo && f[k] < to) {
                if (tLo < 0) tLo = k;
                tHi = k;
            }
        }
        if (tLo < 0) return new double[x.length];
        int nt = tHi - tLo + 1;
        double half = fs / (2 * n);
        double[] srcA = new double[nt], srcB = new double[nt];
        double span = Math.log(to / lo);
        for (int i = 0; i < nt; i++) {
            srcA[i] = foldSource(f[tLo + i] - half, lo, to, split, hi, span);
            srcB[i] = foldSource(f[tLo + i] + half, lo, to, split, hi, span);
        }
        double[] win = Arrays1d.hann(n);
        int frames = frameCount(x.length, n, hop);
        Fft.Real fft = new Fft.Real(n);
        OverlapAdd ola = new OverlapAdd(n, hop, frames);
        double[] frame = new double[n], re = new double[bins], im = new double[bins], cum = new double[bins + 1];
        double[] yr = new double[bins], yi = new double[bins];
        Pcg64 rng = Pcg64.seeded12345();          // fixed: the same sound always folds the same way
        for (int t = 0; t < frames; t++) {
            windowedFrame(x, win, t, hop, frame);
            fft.forward(frame, re, im);
            for (int k = 0; k < bins; k++) cum[k + 1] = cum[k] + (re[k] * re[k] + im[k] * im[k]);
            for (int i = 0; i < nt; i++) {
                double e = Arrays1d.interp(srcB[i], edges, cum) - Arrays1d.interp(srcA[i], edges, cum);
                double amp = Math.sqrt(Math.max(e, 0));
                double ang = TWO_PI * rng.nextDouble();
                yr[tLo + i] = amp * Math.cos(ang);
                yi[tLo + i] = amp * Math.sin(ang);
            }
            ola.add(t, yr, yi);
        }
        double[] y = ola.result(x.length);
        // random-phase frames partly cancel where they overlap: set the energy back to that of the
        // band that was folded down (Parseval on the whole signal)
        if (power == null) power = powerSpectrum(x);
        double step = binStep(x.length, fs);
        double band = 0;
        for (int k = 0; k < power.length; k++) {
            double fr = k * step;
            if (fr >= split && fr < hi) band += power[k];
        }
        double want = 2 * band / ((double) x.length * x.length);
        double have = 0;
        for (double v : y) have += v * v;
        have = have / y.length + 1e-20;
        double g = Math.sqrt(want / have);
        for (int i = 0; i < y.length; i++) y[i] *= g;
        return y;
    }

    /** lo..to -> split..hi, log to log. */
    private static double foldSource(double fr, double lo, double to, double split, double hi, double span) {
        fr = Math.min(Math.max(fr, lo), to);
        return split * Math.pow(hi / split, Math.log(fr / lo) / span);
    }
}
