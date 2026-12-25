package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.screen.TrackpadPointer;

/**
 * The right trackpad as a trackball: slide to turn the camera, flick and let go to keep turning,
 * slowing to a stop. Big turns are a flick; fine aim is a slow slide. A resting thumb is as still
 * here as it is on the menu cursor, which shares the same smoothing.
 */
public final class TrackballCamera {
    /** Degrees of turn for a slide across the whole pad, at speed 1. */
    static final double DEGREES_PER_PAD = 180;
    /** Below this many degrees a second a glide stops. */
    static final double STOP_DPS = 5;

    private final TrackpadPointer pad = new TrackpadPointer();
    private boolean touching;
    private long lastMs;
    private double velX, velY;
    private double pendingX, pendingY;

    /** One trackpad report (x and y 0..1, y up). Turns follow the thumb: up looks up. */
    public void sample(boolean touched, double x, double y, long nowMs, double speed) {
        double dt = Math.max(0.001, (nowMs - lastMs) / 1000.0);
        lastMs = nowMs;
        double[] slid = pad.travel(touched, x, y, nowMs);
        if (touched && !touching) velX = velY = 0;
        touching = touched;
        if (!touched) return;
        double dx = slid == null ? 0 : slid[0] * DEGREES_PER_PAD * speed;
        double dy = slid == null ? 0 : -slid[1] * DEGREES_PER_PAD * speed; // looking up is negative pitch
        pendingX += dx;
        pendingY += dy;
        // Velocity for the glide, smoothed over a few reports.
        velX = velX * 0.5 + (dx / dt) * 0.5;
        velY = velY * 0.5 + (dy / dt) * 0.5;
    }

    /**
     * Turn for this frame, {yaw, pitch} in degrees. {@code glide} is 0 (stop at once) to 1 (glide
     * a long way).
     */
    public double[] frame(double dt, double glide, double[] out) {
        out[0] = pendingX;
        out[1] = pendingY;
        pendingX = pendingY = 0;
        if (!touching && glide <= 0.01) velX = velY = 0;
        if (!touching && (velX != 0 || velY != 0)) {
            out[0] += velX * dt;
            out[1] += velY * dt;
            // Friction: glide 0 stops within a frame, glide 1 coasts for about a second.
            double friction = 2 + (1 - glide) * 40;
            double k = Math.exp(-friction * dt);
            velX *= k;
            velY *= k;
            if (Math.hypot(velX, velY) < STOP_DPS) velX = velY = 0;
        }
        return out;
    }

    /** Stops any glide, e.g. when a menu opens or the stick takes over. */
    public void reset() {
        pad.reset();
        touching = false;
        velX = velY = pendingX = pendingY = 0;
    }
}
