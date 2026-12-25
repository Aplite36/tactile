package io.github.aplite36.tactile.core.haptics.grip;

/**
 * Turns a game sound into a grip-motor clip: a port of the studio's {@code haptify()}. The sound
 * goes through the Grip Player's music chain (what felt good on the grips), with chimes lowered
 * and highs folded down first so the chain doesn't cut them, then optional hum, clicks and
 * tightening, a length cap, the high-note tamer and the same loudness for every effect.
 *
 * <p>The tier level (frequent -5 dB, ambient -8 dB) is not applied here: the reference applies it
 * after this, with the mixer.
 */
public final class GripConvert {
    /** Envelope frames, in output milliseconds. */
    private static final double FRAME_MS = 1.0;
    /** tonality() at or above this: auto-lowered as notes; below: highs brought down. */
    private static final double TONAL = 0.5;

    private GripConvert() {
    }

    /**
     * Convert one sound. Takes roughly 15 to 30 ms per second of 44.1 kHz sound once the JIT has
     * warmed up (several times that cold), so run it off the game thread and cache the result per
     * sound file and settings.
     *
     * @param mono   the decoded sound, channels averaged
     * @param fsIn   its sample rate
     * @param fsOut  the stream rate, 4000 or 8000
     * @param p      the effect's settings
     * @param volume linear gain applied after levelling (1 = the effect's own strength)
     * @param pitch  the game's pitch for this play (1 = as recorded); scales speed and pitch together
     * @return the clip at fsOut, within +-0.98, ready to pan
     */
    public static float[] haptify(float[] mono, int fsIn, int fsOut, HaptifyParams p, double volume, double pitch) {
        if (fsOut != 4000 && fsOut != 8000) throw new IllegalArgumentException("stream rate must be 4000 or 8000");
        if (!(pitch > 0) || fsIn <= 0) throw new IllegalArgumentException("pitch and fsIn must be positive");
        double[] x = new double[mono.length];
        double peakIn = 0;
        for (int i = 0; i < x.length; i++) {
            x[i] = mono[i];
            peakIn = Math.max(peakIn, Math.abs(x[i]));
        }
        double speed = Math.pow(2, p.speed() / 12) * pitch;
        double fsEff = fsIn * speed;                  // the sound played this much faster
        int nOut = (int) (x.length / fsEff * fsOut);
        if (x.length < 16 || peakIn < 1e-5 || nOut < 4) return new float[Math.max(1, nOut)];
        double muffle = Math.min(1.0, Math.max(0.0, p.muffle()));
        double lower = p.lower(), highs = p.highs();

        double[] power = null;                        // the whole sound's spectrum, while x is unchanged
        if (p.autoLower() >= 0.5) {                   // mostly above the grips: chimes get lowered as
            power = Spectral.powerSpectrum(x);        // notes, the rest gets its highs brought down
            double auto = Spectral.autoLower(power, x.length, fsIn);
            if (auto > 0) {
                if (Spectral.tonality(x, fsIn, 1000) >= TONAL) lower += auto;
                else highs = Math.max(highs, 1.0);
            }
        }
        if (lower > 0) {
            x = Spectral.lowerNotes(x, fsIn, lower);
            power = null;
        }
        if (highs > 0) {
            double top = MusicChain.topCutHz(fsOut) * (1 - 0.7 * muffle);
            // worked out on the sound as the game plays it (after speed), then slowed back
            double[] fold = Spectral.bringDownHighs(x, power, fsIn, top / speed, Spectral.FOLD_LO / speed,
                    Math.min(top, Spectral.FOLD_HI) / speed);
            double[] sum = new double[x.length];
            for (int i = 0; i < x.length; i++) sum[i] = x[i] + highs * fold[i];
            x = sum;
        }

        // ---- the real sound through the music chain, at the 100% loudness (peaks under 0.95)
        double[] chain = MusicChain.run(x, fsEff, fsOut, muffle);
        double[] real = new double[nOut];
        System.arraycopy(chain, 0, real, 0, Math.min(nOut, chain.length));
        double scale = Math.min(Levels.REFERENCE_RMS / Levels.loudRms(real, fsOut), 0.95 / (peak(real) + 1e-9));
        for (int i = 0; i < nOut; i++) real[i] *= scale;
        double top = peak(real) + 1e-9;

        // ---- envelopes on 1 ms frames (for buzz, snap and tighten)
        double hop = fsEff * FRAME_MS / 1000;
        double[] full = frameMax(Iir.sosfilt(new double[][] {Iir.highpass(40, fsEff, 0.7071)}, x), hop);
        double bf = Math.min(2000, fsEff * 0.4);
        double[] bright = frameMax(Iir.sosfilt(new double[][] {Iir.highpass(bf, fsEff, 0.7071),
                Iir.highpass(bf, fsEff, 0.7071)}, x), hop);
        double att = 1.0 + 30.0 * muffle;
        double[] env = follow(full, att, p.release());
        double[] envB = follow(bright, att, p.release());
        double[] fast = follow(full, 0.5, 5.0);
        double[] slow = follow(full, 15.0, 80.0);
        int nf = env.length;
        double fastMax = max(fast), envMax = max(env);
        double[] onset = new double[nf], envN = new double[nf], bRel = new double[nf];
        double sbw = 0, sw = 0;
        for (int i = 0; i < nf; i++) {
            onset[i] = Math.max(fast[i] - slow[i], 0) / (fastMax + 1e-9);
            envN[i] = env[i] / (envMax + 1e-9);
            double b = envB[i] / (env[i] + 1e-6), w = envN[i] * envN[i];
            bRel[i] = b;
            sbw += b * w;
            sw += w;
        }
        double mean = sbw / (sw + 1e-9), bMax = 0;
        for (int i = 0; i < nf; i++) {
            bRel[i] -= mean;
            bMax = Math.max(bMax, Math.abs(bRel[i]));
        }
        for (int i = 0; i < nf; i++) bRel[i] = Math.min(1, Math.max(-1, bRel[i] / (bMax + 1e-9)));
        double[] framesT = new double[nf], tOut = new double[nOut];
        for (int i = 0; i < nf; i++) framesT[i] = i * FRAME_MS / 1000;
        for (int i = 0; i < nOut; i++) tOut[i] = (double) i / fsOut;
        double[] envO = Arrays1d.interp(tOut, framesT, envN);
        double[] bO = Arrays1d.interp(tOut, framesT, bRel);
        double[] onO = Arrays1d.interp(tOut, framesT, onset);

        // ---- layers: the real sound, plus optional weight and clicks at the same peak level
        double[] y = new double[nOut];
        for (int i = 0; i < nOut; i++) y[i] = p.sound() * real[i];
        if (p.buzz() > 0) {
            double phase = 0;
            for (int i = 0; i < nOut; i++) {
                double f = Math.min(650, Math.max(90, p.tone() * Math.pow(2, p.follow() * bO[i])));
                phase += f;
                y[i] += p.buzz() * 0.8 * top * envO[i] * Math.sin(2 * Math.PI * phase / fsOut);
            }
        }
        if (p.snap() > 0 && muffle < 1) {
            double snapHz = Math.min(600.0, p.tone() * 1.6);
            for (int i = 0; i < nOut; i++) {
                y[i] += p.snap() * top * Math.pow(onO[i], 1.5) * Math.sin(2 * Math.PI * snapHz * tOut[i]) * (1 - muffle);
            }
        }
        if (p.tighten() > 0) {
            for (int i = 0; i < nOut; i++) y[i] *= Math.pow(envO[i], 1.5 * p.tighten());
        }

        // ---- length: drop the silent tail, cap, fade
        int lastAlive = -1;
        for (int i = nOut - 1; i >= 0; i--) {
            if (envO[i] > 0.01) {
                lastAlive = i;
                break;
            }
        }
        int natural = Math.min(nOut, lastAlive >= 0 ? lastAlive + 1 : nOut);
        int end = Math.min(natural, (int) (p.length() / 1000 * fsOut));
        int len = Math.max(end, 1);
        double[] clip = new double[len];
        System.arraycopy(y, 0, clip, 0, Math.min(len, nOut));
        // cut while still sounding: fade over a quarter of it (up to 80 ms), so it doesn't stop dead
        int fade = Math.min(len, end >= natural ? (int) (0.025 * fsOut) : (int) Math.min(0.08 * fsOut, 0.25 * len));
        if (fade > 1) {
            for (int i = 0; i < fade; i++) clip[len - fade + i] *= Arrays1d.linspace(1, 0, fade, i);
        }
        int a = Math.min(len, (int) (0.002 * fsOut));
        if (a > 1) {
            for (int i = 0; i < a; i++) clip[i] *= Arrays1d.linspace(0, 1, a, i);
        }

        // ---- the Grip Player's high-note tamer, then every effect to the same strength
        clip = Levels.tameHighs(clip, fsOut);
        clip = Levels.normalise(clip, fsOut);
        double gain = Math.pow(10, p.strength() / 20) * volume;
        float[] out = new float[len];
        for (int i = 0; i < len; i++) out[i] = (float) Levels.ceiling(clip[i] * gain);
        return out;
    }

    /** Peak of |x| in each frame of {@code hop} samples (hop may be fractional). */
    static double[] frameMax(double[] x, double hop) {
        int n = (int) (x.length / hop);
        if (n < 1) {
            double m = 0;
            for (double v : x) m = Math.max(m, Math.abs(v));
            return new double[] {m};
        }
        int[] edges = new int[n];
        for (int i = 0; i < n; i++) edges[i] = (int) Math.rint(i * hop);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            int from = edges[i], to = i + 1 < n ? edges[i + 1] : x.length;
            double m = Math.abs(x[from]);
            for (int j = from + 1; j < to; j++) m = Math.max(m, Math.abs(x[j]));
            out[i] = m;
        }
        return out;
    }

    /** Attack/release envelope follower over frames; times in frames. */
    static double[] follow(double[] frames, double attFrames, double relFrames) {
        double a = Math.exp(-1.0 / Math.max(attFrames, 1e-3));
        double r = Math.exp(-1.0 / Math.max(relFrames, 1e-3));
        double[] out = new double[frames.length];
        double e = 0;
        for (int i = 0; i < frames.length; i++) {
            double v = frames[i];
            e = v > e ? a * e + (1 - a) * v : r * e + (1 - r) * v;
            out[i] = e;
        }
        return out;
    }

    private static double peak(double[] x) {
        double m = 0;
        for (double v : x) m = Math.max(m, Math.abs(v));
        return m;
    }

    private static double max(double[] x) {
        double m = Double.NEGATIVE_INFINITY;
        for (double v : x) m = Math.max(m, v);
        return m;
    }
}
