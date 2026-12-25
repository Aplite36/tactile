package io.github.aplite36.tactile.core.haptics.grip;

import java.util.Map;

/**
 * One effect's converter settings, as in the {@code haptify} blocks of effects.json.
 *
 * @param strength   level in dB; 0 dB makes every effect equally strong
 * @param speed      semitones faster (+) or slower (-), timing and pitch together
 * @param sound      0..1, how much of the real sound
 * @param buzz       0..1, a hum at {@code tone} Hz that follows the sound's loudness
 * @param tone       the hum's pitch in Hz
 * @param follow     0..1, how far the hum's pitch moves with the sound's brightness (one octave at 1)
 * @param snap       0..1, a click at each onset
 * @param tighten    0..1, expands the loudness so tails die faster
 * @param release    ms, how fast the loudness follower lets go
 * @param length     ms, the longest it may last (15000 keeps the whole sound)
 * @param muffle     0..1, distance: duller, softer onsets, no clicks
 * @param lower      semitones to lower the notes without changing the timing (chimes)
 * @param autoLower  0 or 1: lower chimes, or bring down the highs of other sounds, when most of
 *                   the sound sits above what the grips get
 * @param highs      0..1, how much of the part above the stream's range is folded down as texture
 */
public record HaptifyParams(double strength, double speed, double sound, double buzz, double tone,
                            double follow, double snap, double tighten, double release, double length,
                            double muffle, double lower, double autoLower, double highs) {
    private static final HaptifyParams DEFAULTS =
            new HaptifyParams(0, 0, 1, 0, 200, 0.3, 0.15, 0.15, 60, 600, 0, 0, 0, 0.5);

    /** effects.json's {@code haptify_defaults}. */
    public static HaptifyParams defaults() {
        return DEFAULTS;
    }

    /**
     * Settings from a parsed {@code haptify} block (keys as in effects.json, such as
     * {@code auto_lower}); missing keys keep their defaults, unknown keys and non-numbers are ignored.
     */
    public static HaptifyParams fromMap(Map<String, ?> map) {
        HaptifyParams p = DEFAULTS;
        for (Map.Entry<String, ?> e : map.entrySet()) {
            if (!isKey(e.getKey())) continue;
            if (e.getValue() instanceof Number n) p = p.with(e.getKey(), n.doubleValue());
            else if (e.getValue() instanceof Boolean b) p = p.with(e.getKey(), b ? 1 : 0);
        }
        return p;
    }

    private static boolean isKey(String key) {
        return switch (key) {
            case "strength", "speed", "sound", "buzz", "tone", "follow", "snap", "tighten", "release",
                 "length", "muffle", "lower", "auto_lower", "highs" -> true;
            default -> false;
        };
    }

    /** A copy with one setting changed, by its effects.json key (for runtime inputs like muffle). */
    public HaptifyParams with(String key, double v) {
        return switch (key) {
            case "strength" -> new HaptifyParams(v, speed, sound, buzz, tone, follow, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "speed" -> new HaptifyParams(strength, v, sound, buzz, tone, follow, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "sound" -> new HaptifyParams(strength, speed, v, buzz, tone, follow, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "buzz" -> new HaptifyParams(strength, speed, sound, v, tone, follow, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "tone" -> new HaptifyParams(strength, speed, sound, buzz, v, follow, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "follow" -> new HaptifyParams(strength, speed, sound, buzz, tone, v, snap, tighten, release, length, muffle, lower, autoLower, highs);
            case "snap" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, v, tighten, release, length, muffle, lower, autoLower, highs);
            case "tighten" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, v, release, length, muffle, lower, autoLower, highs);
            case "release" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, v, length, muffle, lower, autoLower, highs);
            case "length" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, release, v, muffle, lower, autoLower, highs);
            case "muffle" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, release, length, v, lower, autoLower, highs);
            case "lower" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, release, length, muffle, v, autoLower, highs);
            case "auto_lower" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, release, length, muffle, lower, v, highs);
            case "highs" -> new HaptifyParams(strength, speed, sound, buzz, tone, follow, snap, tighten, release, length, muffle, lower, autoLower, v);
            default -> throw new IllegalArgumentException("unknown haptify setting " + key);
        };
    }
}
