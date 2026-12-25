package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.github.aplite36.tactile.core.input.InputTest.buttons;
import static io.github.aplite36.tactile.core.input.InputTest.state;
import static org.junit.jupiter.api.Assertions.*;

class PressLatchTest {
    @Test
    void aTapBetweenTicksIsKeptOnce() {
        PressLatch latch = new PressLatch();
        latch.sample(buttons(Button.B), 0.35f);
        latch.sample(buttons(), 0.35f);
        latch.sample(state(0, 0, 0, 0, 0, 0, 32767), 0.35f);
        assertEquals(Set.of(Control.B, Control.RT), latch.take());
        assertTrue(latch.take().isEmpty());
        latch.sample(state(0, 0, 0, 0, 0, 0, 32767), 0.35f);
        assertTrue(latch.take().isEmpty(), "still held isn't pressed again");
    }

    @Test
    void aTriggerShakingAtItsPressPointIsOnePress() {
        PressLatch latch = new PressLatch();
        latch.sample(state(0, 0, 0, 0, 0, 0, 11600), 0.35f);
        assertEquals(Set.of(Control.RT), latch.take());
        latch.sample(state(0, 0, 0, 0, 0, 0, 11300), 0.35f);
        latch.sample(state(0, 0, 0, 0, 0, 0, 11600), 0.35f);
        assertTrue(latch.take().isEmpty());
    }

    @Test
    void aTapActsForOneTick() {
        InputTest.FakeGame g = new InputTest.FakeGame();
        GameplayController gc = new GameplayController(g, new TactileConfig());
        gc.tick(buttons(Button.L_GRIP), 0, Set.of(Control.B, Control.RT));
        assertEquals(List.of(Action.DROP), g.presses);
        assertTrue(g.held.contains(Action.ATTACK));
        gc.tick(buttons(Button.L_GRIP), 50, Set.of());
        assertEquals(List.of(Action.DROP), g.presses);
        assertTrue(g.held.isEmpty());
    }

    @Test
    void aTapThatClosedAMenuDoesNothingInTheGame() {
        InputTest.FakeGame g = new InputTest.FakeGame();
        GameplayController gc = new GameplayController(g, new TactileConfig());
        g.screen = true;
        gc.tick(buttons(Button.L_GRIP), 0, Set.of());
        g.screen = false;
        gc.tick(buttons(Button.L_GRIP), 50, Set.of(Control.B));
        gc.tick(buttons(Button.L_GRIP), 100, Set.of());
        assertTrue(g.presses.isEmpty());
    }

    @Test
    void aTapOnAControllerThatWasPutDownCounts() {
        InputTest.FakeGame g = new InputTest.FakeGame();
        GameplayController gc = new GameplayController(g, new TactileConfig());
        for (long t = 0; t <= 1000; t += 50) gc.tick(buttons(), t, Set.of());
        assertTrue(gc.isSetDown());
        gc.tick(buttons(), 1050, Set.of(Control.B));
        assertEquals(List.of(Action.DROP), g.presses);
    }
}
