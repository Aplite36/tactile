package io.github.aplite36.tactile.core.input;

/** Dead zones and response curves for a two-axis stick. */
public final class StickMath {
    /** Stick travel that counts as full, 0..1: the sticks don't quite reach 1 in every direction. */
    public static final float OUTER_ZONE = 0.95f;

    private StickMath() {
    }

    /**
     * Radial dead zone with rescaling, so output starts at 0 just past the dead zone and
     * reaches 1 at the outer zone. Direction is preserved. Writes into {@code out}.
     *
     * @param curve exponent applied to the magnitude: 1 linear, 2 quadratic
     */
    public static void shape(float x, float y, float deadZone, float outerZone, float curve, float[] out) {
        float mag = (float) Math.sqrt(x * x + y * y);
        if (mag <= deadZone || mag == 0) {
            out[0] = 0;
            out[1] = 0;
            return;
        }
        float t = Math.min(1f, (mag - deadZone) / (outerZone - deadZone));
        if (curve != 1f) t = (float) Math.pow(t, curve);
        out[0] = x / mag * t;
        out[1] = y / mag * t;
    }
}
