package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;

/**
 * Anything a binding can be attached to: every button, plus the two analog triggers
 * treated as buttons past a threshold.
 */
public enum Control {
    A(Button.A), B(Button.B), X(Button.X), Y(Button.Y),
    LB(Button.LB), RB(Button.RB), LT(null), RT(null),
    L3(Button.L3), R3(Button.R3),
    DPAD_UP(Button.DPAD_UP), DPAD_DOWN(Button.DPAD_DOWN), DPAD_LEFT(Button.DPAD_LEFT), DPAD_RIGHT(Button.DPAD_RIGHT),
    VIEW(Button.VIEW), MENU(Button.MENU), STEAM(Button.STEAM), QAM(Button.QAM),
    L4(Button.L4), L5(Button.L5), R4(Button.R4), R5(Button.R5),
    L_PAD_CLICK(Button.L_PAD_CLICK), R_PAD_CLICK(Button.R_PAD_CLICK);

    /** Null for the analog triggers. */
    public final Button button;

    Control(Button button) {
        this.button = button;
    }

    /** How much further a pressed trigger has to come back up to count as let go, as a share of its travel. */
    private static final float TRIGGER_SLACK = 0.05f;

    /** The press point for a trigger that is or isn't already pressed, so a finger resting on it doesn't flicker. */
    public static float pressPoint(float triggerThreshold, boolean pressed) {
        return pressed ? triggerThreshold - Math.min(TRIGGER_SLACK, triggerThreshold / 2) : triggerThreshold;
    }

    public boolean isDown(ControllerState s, float triggerThreshold) {
        return switch (this) {
            case LT -> s.leftTriggerValue() >= triggerThreshold;
            case RT -> s.rightTriggerValue() >= triggerThreshold;
            default -> s.pressed(button);
        };
    }
}
