package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PadClickFeelTest {
    static ControllerState right(int bits, int pressure) {
        return new ControllerState(0, bits, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, pressure, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    final List<String> events = new ArrayList<>();
    final PadClickFeel feel = new PadClickFeel();
    final PadClickFeel.Sink sink = (e, r) -> events.add(e + (r ? "R" : "L"));
    static final int TOUCH = Button.R_PAD_TOUCH.bit, CLICK = Button.R_PAD_CLICK.bit;

    @Test
    void lightThenHardThenRelease() {
        feel.frame(right(TOUCH, 2000), 0.25f, sink);
        assertTrue(events.isEmpty(), "resting the thumb is silent");
        feel.frame(right(TOUCH, 10000), 0.25f, sink);
        assertEquals(List.of("LIGHTR"), events);
        feel.frame(right(TOUCH, 12000), 0.25f, sink);
        assertEquals(1, events.size(), "the soft tick plays once per press");
        feel.frame(right(TOUCH | CLICK, 30000), 0.25f, sink);
        feel.frame(right(TOUCH, 9000), 0.25f, sink);
        assertEquals(List.of("LIGHTR", "CLICKR", "RELEASER"), events);
        feel.frame(right(TOUCH, 1000), 0.25f, sink);
        feel.frame(right(TOUCH, 10000), 0.25f, sink);
        assertEquals("LIGHTR", events.get(3), "easing off lets it tick again");
    }

    @Test
    void aQuickHardPressStillTicksFirst() {
        feel.frame(right(TOUCH | CLICK, 30000), 0.25f, sink);
        assertEquals(List.of("LIGHTR", "CLICKR"), events);
    }
}
