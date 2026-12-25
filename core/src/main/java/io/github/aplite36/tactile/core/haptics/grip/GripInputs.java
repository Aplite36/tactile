package io.github.aplite36.tactile.core.haptics.grip;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How each effect's runtime inputs change its sound, from tactile_effects.py's {@code apply}
 * functions. Effects that pick between sound events (which block, which mob) need nothing here:
 * the game already played the right one, so its file and pitch are used as they are.
 */
public final class GripInputs {
    private GripInputs() {
    }

    /**
     * What to change for one play. {@code over} replaces converter settings, {@code volume} and
     * {@code pitch} multiply the game's own.
     */
    public record Applied(Map<String, Object> over, double volume, double pitch) {
        static final Applied NONE = new Applied(Map.of(), 1, 1);
    }

    /**
     * @param effect   the effect id
     * @param runtime  runtime inputs from the game (fall height, pickup streak and so on)
     * @param settings the effect's settings from effects.json, for tuning values such as XP's "step"
     * @param haptify  the effect's converter settings, for values the inputs scale (the hum pitch)
     * @param pitch    the pitch the game played the sound at
     */
    public static Applied apply(String effect, Map<String, Double> runtime, Map<String, Object> settings,
                                Map<String, Object> haptify, double pitch) {
        switch (effect) {
            case "bow_draw" -> {
                double draw = get(runtime, "draw", 0.5);
                return new Applied(Map.of(), 0.35 + 0.65 * draw, Math.pow(2, 4 * draw / 12));
            }
            case "fall_damage" -> {
                double h = get(runtime, "height", 10);
                return new Applied(Map.of(), Math.min(1, 0.45 + (h - 3) / 20), 1);
            }
            case "thunder" -> {
                // In tenths, so the converted clip can be used again: no two strikes are equally far.
                double far = Math.round(get(runtime, "distance", 0.3) * 10) / 10.0;
                return new Applied(Map.of("muffle", far), 1 - 0.6 * far, 1);
            }
            case "elytra" -> {
                double v = get(runtime, "fly_speed", 0.6);
                return new Applied(Map.of(), 0.2 + 0.8 * Math.pow(v, 1.5), Math.pow(2, 2 * v / 12));
            }
            case "minecart" -> {
                return new Applied(Map.of(), 0.25 + 0.75 * get(runtime, "cart_speed", 0.7), 1);
            }
            case "xp" -> {
                // The reference multiplies by 0.9 as a stand-in for the game's pitch; the real pitch is used here.
                double step = number(settings.get("step"), 0.5);
                return new Applied(Map.of(), 1, Math.pow(2, get(runtime, "pickup", 0) * step / 12));
            }
            case "note_block" -> {
                // The game's pitch already carries the note: 2^((note-12)/12). The hum moves half as far.
                double tone = number(haptify.get("tone"), 200);
                Map<String, Object> over = new LinkedHashMap<>();
                over.put("tone", tone * Math.sqrt(Math.max(1e-3, pitch)));
                return new Applied(over, 1, 1);
            }
            default -> {
                return Applied.NONE;
            }
        }
    }

    /** Beats per minute at low health: 70 at four hearts, 120 at half a heart. */
    public static double heartbeatBpm(float health) {
        double t = Math.max(0, Math.min(1, (8 - health) / 7));
        return 70 + 50 * t;
    }

    private static double get(Map<String, Double> m, String key, double otherwise) {
        Double v = m.get(key);
        return v == null ? otherwise : v;
    }

    private static double number(Object o, double otherwise) {
        return o instanceof Number n ? n.doubleValue() : otherwise;
    }
}
