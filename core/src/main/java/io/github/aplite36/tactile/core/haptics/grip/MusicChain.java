package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Grip Player's offline music chain for one sound: resample to 24 kHz, 10 Hz DC block, bass
 * clean-up, a Butterworth low-pass at the stream's top cut, then decimation to the stream rate
 * through a minimum-phase FIR. Arrays are rounded to float between steps, as the Python keeps
 * them in float32.
 */
final class MusicChain {
    static final int CHAIN_RATE = 24000;
    static final double BASS_CUT_HZ = 90, FEEL = 0.25;

    private static final Map<Integer, double[]> DECIMATE_TAPS = new ConcurrentHashMap<>();

    private MusicChain() {
    }

    /** Where the stream's highs roll off: 1250 Hz at 4 kHz, 2000 Hz at 8 kHz. */
    static double topCutHz(int fsOut) {
        return fsOut >= 8000 ? 0.25 * fsOut : 0.3125 * fsOut;
    }

    /** {@code x} played at {@code fsIn} Hz (any real rate) -> fsOut, at the chain's own level. */
    static double[] run(double[] x, double fsIn, int fsOut, double muffle) {
        int fsR = Math.max(1000, (int) Math.rint(fsIn / 100.0) * 100);   // polyphase-friendly rate
        float[] c = toFloat(resample(x, fsR));
        c = toFloat(Iir.sosfilt(new double[][] {Iir.highpass(10, CHAIN_RATE, 0.7071)}, c));
        c = bassCleanup(c);
        double top = topCutHz(fsOut) * (1 - 0.7 * muffle);
        c = toFloat(Iir.sosfilt(Iir.butterLowpass(4, top, CHAIN_RATE), c));
        return decimate(c, fsOut);
    }

    static double[] resample(double[] x, int inRate) {
        if (inRate == CHAIN_RATE) return x.clone();
        int g = Fir.gcd(CHAIN_RATE, inRate);
        return Fir.resamplePoly(x, CHAIN_RATE / g, inRate / g, 8.0);
    }

    /** 4th-order high-pass at 90 Hz, blended back by the feel (0.25). */
    static float[] bassCleanup(float[] x) {
        double[][] hp4 = {Iir.highpass(BASS_CUT_HZ, CHAIN_RATE, Iir.BUTTER4_Q1),
                Iir.highpass(BASS_CUT_HZ, CHAIN_RATE, Iir.BUTTER4_Q2)};
        float[] hp = toFloat(Iir.sosfilt(hp4, x));
        float[] out = new float[x.length];
        float feel = (float) FEEL;
        for (int i = 0; i < x.length; i++) out[i] = hp[i] + feel * (x[i] - hp[i]);
        return out;
    }

    /** The decimation filter for one stream rate: Kaiser low-pass 0.45..0.5 of it, made minimum phase. */
    static double[] decimationTaps(int fsOut) {
        return DECIMATE_TAPS.computeIfAbsent(fsOut, rate -> {
            double pass = 0.45 * rate, stop = 0.5 * rate, atten = 160;   // twice 80 dB: min-phase halves it
            double nyq = CHAIN_RATE / 2.0;
            double width = Math.max((stop - pass) / nyq, 1e-6);
            int taps = Fir.kaiserTaps(atten, width) | 1;
            double[] lin = Fir.firwinLowpass(taps, (pass + stop) / 2 / nyq, Fir.kaiserBeta(atten));
            return Fir.minimumPhase(lin);
        });
    }

    /** CHAIN_RATE -> fsOut (3x or 6x down): output k is the filter output at input k * M. */
    static double[] decimate(float[] x, int fsOut) {
        if (CHAIN_RATE % fsOut != 0) throw new IllegalArgumentException("unsupported stream rate " + fsOut);
        int m = CHAIN_RATE / fsOut;
        double[] taps = decimationTaps(fsOut);
        int n = x.length, nOut = (n + m - 1) / m;
        double[] out = new double[nOut];
        for (int k = 0; k < nOut; k++) {
            int i = k * m;
            int jMax = Math.min(taps.length - 1, i);
            double acc = 0;
            for (int j = 0; j <= jMax; j++) acc += taps[j] * x[i - j];
            out[k] = (float) acc;
        }
        return out;
    }

    static float[] toFloat(double[] x) {
        float[] f = new float[x.length];
        for (int i = 0; i < x.length; i++) f[i] = (float) x[i];
        return f;
    }
}
