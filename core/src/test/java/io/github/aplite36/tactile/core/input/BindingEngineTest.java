package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BindingEngineTest {
    static final class Log implements BindingEngine.Output {
        final List<String> presses = new ArrayList<>();
        final Set<String> held = new HashSet<>();
        final List<String> heldEver = new ArrayList<>();

        @Override public void press(String a) { presses.add(a); }
        @Override public void setHeld(String a, boolean d) {
            if (d) { held.add(a); heldEver.add(a); } else held.remove(a);
        }
    }

    final TactileConfig c = new TactileConfig();
    final BindingEngine e = new BindingEngine();
    final Log out = new Log();

    void tick(Control... down) {
        Set<Control> s = EnumSet.noneOf(Control.class);
        s.addAll(List.of(down));
        e.tick(s, c, out);
    }

    @Test
    void mainBindingsActLikeKeys() {
        tick(Control.A);
        assertTrue(out.held.contains("JUMP"), "held action goes down");
        tick(Control.A);
        tick();
        assertFalse(out.held.contains("JUMP"));
        tick(Control.B);
        tick(Control.B);
        assertEquals(List.of("DROP"), out.presses, "one-shot fires once per press");
    }

    @Test
    void keyBindingsAreHeldLikeKeys() {
        c.bindings.put(Control.L4, Action.key("key.journeymap.map"));
        tick(Control.L4);
        assertTrue(out.held.contains("key:key.journeymap.map"));
        tick();
        assertTrue(out.held.isEmpty());
    }

    @Test
    void aButtonKeepsWhatItStartedUntilReleased() {
        tick(Control.RT);
        assertTrue(out.held.contains("ATTACK"));
        c.bindings.put(Control.RT, Action.USE.id());
        tick(Control.RT);
        assertTrue(out.held.contains("ATTACK"), "changing the binding mid-hold changes nothing");
        tick();
        assertTrue(out.held.isEmpty());
        tick(Control.RT);
        assertTrue(out.held.contains("USE"), "the next press uses the new one");
    }

    @Test
    void twoButtonsOnOneActionReleaseOnlyWhenBothAreUp() {
        c.bindings.put(Control.R4, Action.JUMP.id());
        tick(Control.A);
        tick(Control.A, Control.R4);
        tick(Control.R4);
        assertTrue(out.held.contains("JUMP"));
        tick();
        assertFalse(out.held.contains("JUMP"));
    }

    @Test
    void releaseAllLetsGo() {
        tick(Control.A, Control.RT);
        e.releaseAll(out);
        assertTrue(out.held.isEmpty());
    }
}
