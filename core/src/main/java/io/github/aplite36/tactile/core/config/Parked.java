package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;

/**
 * Features that work but are set aside while the basics get polished: gyro aiming, flick stick and
 * the radial menu. While parked they do nothing and settings don't show them, but a config that has
 * them keeps its values. Each one comes back, or is deleted, when it has been tried on the controller.
 *
 * <p>For development, {@code -Dtactile.parked=true} brings them all back.
 */
public final class Parked {
    /** True to run and show the parked features. Tests switch it on to keep them covered. */
    public static volatile boolean on = Boolean.getBoolean("tactile.parked");

    private Parked() {
    }

    /** Whether an action belongs to a parked feature, so a button set to it does nothing for now. */
    public static boolean hides(String action) {
        if (on) return false;
        Action a = Action.builtin(action);
        return a == Action.RADIAL_MENU || a == Action.GYRO_TOGGLE || a == Action.GYRO_HOLD;
    }
}
