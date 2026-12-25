package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;

/**
 * Notices the controller being put down: neither grip touched, no thumb on a stick, pad or
 * button, triggers and sticks at rest, and the gyro still, all for {@link #SETTLE_MS}. Any one
 * of those ends it at once, so a flaky grip sensor can't drop input while someone is playing.
 */
public final class SetDownDetector {
    static final long SETTLE_MS = 400;
    /** Below this rotation speed (degrees a second, on every axis) the controller counts as still. */
    static final float STILL_DPS = 4f;
    static final float STICK_REST = 0.2f;
    static final float TRIGGER_REST = 0.1f;

    private long quietSinceMs = -1;
    private boolean down;

    /** Returns true while the controller is put down. */
    public boolean update(ControllerState s, long nowMs) {
        // The service's own stand-in while no reports come: that says nothing about where the controller is.
        if (s == ControllerState.NEUTRAL) {
            if (!down) quietSinceMs = -1;
            return down;
        }
        boolean held = (s.buttons() & Button.KNOWN_BITS) != 0
                || Math.hypot(s.leftStickX(), s.leftStickY()) > STICK_REST
                || Math.hypot(s.rightStickX(), s.rightStickY()) > STICK_REST
                || s.leftTriggerValue() > TRIGGER_REST || s.rightTriggerValue() > TRIGGER_REST
                || Math.abs(s.gyroXDps()) > STILL_DPS || Math.abs(s.gyroYDps()) > STILL_DPS
                || Math.abs(s.gyroZDps()) > STILL_DPS;
        if (held) {
            quietSinceMs = -1;
            down = false;
        } else {
            if (quietSinceMs < 0) quietSinceMs = nowMs;
            down = nowMs - quietSinceMs >= SETTLE_MS;
        }
        return down;
    }

    public boolean isDown() {
        return down;
    }

    public void reset() {
        quietSinceMs = -1;
        down = false;
    }
}
