package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ParkedTest {
    @Test
    void parkedActionsDoNothingButAreKept() {
        assertFalse(Parked.on);
        TactileConfig c = new TactileConfig();
        c.bindings.put(Control.L4, Action.RADIAL_MENU.id());
        c.repair();
        assertEquals(Action.NONE.id(), c.action(Control.L4));
        assertEquals(Action.RADIAL_MENU.id(), c.bindings.get(Control.L4));
    }
}
