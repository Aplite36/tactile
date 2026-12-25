package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The rules of the Controls screen. Changing a button never changes another one; when that leaves
 * an action with no button, {@link #lost()} says so. Every change can be undone, one at a time.
 */
public final class ControlsEditor {
    /** Actions worth asking about before leaving with no button for them. */
    public static final List<String> ESSENTIAL = List.of(Action.JUMP.id(), Action.ATTACK.id(), Action.USE.id(),
            Action.INVENTORY.id(), Action.PAUSE.id());

    private record Snapshot(Map<Control, String> bindings, boolean strip, float spacing, List<String> lost) {
        /** Whether the controls themselves are the same, whatever was missing. */
        boolean sameControls(Snapshot o) {
            return bindings.equals(o.bindings) && strip == o.strip && spacing == o.spacing;
        }
    }

    private final TactileConfig config;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final List<String> missingAtStart;
    private List<String> lost = List.of();

    public ControlsEditor(TactileConfig config) {
        this.config = config;
        missingAtStart = missing();
    }

    /** The buttons that do an action, in order. */
    public List<Control> on(String action) {
        List<Control> out = new ArrayList<>();
        for (Control c : Control.values()) {
            if (config.action(c).equals(action)) out.add(c);
        }
        return out;
    }

    /** Sets what a button does. Steam can't be changed. */
    public void set(Control c, String action) {
        if (c == Control.STEAM) return;
        change(() -> {
            if (Action.isNone(action)) config.bindings.remove(c);
            else config.bindings.put(c, action);
        }, true);
    }

    public void apply(Presets.Layout layout) {
        change(() -> layout.apply(config), true);
    }

    public void apply(Presets.BackButtons back) {
        change(() -> back.apply(config), true);
    }

    /** Everything on the Controls screen back to how it came. */
    public void resetAll() {
        change(() -> {
            TactileConfig.Trackpads fresh = new TactileConfig.Trackpads();
            config.bindings = TactileConfig.defaultBindings();
            config.trackpads.hotbarStrip = fresh.hotbarStrip;
            config.trackpads.stripSpacing = fresh.stripSpacing;
        }, false);
    }

    public void setStrip(boolean on) {
        change(() -> config.trackpads.hotbarStrip = on, false);
    }

    public void setStripSpacing(float spacing) {
        change(() -> config.trackpads.stripSpacing = spacing, false);
    }

    private void change(Runnable edit, boolean checkLost) {
        Snapshot before = snapshot();
        List<String> had = actions();
        edit.run();
        Snapshot after = snapshot();
        if (after.sameControls(before)) return;
        undo.push(before);
        lost = List.of();
        if (!checkLost) return;
        List<String> now = actions();
        lost = had.stream().filter(a -> !now.contains(a)).toList();
    }

    /** Every action some button does, once each. */
    private List<String> actions() {
        List<String> out = new ArrayList<>();
        for (Control c : Control.values()) {
            String a = config.action(c);
            if (!Action.isNone(a) && !out.contains(a)) out.add(a);
        }
        return out;
    }

    /** Actions the last change left with no button. Empty again after the next change. */
    public List<String> lost() {
        return lost;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    /** Takes back the last change, and reports again whatever was missing before it. */
    public void undo() {
        if (undo.isEmpty()) return;
        Snapshot s = undo.pop();
        config.bindings = new EnumMap<>(Control.class);
        config.bindings.putAll(s.bindings);
        config.trackpads.hotbarStrip = s.strip;
        config.trackpads.stripSpacing = s.spacing;
        lost = s.lost;
    }

    private Snapshot snapshot() {
        return new Snapshot(Map.copyOf(config.bindings), config.trackpads.hotbarStrip,
                config.trackpads.stripSpacing, lost);
    }

    private List<String> missing() {
        return ESSENTIAL.stream().filter(a -> on(a).isEmpty()).toList();
    }

    /** Essential actions that lost their last button since the screen opened. */
    public List<String> missingNow() {
        return missing().stream().filter(a -> !missingAtStart.contains(a)).toList();
    }
}
