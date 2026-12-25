package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Turns the buttons held down into actions, once per game tick. A button acts like the key it
 * stands for: held actions (jump, attack, any key binding) stay down while the button is down, and
 * one-shot actions (drop, inventory) fire on press. A button keeps whatever it started doing until
 * it is released, even if its binding changes meanwhile.
 */
public final class BindingEngine {
    /** Where actions go. */
    public interface Output {
        void press(String action);

        void setHeld(String action, boolean down);
    }

    /** The buttons that are down, with the action each one is holding, or NONE after a one-shot. */
    private final Map<Control, String> holding = new EnumMap<>(Control.class);
    /** Held actions currently down, and how many buttons hold each. */
    private final Map<String, Integer> heldCount = new HashMap<>();

    public void tick(Set<Control> down, TactileConfig c, Output out) {
        for (Control k : Control.values()) {
            boolean wasDown = holding.containsKey(k);
            if (down.contains(k) && !wasDown) {
                String action = c.action(k);
                boolean held = !Action.isNone(action) && Action.isHeld(action);
                holding.put(k, held ? action : Action.NONE.id());
                if (held) hold(action, out);
                else if (!Action.isNone(action)) out.press(action);
            } else if (!down.contains(k) && wasDown) {
                String action = holding.remove(k);
                if (!Action.isNone(action)) release(action, out);
            }
        }
    }

    private void hold(String action, Output out) {
        if (heldCount.merge(action, 1, Integer::sum) == 1) out.setHeld(action, true);
    }

    private void release(String action, Output out) {
        Integer n = heldCount.get(action);
        if (n == null) return;
        if (n <= 1) {
            heldCount.remove(action);
            out.setHeld(action, false);
        } else {
            heldCount.put(action, n - 1);
        }
    }

    /** Lets go of everything. */
    public void releaseAll(Output out) {
        for (String a : new ArrayList<>(heldCount.keySet())) out.setHeld(a, false);
        heldCount.clear();
        holding.clear();
    }
}
