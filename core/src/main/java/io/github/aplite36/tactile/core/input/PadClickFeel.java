package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;

/**
 * Makes the trackpads feel like they click, in two stages. Pressing lightly gives a soft tick and
 * does nothing else. Pressing all the way (the pad's click) gives a firm click, and that's the
 * press that counts as input. The soft tick always comes first, even on a quick hard press.
 * Letting go of a full press gives a faint release tick.
 */
public final class PadClickFeel {
    public enum Event { LIGHT, CLICK, RELEASE }

    public interface Sink {
        void play(Event event, boolean rightPad);
    }

    /** Pressure must fall to this share of the light point before the soft tick can play again. */
    static final float REARM = 0.6f;
    static final float PRESSURE_MAX = 32768f;

    private final boolean[] lightFired = new boolean[2];
    private final boolean[] clickWas = new boolean[2];

    /** @param lightPoint pressure, as a share of full, where the soft tick plays */
    public void frame(ControllerState s, float lightPoint, Sink sink) {
        pad(0, s.pressed(Button.L_PAD_TOUCH), s.leftPadPressure() / PRESSURE_MAX, s.pressed(Button.L_PAD_CLICK), lightPoint, sink);
        pad(1, s.pressed(Button.R_PAD_TOUCH), s.rightPadPressure() / PRESSURE_MAX, s.pressed(Button.R_PAD_CLICK), lightPoint, sink);
    }

    private void pad(int i, boolean touching, float pressure, boolean click, float lightPoint, Sink sink) {
        boolean right = i == 1;
        if (click && !clickWas[i]) {
            if (!lightFired[i]) sink.play(Event.LIGHT, right);
            lightFired[i] = true;
            sink.play(Event.CLICK, right);
        } else if (!click && clickWas[i]) {
            sink.play(Event.RELEASE, right);
        }
        clickWas[i] = click;
        if (click) return;
        if (!touching || pressure < lightPoint * REARM) {
            lightFired[i] = false;
        } else if (pressure >= lightPoint && !lightFired[i]) {
            lightFired[i] = true;
            sink.play(Event.LIGHT, right);
        }
    }

    public void reset() {
        lightFired[0] = lightFired[1] = false;
        clickWas[0] = clickWas[1] = false;
    }
}
