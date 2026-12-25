package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Ready-made button layouts, applied in one go. The layout covers the front of the controller;
 * the back-button layouts cover only L4, L5, R4 and R5, so the two combine. Which one is in use
 * is read from the bindings themselves, so hand-made changes show as "Custom".
 */
public final class Presets {
    private Presets() {
    }

    static final List<Control> BACK = List.of(Control.L4, Control.L5, Control.R4, Control.R5);

    public enum Layout {
        /** The defaults: close to the Xbox 360 Edition. */
        STANDARD,
        /** Sneak on B, as crouch is in most shooters; drop moves to D-pad right. (draft) */
        SNEAK_ON_B,
        /** Shown when the bindings match no layout. Never applied. */
        CUSTOM;

        Map<Control, String> front() {
            Map<Control, String> b = new EnumMap<>(TactileConfig.defaultBindings());
            BACK.forEach(b::remove);
            if (this == SNEAK_ON_B) {
                b.put(Control.B, Action.SNEAK.id());
                b.put(Control.L3, Action.NONE.id());
                b.put(Control.DPAD_RIGHT, Action.DROP.id());
            }
            return b;
        }

        public static Layout of(TactileConfig c) {
            for (Layout l : values()) {
                if (l != CUSTOM && frontOf(l.front()).equals(frontOf(c.bindings))) return l;
            }
            return CUSTOM;
        }

        public void apply(TactileConfig c) {
            if (this == CUSTOM) return;
            for (Control k : Control.values()) {
                if (!BACK.contains(k)) c.bindings.remove(k);
            }
            front().forEach((k, v) -> {
                if (!Action.isNone(v)) c.bindings.put(k, v);
            });
        }
    }

    public enum BackButtons {
        /** Unbound, the default. */
        NONE,
        /** Thumbs stay on the sticks: R4 jump, L4 sneak, R5 swap hands, L5 drop. (draft) */
        JUMP_AND_SNEAK,
        /** R4 and L4 step through the hotbar; R5 swap hands, L5 drop. (draft) */
        HOTBAR,
        CUSTOM;

        Map<Control, String> back() {
            Map<Control, String> b = new EnumMap<>(Control.class);
            switch (this) {
                case JUMP_AND_SNEAK -> {
                    b.put(Control.R4, Action.JUMP.id());
                    b.put(Control.L4, Action.SNEAK.id());
                    b.put(Control.R5, Action.SWAP_OFFHAND.id());
                    b.put(Control.L5, Action.DROP.id());
                }
                case HOTBAR -> {
                    b.put(Control.L4, Action.HOTBAR_PREVIOUS.id());
                    b.put(Control.R4, Action.HOTBAR_NEXT.id());
                    b.put(Control.R5, Action.SWAP_OFFHAND.id());
                    b.put(Control.L5, Action.DROP.id());
                }
                default -> {
                }
            }
            return b;
        }

        public static BackButtons of(TactileConfig c) {
            Map<Control, String> have = new EnumMap<>(Control.class);
            for (Control k : BACK) {
                String a = c.action(k);
                if (!Action.isNone(a)) have.put(k, a);
            }
            for (BackButtons b : values()) if (b != CUSTOM && b.back().equals(have)) return b;
            return CUSTOM;
        }

        public void apply(TactileConfig c) {
            if (this == CUSTOM) return;
            BACK.forEach(c.bindings::remove);
            c.bindings.putAll(back());
        }
    }

    private static Map<Control, String> frontOf(Map<Control, String> bindings) {
        Map<Control, String> b = new EnumMap<>(Control.class);
        bindings.forEach((k, v) -> {
            if (!BACK.contains(k) && k != Control.STEAM && !Action.isNone(v) && !Parked.hides(v)) b.put(k, v);
        });
        return b;
    }
}
