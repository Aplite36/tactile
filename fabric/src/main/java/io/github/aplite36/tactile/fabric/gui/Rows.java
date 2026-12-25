package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;

/**
 * Tactile's settings controls. Each is a full-width row: the setting's name on the left and its
 * control on the right, so the whole row is one thing to select. With a controller, up and down
 * move between rows, left and right change choices and sliders, and A toggles or opens.
 */
final class Rows {
    static final int HEIGHT = 20;

    private Rows() {
    }

    /** The row in focus on a screen, if it's on a row. */
    static @Nullable Row focused(Screen screen) {
        return ChatKeyboard.focused(screen) instanceof Row row ? row : null;
    }

    /** Whether the row in focus on a screen has a default for X to put back. */
    static boolean resettable(Screen screen) {
        Row row = focused(screen);
        return row != null && row.resettable();
    }

    /** Shared row look: background, hover and focus, the name, and a "later" badge for settings still to come. */
    abstract static class Row extends AbstractWidget {
        /** The action a button has already, in a list of them to choose from. */
        boolean marked;
        /** One or two plain lines about the setting, shown at the bottom of the screen while it's highlighted. */
        private java.util.function.@Nullable Supplier<Component> help;

        /** The value a reset puts back, or null for rows that can't be reset. */
        private @Nullable Object defaultValue;
        /** Where the "changed" mark was drawn, for clicking it with the mouse. */
        private int markX = -1000, markY;

        @SuppressWarnings("unchecked")
        <T extends Row> T def(Object value) {
            this.defaultValue = value;
            return (T) this;
        }

        @SuppressWarnings("unchecked")
        <T extends Row> T help(java.util.function.Supplier<Component> text) {
            this.help = text;
            return (T) this;
        }

        @Nullable Component help() {
            return help == null ? null : help.get();
        }

        /** The row's value now, comparable with its default. */
        @Nullable Object current() {
            return null;
        }

        void applyValue(Object v) {
        }

        boolean changed() {
            if (defaultValue == null || !active) return false;
            Object now = current();
            if (now instanceof Number a && defaultValue instanceof Number b) return Math.abs(a.doubleValue() - b.doubleValue()) > 1e-4;
            return !defaultValue.equals(now);
        }

        /** Whether X has a default to put back here. */
        boolean resettable() {
            return active && defaultValue != null;
        }

        /** Puts the default back. Returns false if it was already the default. */
        boolean resetToDefault() {
            if (!changed()) return false;
            applyValue(defaultValue);
            Ui.tick();
            return true;
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (changed() && Math.abs(event.x() - markX) <= 4 && Math.abs(event.y() - markY) <= 5) {
                resetToDefault();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        Row(Component label) {
            super(0, 0, 200, HEIGHT, label);
        }

        /** The value as text, for narration and for greyed-out rows. */
        abstract Component valueText();

        /** Draws the control in the area (x, y, w, h) at the right of the row. */
        abstract void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot);

        int controlWidth() {
            return Math.min(150, getWidth() * 46 / 100);
        }

        /** Whether the name shows in full. */
        boolean nameFits() {
            return controlWidth() <= roomForControl();
        }

        /** What the whole name leaves for the control. */
        int roomForControl() {
            return getWidth() - Minecraft.getInstance().font.width(getMessage()) - 24;
        }

        boolean hot() {
            return active && (isHovered() || Ui.showFocus(this));
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = hot();
            Ui.control(g, x, y, w, h, hot ? Ui.ROW_HOT : Ui.ROW);
            if (Ui.showFocus(this) && active) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
            int cw = controlWidth();
            int labelMax = w - cw - 16 - (marked ? Ui.nowWidth(font) + 4 : 0);
            String label = Ui.fit(font, getMessage().getString(), labelMax - 8);
            g.text(font, label, x + 8, y + (h - 8) / 2, active ? Ui.TEXT : Ui.TEXT_FAINT, false);
            int after = x + 8 + font.width(label) + 5;
            if (marked) Ui.now(g, font, after, y + (h - 8) / 2);
            if (changed()) {
                // Changed from the default: X (or clicking this) puts it back.
                markX = after + 1;
                markY = y + h / 2;
                g.fill(markX - 1, markY - 1, markX + 2, markY + 2, Ui.ACCENT);
            } else {
                markX = -1000;
            }
            int cx = x + w - cw - 6;
            drawControl(g, font, cx, y, cw, h, hot);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            boolean noValue = valueText().getString().isEmpty();
            out.add(NarratedElementType.TITLE, noValue ? getMessage() : Component.translatable("options.generic_value", getMessage(), valueText()));
            Component about = help();
            if (about != null) out.add(NarratedElementType.HINT, about);
        }

        void click() {
            playDownSound(Minecraft.getInstance().getSoundManager());
        }
    }

    /** An on/off switch. A or a click flips it. */
    static final class Toggle extends Row {
        private boolean value;
        private final Consumer<Boolean> setter;

        @Override
        Object current() {
            return value;
        }

        @Override
        void applyValue(Object v) {
            value = (Boolean) v;
            setter.accept(value);
        }

        Toggle(Component label, boolean value, Consumer<Boolean> setter) {
            super(label);
            this.value = value;
            this.setter = setter;
        }

        /** Only what the switch and its On or Off need, so the name gets the rest. */
        @Override
        int controlWidth() {
            return 52;
        }

        private void flip() {
            value = !value;
            setter.accept(value);
        }

        @Override
        Component valueText() {
            return Component.translatable(value ? "tactile_controller.on" : "tactile_controller.off");
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            int sw = 22, sh = 12;
            int sx = x + w - sw, sy = y + (h - sh) / 2;
            Ui.rounded(g, sx, sy, sw, sh, value ? Ui.ACCENT : (hot ? Ui.TRACK_HOT : Ui.TRACK));
            int kx = value ? sx + sw - sh + 2 : sx + 2;
            Ui.rounded(g, kx, sy + 2, sh - 4, sh - 4, value ? Ui.KNOB_ON : 0xFFFFFFFF);
            String t = valueText().getString();
            g.text(font, t, sx - 6 - font.width(t), y + (h - 8) / 2, value ? Ui.TEXT : Ui.TEXT_DIM, false);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            flip();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!active) return false;
            if (event.isSelection()) {
                click();
                flip();
                return true;
            }
            return false;
        }
    }

    /** One of a few values. Left and right step through them; A or a click steps forward. */
    static final class Choice<T> extends Row {
        private final List<T> values;
        private final int longest;
        private int index;
        private final Function<T, Component> name;
        private final Consumer<T> setter;

        private @Nullable Component placeholder;

        @Override
        Object current() {
            return index < 0 ? null : values.get(index);
        }

        @Override
        @SuppressWarnings("unchecked")
        void applyValue(Object v) {
            int i = values.indexOf(v);
            if (i < 0) return;
            index = i;
            placeholder = null;
            setter.accept((T) v);
        }

        Choice(Component label, List<T> values, T current, Function<T, Component> name, Consumer<T> setter) {
            super(label);
            this.values = values;
            this.longest = values.stream().mapToInt(v -> Minecraft.getInstance().font.width(name.apply(v))).max().orElse(0);
            this.index = Math.max(0, values.indexOf(current));
            this.name = name;
            this.setter = setter;
        }

        /**
         * Shown instead of a value when the current setting isn't one of the choices (a preset
         * after hand-made changes shows "Custom"). Stepping picks a real choice.
         */
        Choice<T> placeholderIfNone(T current, Component text) {
            if (!values.contains(current)) {
                placeholder = text;
                index = -1;
            }
            return this;
        }

        /** Wide enough for the longest choice, where the name leaves the room. */
        @Override
        int controlWidth() {
            return Math.max(super.controlWidth(), Math.min(longest + 20, roomForControl()));
        }

        private void step(int d) {
            index = index < 0 ? (d > 0 ? 0 : values.size() - 1) : Math.floorMod(index + d, values.size());
            placeholder = null;
            setter.accept(values.get(index));
        }

        @Override
        Component valueText() {
            return index < 0 && placeholder != null ? placeholder : name.apply(values.get(Math.max(0, index)));
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            int arrow = hot ? Ui.TEXT : Ui.TEXT_FAINT;
            int ty = y + (h - 8) / 2;
            g.text(font, Ui.asIs("‹"), x + 2, ty, arrow, false);
            g.text(font, Ui.asIs("›"), x + w - 2 - font.width("›"), ty, arrow, false);
            String v = Ui.fit(font, valueText().getString(), w - 20);
            g.text(font, v, x + (w - font.width(v)) / 2, ty, Ui.TEXT, false);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            // Clicking the left arrow's half of the control steps back.
            int cx = getX() + getWidth() - controlWidth() - 6;
            step(event.x() < cx + 12 && event.x() >= cx ? -1 : 1);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!active) return false;
            if (event.isLeft() || event.isRight() || event.isSelection()) {
                click();
                step(event.isLeft() ? -1 : 1);
                return true;
            }
            return false;
        }
    }

    /** A number in a range. Left and right nudge it one step; click or drag the track to set it. */
    static final class Slider extends Row {
        private final double min, max, step;
        private double value;
        private final Consumer<Float> setter;
        private final DoubleFunction<String> format;
        private @Nullable Runnable onSelect;
        /** Whether this drag has reached the track: past its left end then still means the lowest value. */
        private boolean sliding;

        /** What A (or Enter) does on this slider, such as playing a sample. */
        Slider onSelect(Runnable r) {
            this.onSelect = r;
            return this;
        }

        Slider(Component label, double min, double max, double step, double current,
               Consumer<Float> setter, DoubleFunction<String> format) {
            super(label);
            this.min = min;
            this.max = max;
            this.step = step;
            this.value = snap(current);
            this.setter = setter;
            this.format = format;
        }

        private double snap(double v) {
            v = Math.clamp(v, min, max);
            return step > 0 ? Math.round((v - min) / step) * step + min : v;
        }

        @Override
        Object current() {
            return value;
        }

        @Override
        void applyValue(Object v) {
            set(((Number) v).doubleValue());
        }

        private void set(double v) {
            double s = snap(v);
            if (s != value) {
                value = s;
                setter.accept((float) value);
            }
        }

        /** A long name shortens the track a little. */
        @Override
        int controlWidth() {
            return Math.min(super.controlWidth(), Math.max(roomForControl(), valueWidth() + 40));
        }

        private int valueWidth() {
            return 44;
        }

        private int trackX() {
            return getX() + getWidth() - controlWidth() - 6;
        }

        private int trackW() {
            return controlWidth() - valueWidth() - 6;
        }

        @Override
        Component valueText() {
            return Component.literal(format.apply(value));
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            int tx = trackX(), tw = trackW(), my = y + h / 2;
            double t = (value - min) / (max - min);
            int fill = tx + (int) Math.round(t * tw);
            g.fill(tx, my - 1, tx + tw, my + 1, Ui.TRACK);
            g.fill(tx, my - 1, fill, my + 1, Ui.ACCENT);
            Ui.rounded(g, fill - 3, my - 5, 6, 10, hot ? 0xFFFFFFFF : 0xFFD8DAE0);
            String v = valueText().getString();
            g.text(font, v, x + w - font.width(v), y + (h - 8) / 2, Ui.TEXT, false);
        }

        private void setFromMouse(double mx) {
            set(min + Math.clamp((mx - trackX()) / trackW(), 0, 1) * (max - min));
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            sliding = event.x() >= trackX() - 4;
            if (sliding) setFromMouse(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            sliding |= event.x() >= trackX() - 4;
            if (sliding) setFromMouse(event.x());
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!active) return false;
            if (event.isLeft() || event.isRight()) {
                double d = step > 0 ? step : (max - min) / 20;
                double before = value;
                set(value + (event.isLeft() ? -d : d));
                if (value != before) Ui.tick();
                return true;
            }
            if (event.isSelection() && onSelect != null) {
                onSelect.run();
                return true;
            }
            return false;
        }
    }

    /** Opens something: a screen or an action. Shows a chevron, or a short note, on the right. */
    static final class Link extends Row {
        private final Runnable action;
        private final java.util.function.@Nullable Supplier<Component> noteText;
        private @Nullable Component note;

        Link(Component label, @Nullable Component note, Runnable action) {
            super(label);
            this.action = action;
            this.note = note;
            this.noteText = null;
        }

        /** With a note that can change while the row is showing. */
        static Link live(Component label, java.util.function.Supplier<Component> note, Runnable action) {
            return new Link(label, action, note);
        }

        private Link(Component label, Runnable action, java.util.function.Supplier<Component> note) {
            super(label);
            this.action = action;
            this.noteText = note;
            this.note = note.get();
        }

        @Override
        Component valueText() {
            return note == null ? Component.empty() : note;
        }

        @Override
        int controlWidth() {
            if (noteText != null) note = noteText.get();
            // Only as wide as the note and chevron need, so the name gets the rest.
            int need = note == null ? 8 : Minecraft.getInstance().font.width(note) + 14;
            return Math.min(super.controlWidth(), need);
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            int ty = y + (h - 8) / 2;
            g.text(font, Ui.asIs("›"), x + w - font.width("›"), ty, hot ? Ui.ACCENT : Ui.TEXT_DIM, false);
            if (note != null) {
                String n = Ui.fit(font, note.getString(), w - 12);
                g.text(font, n, x + w - 8 - font.width(n), ty, Ui.TEXT_DIM, false);
            }
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            action.run();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (active && event.isSelection()) {
                click();
                action.run();
                return true;
            }
            return false;
        }
    }

    /**
     * What a button does. Left and right step through Tactile's own actions; A or a click opens the
     * full list (every Minecraft and mod key binding).
     */
    static final class Pick extends Row {
        private String current;
        private final List<String> cycle;
        private final Function<String, Component> name;
        private final Consumer<String> setter;
        private final Runnable open;
        private final @Nullable Component badge;

        Pick(Component label, String current, List<String> cycle, Function<String, Component> name,
             Consumer<String> setter, Runnable open, @Nullable Component badge) {
            super(label);
            this.current = current;
            this.cycle = cycle;
            this.name = name;
            this.setter = setter;
            this.open = open;
            this.badge = badge;
        }

        private void step(int d) {
            int i = cycle.indexOf(current);
            i = i < 0 ? (d > 0 ? 0 : cycle.size() - 1) : Math.floorMod(i + d, cycle.size());
            current = cycle.get(i);
            setter.accept(current);
        }

        @Override
        Component valueText() {
            return name.apply(current);
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            int arrow = hot ? Ui.TEXT : Ui.TEXT_FAINT;
            int ty = y + (h - 8) / 2;
            g.text(font, Ui.asIs("‹"), x + 2, ty, arrow, false);
            g.text(font, Ui.asIs("›"), x + w - 2 - font.width("›"), ty, arrow, false);
            int left = x + 10, right = x + w - 10;
            if (badge != null) {
                String b = badge.getString();
                int bw = font.width(b) + 6;
                Ui.rounded(g, left, y + 5, bw, h - 10, Ui.BADGE);
                g.text(font, b, left + 3, ty, Ui.TEXT_DIM, false);
                left += bw + 4;
            }
            String v = Ui.fit(font, valueText().getString(), right - left);
            int vx = left + (right - left - font.width(v)) / 2;
            g.text(font, v, vx, ty, Ui.TEXT, false);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            int cx = getX() + getWidth() - controlWidth() - 6;
            int right = getX() + getWidth() - 6;
            if (event.x() >= cx && event.x() < cx + 12) step(-1);
            else if (event.x() >= right - 12 && event.x() < right) step(1);
            else open.run();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (!active) return false;
            if (event.isLeft() || event.isRight()) {
                click();
                step(event.isLeft() ? -1 : 1);
                return true;
            }
            if (event.isSelection()) {
                click();
                open.run();
                return true;
            }
            return false;
        }
    }

    /** A live reading, such as whether the gyro is aiming right now. Nothing to change. */
    static final class Info extends Row {
        private final java.util.function.Supplier<Component> value;

        Info(Component label, java.util.function.Supplier<Component> value) {
            super(label);
            this.value = value;
        }

        @Override
        Component valueText() {
            return value.get();
        }

        @Override
        void drawControl(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean hot) {
            String v = Ui.fit(font, valueText().getString(), w);
            g.text(font, v, x + w - font.width(v), y + (h - 8) / 2, Ui.TEXT_DIM, false);
        }
    }
}
