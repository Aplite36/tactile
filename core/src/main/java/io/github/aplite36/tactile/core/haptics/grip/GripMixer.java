package io.github.aplite36.tactile.core.haptics.grip;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mixes the grip clips that play at once, by priority. A port of {@code tactile_mix.PriorityMixer}.
 *
 * <ul>
 *   <li><b>Ducking:</b> while a voice of a tier plays, every lower tier is turned down by that
 *       tier's duck amount (the deepest one wins), easing down over the attack time and back
 *       up over the release time. The gain moves once per {@link #mix} call.</li>
 *   <li><b>Voice cap:</b> at most {@code maxVoices} at once. A new clip replaces the oldest
 *       voice of the lowest tier, unless every voice playing is of a higher tier than the new
 *       one, in which case the new one is skipped.</li>
 *   <li><b>Max same:</b> at most {@code maxSame} copies of one effect; a further start fades
 *       out the oldest copy.</li>
 *   <li><b>Cooldown:</b> the same effect won't start again sooner than its cooldown, timed on
 *       the mixer's own clock (samples mixed so far).</li>
 * </ul>
 * A voice that makes way fades out over {@code dropFadeMs} instead of stopping with a click.
 * The sum is clipped to +-0.98.
 *
 * <p>Two places differ from the Python on purpose: the voice cap replaces the oldest voice of
 * the lowest tier, as the README says (the Python's sort key picks the newest), and a clip
 * that ends while fading out ends there (the Python wraps it back to its start).
 *
 * <p>Thread safety: {@code start} and {@code stop} may be called from any thread (the game's)
 * while the stream thread calls {@link #mix}. One lock guards the voices; it is held only for
 * the few microseconds a start or a block of mixing takes. Panning is done before the lock.
 * Clip arrays are kept, not copied: don't change them after starting.
 */
public final class GripMixer {
    /** Effect priority, lowest first. */
    public enum Tier {
        AMBIENT, FREQUENT, NORMAL, IMPORTANT, DANGER;

        /** The tier named in effects.json ({@code "frequent"}...); unknown names are normal. */
        public static Tier of(String name) {
            if (name != null) {
                for (Tier t : values()) {
                    if (t.name().equalsIgnoreCase(name.trim())) return t;
                }
            }
            return NORMAL;
        }

        /** The name used in effects.json. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * The {@code mixing} block of effects.json. Defaults are the Python constants. Plain fields,
     * indexed by {@link Tier#ordinal()}.
     */
    public static final class Config {
        /**
         * The lighter level for each tier, in dB. Not applied by the mixer: it belongs to the
         * clip, applied when the sound is converted (step 8 of the converter).
         */
        public final double[] tierLevelDb = {-8.0, -5.0, 0.0, 0.0, 0.0};
        /** While a voice of a tier plays, lower tiers are turned down this much, in dB. */
        public final double[] duckDb = {0.0, -4.0, -6.0, -9.0, -12.0};
        public int maxVoices = 6;
        public int maxSame = 2;
        public double duckAttackMs = 10.0;
        public double duckReleaseMs = 250.0;
        /** How fast a voice that makes way for a new one fades out. Not in effects.json. */
        public double dropFadeMs = 15.0;

        /**
         * Reads the {@code mixing} block as any JSON library gives it (maps, numbers).
         * Missing keys keep their defaults. The tier order is fixed; {@code tiers} is ignored.
         */
        public static Config fromMixing(Map<String, ?> mixing) {
            Config c = new Config();
            if (mixing == null) return c;
            readTiers(mixing.get("tier_level_db"), c.tierLevelDb);
            readTiers(mixing.get("duck_db"), c.duckDb);
            c.maxVoices = Math.max(1, (int) number(mixing.get("max_voices"), c.maxVoices));
            c.maxSame = Math.max(1, (int) number(mixing.get("max_same_effect"), c.maxSame));
            c.duckAttackMs = number(mixing.get("duck_attack_ms"), c.duckAttackMs);
            c.duckReleaseMs = number(mixing.get("duck_release_ms"), c.duckReleaseMs);
            c.dropFadeMs = number(mixing.get("drop_fade_ms"), c.dropFadeMs);
            return c;
        }

        /** The tier's lighter level as a gain, for the converter. */
        public double tierGain(Tier t) {
            return OutputMath.undb(tierLevelDb[t.ordinal()]);
        }

        Config copy() {
            Config c = new Config();
            System.arraycopy(tierLevelDb, 0, c.tierLevelDb, 0, tierLevelDb.length);
            System.arraycopy(duckDb, 0, c.duckDb, 0, duckDb.length);
            c.maxVoices = maxVoices;
            c.maxSame = maxSame;
            c.duckAttackMs = duckAttackMs;
            c.duckReleaseMs = duckReleaseMs;
            c.dropFadeMs = dropFadeMs;
            return c;
        }

        private static void readTiers(Object o, double[] into) {
            if (!(o instanceof Map<?, ?> m)) return;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                for (Tier t : Tier.values()) {
                    if (t.key().equals(String.valueOf(e.getKey()))) into[t.ordinal()] = number(e.getValue(), into[t.ordinal()]);
                }
            }
        }

        private static double number(Object o, double fallback) {
            return o instanceof Number n ? n.doubleValue() : fallback;
        }
    }

    private static final class Voice {
        final float[] left, right;
        final String id;
        final Tier tier;
        final boolean loop;
        final double born;
        int pos;
        int fade = -1;    // samples of fade left, or -1 when not fading
        int fadeLen;

        Voice(float[] left, float[] right, String id, Tier tier, boolean loop, double born) {
            this.left = left;
            this.right = right;
            this.id = id;
            this.tier = tier;
            this.loop = loop;
            this.born = born;
        }

        int length() {
            return left.length;
        }
    }

    private static final double CLIP = 0.98;

    private final int rate;
    private final Config config;
    private final List<Voice> voices = new ArrayList<>();
    private final Map<String, Double> lastStart = new HashMap<>();
    private final double[] duck = new double[Tier.values().length];
    private final boolean[] playing = new boolean[Tier.values().length];
    private double[] accL = new double[0], accR = new double[0];
    private double t;
    private long dropped;

    public GripMixer(int rate) {
        this(rate, new Config());
    }

    public GripMixer(int rate, Config config) {
        this.rate = rate;
        this.config = config.copy();
        Arrays.fill(duck, 1.0);
    }

    public int rate() {
        return rate;
    }

    /**
     * Starts a stereo clip (already panned). Returns true if it plays; false if it's within its
     * cooldown, or everything playing matters more.
     */
    public boolean start(float[] left, float[] right, String effectId, Tier tier, double cooldownMs, boolean loop) {
        if (left.length != right.length) throw new IllegalArgumentException("left and right differ in length");
        if (left.length == 0) return false;
        Tier tr = tier == null ? Tier.NORMAL : tier;
        synchronized (this) {
            Double last = lastStart.get(effectId);
            if (cooldownMs > 0 && last != null && (t - last) * 1000 < cooldownMs) {
                dropped++;
                return false;
            }
            List<Voice> live = new ArrayList<>();
            for (Voice v : voices) if (v.fade < 0) live.add(v);
            int same = 0;
            Voice oldestSame = null;
            for (Voice v : live) {
                if (v.id.equals(effectId)) {
                    if (oldestSame == null) oldestSame = v;
                    same++;
                }
            }
            if (same >= config.maxSame) {
                drop(oldestSame);
                live.remove(oldestSame);
            }
            if (live.size() >= config.maxVoices) {
                Voice weakest = null;
                for (Voice v : live) {
                    if (weakest == null || v.tier.ordinal() < weakest.tier.ordinal()
                            || (v.tier == weakest.tier && v.born < weakest.born)) weakest = v;
                }
                if (weakest.tier.ordinal() > tr.ordinal()) {
                    dropped++;
                    return false;
                }
                drop(weakest);
            }
            voices.add(new Voice(left, right, effectId, tr, loop, t));
            lastStart.put(effectId, t);
            return true;
        }
    }

    /**
     * Starts a mono clip at pan {@code x}, from -1 (left) to 1 (right):
     * left = clip x min(1, 1 - x), right = clip x min(1, 1 + x).
     */
    public boolean startPanned(float[] mono, double x, String effectId, Tier tier, double cooldownMs, boolean loop) {
        double p = clamp(x);
        double gl = Math.min(1.0, 1.0 - p), gr = Math.min(1.0, 1.0 + p);
        float[] l = new float[mono.length], r = new float[mono.length];
        for (int i = 0; i < mono.length; i++) {
            l[i] = (float) (mono[i] * gl);
            r[i] = (float) (mono[i] * gr);
        }
        return start(l, r, effectId, tier, cooldownMs, loop);
    }

    /** Starts a mono clip whose pan moves evenly from {@code x0} to {@code x1} over the clip. */
    public boolean startMoving(float[] mono, double x0, double x1, String effectId, Tier tier, double cooldownMs,
                               boolean loop) {
        double a = clamp(x0), b = clamp(x1);
        int n = mono.length;
        double step = n > 1 ? (b - a) / (n - 1) : 0.0;
        float[] l = new float[n], r = new float[n];
        for (int i = 0; i < n; i++) {
            double p = (n > 1 && i == n - 1) ? b : i * step + a;
            l[i] = (float) (mono[i] * Math.min(1.0, 1.0 - p));
            r[i] = (float) (mono[i] * Math.min(1.0, 1.0 + p));
        }
        return start(l, r, effectId, tier, cooldownMs, loop);
    }

    /** Whether an effect is playing, and not fading out to make way for another. */
    public synchronized boolean playing(String effectId) {
        for (Voice v : voices) if (v.fade < 0 && v.id.equals(effectId)) return true;
        return false;
    }

    /** Stops every voice of one effect at once (a loop the game stopped, say). */
    public synchronized void stop(String effectId) {
        voices.removeIf(v -> v.id.equals(effectId));
    }

    /** Stops everything at once. */
    public synchronized void stopAll() {
        voices.clear();
    }

    /** Starts skipped by a cooldown or the voice cap, since this mixer was made. */
    public synchronized long dropped() {
        return dropped;
    }

    /** Voices playing, including ones fading out. */
    public synchronized int voiceCount() {
        return voices.size();
    }

    /**
     * Mixes the next {@code n} samples into {@code left} and {@code right} (overwritten).
     * Call once per packet, from one thread. Returns false if nothing was playing, so the
     * caller can send plain silence; the output is all zero then.
     */
    public boolean mix(float[] left, float[] right, int n) {
        if (accL.length < n) {
            accL = new double[n];
            accR = new double[n];
        }
        double[] ol = accL, or = accR;
        Arrays.fill(ol, 0, n, 0.0);
        Arrays.fill(or, 0, n, 0.0);
        boolean any;
        synchronized (this) {
            any = !voices.isEmpty();
            updateDucking(n);
            int kept = 0;
            for (int i = 0; i < voices.size(); i++) {
                Voice v = voices.get(i);
                if (v.fade >= 0 ? mixFading(v, ol, or, n) : mixPlaying(v, ol, or, n)) voices.set(kept++, v);
            }
            voices.subList(kept, voices.size()).clear();
            t += (double) n / rate;
        }
        for (int i = 0; i < n; i++) {
            left[i] = limit(ol[i]);
            right[i] = limit(or[i]);
        }
        return any;
    }

    /** Within what the grips can play. One sample that isn't a number would otherwise silence them until a restart. */
    private static float limit(double v) {
        return Double.isNaN(v) ? 0 : (float) Math.max(-CLIP, Math.min(CLIP, v));
    }

    private void updateDucking(int n) {
        boolean[] playing = this.playing;
        Arrays.fill(playing, false);
        for (Voice v : voices) playing[v.tier.ordinal()] = true;
        double dt = (double) n / rate;
        for (int r = 0; r < duck.length; r++) {
            double gDb = 0.0;
            for (int hi = r + 1; hi < duck.length; hi++) {
                if (playing[hi]) gDb = Math.min(gDb, config.duckDb[hi]);
            }
            double target = Math.pow(10, gDb / 20);
            double ms = target < duck[r] ? config.duckAttackMs : config.duckReleaseMs;
            double a = Math.exp(-dt * 1000 / ms);
            duck[r] = a * duck[r] + (1 - a) * target;
        }
    }

    /** A voice making way: plays out a short fade, then goes. Returns true to keep it. */
    private boolean mixFading(Voice v, double[] ol, double[] or, int n) {
        int len = v.length();
        int k = Math.min(n, Math.min(v.fade, v.loop ? n : len - v.pos));
        double g = duck[v.tier.ordinal()];
        if (k > 0) {
            for (int j = 0; j < k; j++) {
                double ramp = (double) (v.fade - j) / v.fadeLen;
                int idx = (v.pos + j) % len;
                ol[j] += v.left[idx] * ramp * g;
                or[j] += v.right[idx] * ramp * g;
            }
            v.fade -= k;
            v.pos = v.loop ? (v.pos + k) % len : v.pos + k;
        }
        return k > 0 && v.fade > 0 && (v.loop || v.pos < len);
    }

    private boolean mixPlaying(Voice v, double[] ol, double[] or, int n) {
        int len = v.length();
        double g = duck[v.tier.ordinal()];
        int got = 0, pos = v.pos;
        while (got < n) {
            int take = Math.min(n - got, len - pos);
            if (take <= 0) break;
            for (int j = 0; j < take; j++) {
                ol[got + j] += v.left[pos + j] * g;
                or[got + j] += v.right[pos + j] * g;
            }
            got += take;
            pos += take;
            if (pos >= len) {
                if (!v.loop) break;
                pos = 0;
            }
        }
        v.pos = pos;
        return v.loop || pos < len;
    }

    private void drop(Voice v) {
        v.fade = v.fadeLen = Math.max(1, (int) (config.dropFadeMs / 1000 * rate));
    }

    private static double clamp(double x) {
        return x < -1 ? -1 : Math.min(x, 1);
    }
}
