package io.github.aplite36.tactile.core.screen;

/**
 * Turns right-trackpad samples into cursor movement, like a laptop trackpad.
 *
 * <ul>
 *   <li><b>Resting thumb:</b> nothing moves until the finger has travelled {@link #START_DISTANCE}
 *       from where it settled, and movement stops again after {@link #REST_MS} of stillness.</li>
 *   <li><b>Noise:</b> positions go through a one-euro filter, which smooths hard when slow and
 *       hardly at all when fast, so small aim is steady and big swipes don't lag.</li>
 *   <li><b>Acceleration:</b> slow movement crosses less of the screen per pad width than fast
 *       movement, so you can both aim at one slot and cross the screen in one swipe.</li>
 *   <li><b>Touch-down:</b> the first samples after landing are dropped; they often jump.</li>
 * </ul>
 * Positions are in pad widths (0..1 across the pad). Only new controller samples are fed in, so
 * the speed estimate doesn't depend on the frame rate.
 */
public final class TrackpadPointer {
    /** Pad widths the finger must travel from rest before the cursor moves. */
    static final double START_DISTANCE = 0.012;
    /** Below this speed (pad widths a second) for this long, the pointer goes back to rest. */
    static final double REST_SPEED = 0.05;
    static final long REST_MS = 150;
    /** Samples dropped after the finger lands. */
    static final int LANDING_SAMPLES = 2;
    /** Screen widths per pad width at slow and fast speeds, before the player's speed setting. */
    static final double GAIN_SLOW = 0.35;
    static final double GAIN_FAST = 1.4;
    /** Speeds (pad widths a second) where acceleration starts and is full. */
    static final double SPEED_SLOW = 0.3;
    static final double SPEED_FAST = 2.5;
    /** One-euro filter: minimum cutoff (Hz) and how fast the cutoff rises with speed. */
    static final double MIN_CUTOFF = 1.5;
    static final double BETA = 6.0;
    static final double D_CUTOFF = 2.0;

    private boolean touching;
    private int landing;
    private boolean moving;
    private double fx, fy, dx, dy;
    private double anchorX, anchorY;
    private double speed;
    private long lastMs, stillSinceMs;

    /** Clears all state, e.g. when a screen opens. */
    public void reset() {
        touching = false;
        moving = false;
    }

    /**
     * Feeds one new sample. Returns the cursor movement in screen widths (x right, y down), or
     * null when the cursor shouldn't move.
     *
     * @param x,y pad position in pad widths, y up-positive
     */
    public double[] sample(boolean touched, double x, double y, long nowMs) {
        double[] slid = travel(touched, x, y, nowMs);
        if (slid == null) return null;
        double g = gain(speed);
        return new double[]{slid[0] * g, -slid[1] * g};
    }

    /**
     * How far the thumb slid since the last sample, in pad widths (x right, y up), smoothed, or
     * null while it rests or has just landed. Without the cursor's acceleration.
     */
    public double[] travel(boolean touched, double x, double y, long nowMs) {
        if (!touched) {
            touching = false;
            moving = false;
            return null;
        }
        if (!touching) {
            touching = true;
            landing = LANDING_SAMPLES;
            moving = false;
            return null;
        }
        if (landing > 0) {
            if (--landing == 0) {
                fx = anchorX = x;
                fy = anchorY = y;
                dx = dy = 0;
                speed = 0;
                lastMs = stillSinceMs = nowMs;
            }
            return null;
        }
        double dt = Math.max(0.001, (nowMs - lastMs) / 1000.0);
        lastMs = nowMs;
        double px = fx, py = fy;
        filter(x, y, dt);
        double mx = fx - px, my = fy - py;
        speed = Math.hypot(mx, my) / dt;

        if (!moving) {
            if (Math.hypot(fx - anchorX, fy - anchorY) < START_DISTANCE) return null;
            moving = true;
            stillSinceMs = nowMs;
        } else if (speed < REST_SPEED) {
            if (nowMs - stillSinceMs >= REST_MS) {
                moving = false;
                anchorX = fx;
                anchorY = fy;
                return null;
            }
        } else {
            stillSinceMs = nowMs;
        }
        return new double[]{mx, my};
    }

    /** Screen widths per pad width at a speed: slow below SPEED_SLOW, fast above SPEED_FAST, smooth between. */
    static double gain(double speed) {
        double t = (speed - SPEED_SLOW) / (SPEED_FAST - SPEED_SLOW);
        t = Math.max(0, Math.min(1, t));
        t = t * t * (3 - 2 * t);
        return GAIN_SLOW + (GAIN_FAST - GAIN_SLOW) * t;
    }

    private void filter(double x, double y, double dt) {
        double ad = alpha(D_CUTOFF, dt);
        dx = lerp(dx, (x - fx) / dt, ad);
        dy = lerp(dy, (y - fy) / dt, ad);
        double cutoff = MIN_CUTOFF + BETA * Math.hypot(dx, dy);
        double a = alpha(cutoff, dt);
        fx = lerp(fx, x, a);
        fy = lerp(fy, y, a);
    }

    private static double alpha(double cutoff, double dt) {
        double tau = 1 / (2 * Math.PI * cutoff);
        return 1 / (1 + tau / dt);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
