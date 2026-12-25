package io.github.aplite36.tactile.core.haptics.grip;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static io.github.aplite36.tactile.core.haptics.grip.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/** Each DSP helper against numpy and scipy (values in grip/helpers.json). */
class GripDspTest {
    static final Map<String, Object> H = map(json("helpers.json"));
    static final double[] SIG = doubles(H.get("sig1000"));

    static void assertClose(double[] want, double[] got, double tol, String what) {
        assertEquals(want.length, got.length, what + " length");
        for (int i = 0; i < want.length; i++) {
            double t = tol * Math.max(1, Math.abs(want[i]));
            assertEquals(want[i], got[i], t, what + " [" + i + "]");
        }
    }

    @Test
    void radix2MatchesNumpy() {
        double[] re = Arrays.copyOf(SIG, 512), im = new double[512];
        Fft.transform(re, im, false);
        assertClose(doubles(H.get("fft512_re")), Arrays.copyOf(re, 40), 1e-10, "re");
        assertClose(doubles(H.get("fft512_im")), Arrays.copyOf(im, 40), 1e-10, "im");
    }

    @Test
    void rfftOfAnOddLengthMatchesNumpy() {
        double[] re = new double[500], im = new double[500];
        Fft.rfft(SIG, 999, re, im);
        assertClose(doubles(H.get("rfft999_re")), re, 1e-9, "re");
        assertClose(doubles(H.get("rfft999_im")), im, 1e-9, "im");
    }

    @Test
    void evenAndBluesteinLengthsInvert() {
        for (int n : new int[] {8, 512, 998, 1000, 6}) {
            double[] x = Arrays.copyOf(SIG, n);
            double[] re = new double[n / 2 + 1], im = new double[n / 2 + 1];
            Fft.rfft(x, n, re, im);
            // compare with a plain DFT
            for (int k = 0; k <= n / 2; k += Math.max(1, n / 16)) {
                double sr = 0, si = 0;
                for (int t = 0; t < n; t++) {
                    double a = -2 * Math.PI * ((long) k * t % n) / n;
                    sr += x[t] * Math.cos(a);
                    si += x[t] * Math.sin(a);
                }
                assertEquals(sr, re[k], 1e-9, "n " + n + " bin " + k);
                assertEquals(si, im[k], 1e-9, "n " + n + " bin " + k);
            }
            if (n % 2 == 0 && Fft.isPowerOfTwo(n)) {
                double[] back = new double[n];
                new Fft.Real(n).inverse(re, im, back);
                assertClose(x, back, 1e-12, "irfft " + n);
            }
        }
    }

    @Test
    void butterworthMatchesScipy() {
        for (String key : List.of("butter4_1250_24000", "butter4_875_24000")) {
            double f = key.contains("1250") ? 1250 : 875;
            double[][] sos = Iir.butterLowpass(4, f, 24000);
            List<Object> want = list(H.get(key));
            for (int s = 0; s < 2; s++) assertClose(doubles(want.get(s)), sos[s], 1e-12, key + " section " + s);
        }
    }

    @Test
    void sosfiltMatchesScipy() {
        List<Object> rows = list(H.get("sosfilt_sos"));
        double[][] sos = {doubles(rows.get(0)), doubles(rows.get(1))};
        assertArrayEquals(sos[0], Iir.highpass(40, 44100, 0.7071), 1e-15);
        assertArrayEquals(sos[1], Iir.lowpass(3000, 44100, 0.5412), 1e-15);
        assertClose(doubles(H.get("sosfilt_out")), Iir.sosfilt(sos, SIG), 1e-12, "sosfilt");
    }

    @Test
    void kaiserDesignMatchesScipy() {
        double[] ko = doubles(H.get("kaiserord_4000"));
        assertEquals((int) ko[0], Fir.kaiserTaps(160, 200 / 12000.0));
        assertEquals(ko[1], Fir.kaiserBeta(160), 1e-12);
        assertClose(doubles(H.get("firwin_31")), Fir.firwinLowpass(31, 0.3, 8.0), 1e-13, "firwin");
        assertEquals(1.0, Fir.besselI0(0));
        assertEquals(11.301921952136330, Fir.besselI0(4), 1e-12);
    }

    @Test
    void minimumPhaseDecimationFiltersMatchScipy() {
        assertClose(doubles(H.get("minphase_4000")), MusicChain.decimationTaps(4000), 1e-7, "4000");
        double[] t8 = MusicChain.decimationTaps(8000);
        assertEquals(((Number) H.get("minphase_8000_len")).intValue(), t8.length);
        assertClose(doubles(H.get("minphase_8000_head")), Arrays.copyOf(t8, 50), 1e-7, "8000");
    }

    @Test
    void resamplePolyMatchesScipy() {
        assertClose(doubles(H.get("resample_44100")), Fir.resamplePoly(Arrays.copyOf(SIG, 441), 80, 147, 8.0), 1e-12, "44100");
        assertClose(doubles(H.get("resample_46700")), Fir.resamplePoly(Arrays.copyOf(SIG, 467), 240, 467, 8.0), 1e-12, "46700");
    }

    @Test
    void runningFiltersMatchScipy() {
        assertClose(doubles(H.get("median21")), Arrays1d.medianFilter(Arrays.copyOf(SIG, 200), 21), 0, "median");
        assertClose(doubles(H.get("minfilt9")), Arrays1d.minimumFilter(Arrays.copyOf(SIG, 200), 9), 0, "minimum");
        assertClose(doubles(H.get("uniform600")), Arrays1d.uniformFilter(SIG, 600), 1e-12, "uniform 600");
        assertClose(doubles(H.get("uniform7")), Arrays1d.uniformFilter(Arrays.copyOf(SIG, 50), 7), 1e-12, "uniform 7");
        assertClose(doubles(H.get("hann8")), Arrays1d.hann(8), 1e-15, "hann");
    }

    @Test
    void interpClampsAndLinearlyFills() {
        double[] xp = {0, 1, 2}, fp = {0, 10, 30};
        assertArrayEquals(new double[] {0, 0, 5, 10, 20, 30, 30}, Arrays1d.interp(new double[] {-1, 0, 0.5, 1, 1.5, 2, 3}, xp, fp), 1e-12);
        assertEquals(20, Arrays1d.interp(1.5, xp, fp), 1e-12);
        assertEquals(1.0, Arrays1d.linspace(1, 0, 5, 0));
        assertEquals(0.25, Arrays1d.linspace(1, 0, 5, 3), 1e-15);
        assertEquals(0.0, Arrays1d.linspace(1, 0, 5, 4));
    }

    @Test
    void pcg64MatchesNumpyDefaultRng() {
        Pcg64 r = Pcg64.seeded12345();
        double[] want = doubles(H.get("pcg64_12345"));
        for (double w : want) assertEquals(w, r.nextDouble(), 0);
    }

    @Test
    void tonalityAndAutoLowerMatchTheReference() {
        double[] chime = GripConvertTest.widen(floats("chime44.in.bin"));
        double[] crunch = GripConvertTest.widen(floats("crunch44.in.bin"));
        assertEquals(((Number) H.get("tonality_chime44")).doubleValue(), Spectral.tonality(chime, 44100, 1000), 1e-6);
        assertEquals(((Number) H.get("tonality_crunch44")).doubleValue(), Spectral.tonality(crunch, 44100, 1000), 1e-6);
        assertEquals(((Number) H.get("auto_lower_chime44")).doubleValue(),
                Spectral.autoLower(Spectral.powerSpectrum(chime), chime.length, 44100));
    }

    @Test
    void stftFrameSizesFollowTheInputRate() {
        assertEquals(1024, Spectral.frameLength(0.023, 44100));
        assertEquals(1024, Spectral.frameLength(0.023, 48000));
        assertEquals(512, Spectral.frameLength(0.012, 44100));
        assertEquals(2048, Spectral.frameLength(0.046, 48000));
    }

    @Test
    void overlapAddUndoesTheStft() {
        double[] x = Arrays.copyOf(SIG, 1000);
        int n = 64, hop = 8, frames = Spectral.frameCount(x.length, n, hop);
        double[] win = Arrays1d.hann(n), frame = new double[n], re = new double[n / 2 + 1], im = new double[n / 2 + 1];
        Fft.Real fft = new Fft.Real(n);
        Spectral.OverlapAdd ola = new Spectral.OverlapAdd(n, hop, frames);
        for (int t = 0; t < frames; t++) {
            Spectral.windowedFrame(x, win, t, hop, frame);
            fft.forward(frame, re, im);
            ola.add(t, re, im);
        }
        assertClose(x, ola.result(x.length), 1e-12, "round trip");
        assertEquals(Spectral.stftPower(x, n, hop).length, frames);
    }

    @Test
    void lowerNotesMovesAToneDownAnOctave() {
        int fs = 44100;
        double[] x = new double[fs / 2];
        for (int i = 0; i < x.length; i++) x[i] = 0.5 * Math.sin(2 * Math.PI * 2000 * i / fs);
        double[] y = Spectral.lowerNotes(x, fs, 12);
        assertEquals(x.length, y.length);
        double[] p = Spectral.powerSpectrum(Arrays.copyOfRange(y, 4410, 4410 + 11025));
        int peak = 0;
        for (int k = 1; k < p.length; k++) if (p[k] > p[peak]) peak = k;
        assertEquals(1000, peak * (double) fs / 11025, 10);
    }
}
