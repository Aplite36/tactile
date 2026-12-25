package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PresetsTest {
    @Test
    void defaultsAreStandardWithNoBackButtons() {
        TactileConfig c = new TactileConfig();
        assertEquals(Presets.Layout.STANDARD, Presets.Layout.of(c));
        assertEquals(Presets.BackButtons.NONE, Presets.BackButtons.of(c));
    }

    @Test
    void layoutAndBackButtonsCombine() {
        TactileConfig c = new TactileConfig();
        Presets.BackButtons.HOTBAR.apply(c);
        Presets.Layout.SNEAK_ON_B.apply(c);
        assertEquals(Presets.Layout.SNEAK_ON_B, Presets.Layout.of(c));
        assertEquals(Presets.BackButtons.HOTBAR, Presets.BackButtons.of(c));
        assertEquals(Action.SNEAK.id(), c.bindings.get(Control.B));
        assertNull(c.bindings.get(Control.L3), "sneak isn't on two buttons");
        assertEquals(Action.HOTBAR_NEXT.id(), c.bindings.get(Control.R4));
        Presets.Layout.STANDARD.apply(c);
        assertEquals(Action.DROP.id(), c.bindings.get(Control.B));
        assertEquals(Presets.BackButtons.HOTBAR, Presets.BackButtons.of(c), "the layout leaves the back alone");
    }

    @Test
    void handMadeChangesShowAsCustom() {
        TactileConfig c = new TactileConfig();
        c.bindings.put(Control.QAM, Action.CHAT.id());
        c.bindings.put(Control.L4, Action.JUMP.id());
        assertEquals(Presets.Layout.CUSTOM, Presets.Layout.of(c));
        assertEquals(Presets.BackButtons.CUSTOM, Presets.BackButtons.of(c));
    }
}
