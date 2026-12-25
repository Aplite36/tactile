package io.github.aplite36.tactile.core.input;

/**
 * Flick stick: push the right stick to its edge and the camera turns to face that way (up is
 * straight ahead, right is a quarter turn right, down turns around), quickly but not instantly.
 * Then, while the stick stays at the edge, rotating it around turns the camera with it, one
 * degree for one degree. Up and down aiming is left to the gyro.
 */
public final class FlickStick {
    /** Stick travel that starts a flick. */
    static final double START = 0.9;
    /** Below this the stick counts as released. */
    static final double RELEASE = 0.7;

    private boolean held;
    private double lastAngle;
    private double flickTarget;
    private double flickElapsed;
    private double flickDone;

    /** Degrees to turn this frame (positive is right). Stick Y is up-positive. */
    public double frame(double x, double y, double dt, int flickMs) {
        double mag = Math.hypot(x, y);
        double out = 0;
        if (!held && mag >= START) {
            held = true;
            out += flickTarget - flickDone; // finish any flick still playing out

            lastAngle = Math.toDegrees(Math.atan2(x, y));
            flickTarget = lastAngle;
            flickElapsed = 0;
            flickDone = 0;
        } else if (held && mag < RELEASE) {
            held = false;
        } else if (held) {
            double angle = Math.toDegrees(Math.atan2(x, y));
            out += wrap(angle - lastAngle);
            lastAngle = angle;
        }
        // The flick itself plays out over flickMs, easing out, whether or not the stick stays.
        if (flickDone != flickTarget) {
            flickElapsed += dt;
            double t = flickMs <= 0 ? 1 : Math.min(1, flickElapsed * 1000 / flickMs);
            double eased = 1 - (1 - t) * (1 - t);
            double want = flickTarget * eased;
            out += want - flickDone;
            flickDone = t >= 1 ? flickTarget : want;
        }
        return out;
    }

    public void reset() {
        held = false;
        flickTarget = flickDone = 0;
    }

    static double wrap(double d) {
        d %= 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
