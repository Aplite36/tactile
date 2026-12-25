package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.ControllerState;

import java.util.EnumSet;
import java.util.Set;

/**
 * Remembers every press between two game ticks. The controller reports every 4 to 15 ms and the
 * game looks every 50, so a quick tap can be over before it looks.
 */
public final class PressLatch {
    private final Set<Control> down = EnumSet.noneOf(Control.class);
    private final Set<Control> pressed = EnumSet.noneOf(Control.class);

    /** Every report, from the controller's thread. */
    public synchronized void sample(ControllerState s, float triggerThreshold) {
        for (Control c : Control.values()) {
            if (!c.isDown(s, Control.pressPoint(triggerThreshold, down.contains(c)))) down.remove(c);
            else if (down.add(c)) pressed.add(c);
        }
    }

    /** The buttons pressed since the last call, whether or not they are still down. */
    public synchronized Set<Control> take() {
        Set<Control> out = EnumSet.copyOf(pressed);
        pressed.clear();
        return out;
    }
}
