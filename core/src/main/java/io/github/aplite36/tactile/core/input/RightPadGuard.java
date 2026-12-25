package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;

/**
 * Keeps the right trackpad from acting by accident while the right stick is in use. One thumb works
 * both, so a touch on the pad while it's on the stick is the side of the hand brushing past.
 *
 * <ul>
 *   <li>A touch that starts with the thumb on the stick, or the stick tilted, is ignored until it lifts.</li>
 *   <li>Tilting the stick ends a swipe already under way. Only touching the stick doesn't: a
 *       knuckle can graze it mid-swipe.</li>
 * </ul>
 */
public final class RightPadGuard {
    private boolean touching, ignoring;

    /** Feeds the latest state. Safe to call with the same one twice. */
    public void update(ControllerState s, float stickDeadZone) {
        if (!s.pressed(Button.R_PAD_TOUCH) && !s.pressed(Button.R_PAD_CLICK)) {
            touching = ignoring = false;
            return;
        }
        boolean tilted = Math.hypot(s.rightStickX(), s.rightStickY()) > stickDeadZone;
        if (tilted || !touching && s.pressed(Button.R_STICK_TOUCH)) ignoring = true;
        touching = true;
    }

    /** Whether the pad's touch and press are to be ignored for now. */
    public boolean ignoring() {
        return ignoring;
    }

    public void reset() {
        touching = ignoring = false;
    }
}
