package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ControlsEditorTest {
    private static final String JUMP = Action.JUMP.id(), SNEAK = Action.SNEAK.id(), NONE = Action.NONE.id();
    private final TactileConfig c = new TactileConfig();
    private final ControlsEditor e = new ControlsEditor(c);

    @Test
    void aBackButtonCanJumpAndAStillDoes() {
        e.set(Control.L4, JUMP);
        assertEquals(List.of(Control.A, Control.L4), e.on(JUMP));
        assertTrue(e.lost().isEmpty());
    }

    @Test
    void takingAnActionsLastButtonSaysSo() {
        e.set(Control.A, SNEAK);
        assertEquals(SNEAK, c.action(Control.L3), "the other button isn't touched");
        assertEquals(List.of(JUMP), e.lost());
        e.set(Control.B, NONE);
        assertEquals(List.of(Action.DROP.id()), e.lost(), "only what the last change lost");
        e.undo();
        assertEquals(List.of(JUMP), e.lost(), "undoing brings back what was missing before");
        e.set(Control.L3, JUMP);
        assertTrue(e.lost().isEmpty());
        e.undo();
        e.undo();
        assertEquals(JUMP, c.action(Control.A));
        assertFalse(e.canUndo());
    }

    @Test
    void choosingWhatItAlreadyDoesIsNoChange() {
        e.set(Control.A, JUMP);
        e.set(Control.L4, NONE);
        e.apply(Presets.Layout.STANDARD);
        assertFalse(e.canUndo());
    }

    @Test
    void layoutsAndResetsUndoInOneStep() {
        e.set(Control.DPAD_RIGHT, "key:key.map");
        e.apply(Presets.Layout.SNEAK_ON_B);
        assertEquals(Action.DROP.id(), c.action(Control.DPAD_RIGHT));
        assertEquals(List.of("key:key.map"), e.lost(), "it says when a layout takes a mod's key away");
        e.setStrip(false);
        e.resetAll();
        assertEquals(TactileConfig.defaultBindings(), c.bindings);
        assertTrue(c.trackpads.hotbarStrip);
        e.undo();
        assertFalse(c.trackpads.hotbarStrip);
        e.undo();
        e.undo();
        assertEquals("key:key.map", c.action(Control.DPAD_RIGHT));
        assertEquals(Presets.Layout.CUSTOM, Presets.Layout.of(c));
    }

    @Test
    void steamAlwaysOpensTheQuickMenu() {
        e.set(Control.STEAM, JUMP);
        assertEquals(Action.QUICK_MENU.id(), c.action(Control.STEAM));
        c.bindings.put(Control.STEAM, JUMP); // from an older config
        assertEquals(Action.QUICK_MENU.id(), c.action(Control.STEAM));
        assertEquals(Presets.Layout.STANDARD, Presets.Layout.of(c));
    }

    @Test
    void asksOnlyAboutEssentialsLostThisTime() {
        assertTrue(e.missingNow().isEmpty());
        e.set(Control.MENU, NONE);
        e.set(Control.A, SNEAK);
        e.set(Control.B, NONE); // drop isn't essential
        assertEquals(List.of(JUMP, Action.PAUSE.id()), e.missingNow());
        assertTrue(new ControlsEditor(c).missingNow().isEmpty(), "it doesn't nag the next time");
    }

    @Test
    void aParkedRadialMenuCountsAsNothing() {
        c.bindings.put(Control.L_PAD_CLICK, Action.RADIAL_MENU.id());
        assertEquals(NONE, c.action(Control.L_PAD_CLICK));
        assertEquals(Presets.Layout.STANDARD, Presets.Layout.of(c));
    }
}
