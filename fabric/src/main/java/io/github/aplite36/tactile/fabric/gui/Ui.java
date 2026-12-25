package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Colours and small drawing helpers shared by Tactile's screens. */
final class Ui {
    static final int TEXT = 0xFFFFFFFF;
    static int TEXT_DIM;
    static int TEXT_FAINT;
    static int ACCENT;
    static int LABEL_NAME;
    /** Darkens whatever is behind a screen so text stays readable over the world. */
    static int BACKDROP;
    static int SELECTED;
    static int WARNING;
    static int ERROR;
    static int PANEL;
    static int PANEL_EDGE;
    static final int PANEL_HIGHLIGHT = 0x18FFFFFF;
    static int ROW;
    static int ROW_HOT;
    static int BADGE;
    static int CONTROL;
    static int CONTROL_HOT;
    static int CONTROL_OFF;
    static int PRIMARY;
    static int PRIMARY_HOT;
    static int FRAME;
    static int FRAME_EDGE;
    static int DIVIDER;
    static int KEY;
    /** On-screen keyboard keys: the selected one, the edge under a raised one, and one being pressed. */
    static int KEY_SELECTED;
    static int KEY_EDGE;
    static final int KEY_PRESSED = 0xFF8FDCFF;
    static final int KEY_PRESSED_TEXT = 0xFF10222B;

    /** A box over a page, and what the page behind it is darkened with. */
    static int BOX, SHADE;
    /** The unfilled part of sliders and switches, and the knob of a switch that's on. */
    static int TRACK, TRACK_HOT, KNOB_ON;
    /** A hint for a button that does nothing now: its text, and what fades its key. */
    static int OFF, FADE;
    private static boolean highContrast;

    static {
        colours(false);
    }

    /** The colours, plain or for Minecraft's High Contrast option. */
    private static void colours(boolean high) {
        highContrast = high;
        TEXT_DIM = high ? 0xFFE6E6E6 : 0xFFA8ABB3;
        TEXT_FAINT = high ? 0xFFC8C8C8 : 0xFF70737B;
        ACCENT = high ? 0xFF7FE0FF : 0xFF4FC3F7;
        LABEL_NAME = high ? 0xFFA8E4FF : 0xFF7FB8D4;
        SELECTED = high ? 0xFFFFE14D : 0xFFFFD54F;
        WARNING = high ? 0xFFFFC56B : 0xFFFFB74D;
        ERROR = high ? 0xFFFFB4B4 : 0xFFE57373;
        PANEL = high ? 0xFF000000 : 0xEE15161A;
        PANEL_EDGE = high ? 0xFFFFFFFF : 0xFF2E3037;
        ROW = high ? 0xFF141414 : 0xFF1C1D22;
        ROW_HOT = high ? 0xFF333333 : 0xFF272930;
        BADGE = high ? 0xFF333333 : 0xFF2C2E35;
        CONTROL = high ? 0xFF262626 : 0xFF2B2D34;
        CONTROL_HOT = high ? 0xFF404040 : 0xFF383B44;
        CONTROL_OFF = high ? 0xFF101010 : 0xFF212227;
        PRIMARY = high ? 0xFF00507A : 0xFF1F6F99;
        PRIMARY_HOT = high ? 0xFF005F92 : 0xFF2A87B8;
        FRAME = high ? 0xFF000000 : 0xFF16171B;
        FRAME_EDGE = high ? 0xFFFFFFFF : 0xFF33363E;
        DIVIDER = high ? 0xFF9A9A9A : 0xFF2A2C33;
        KEY = high ? 0xFF4A4A4A : 0xFF3A3D46;
        KEY_SELECTED = high ? 0xFF005F92 : 0xFF2478A5; // white text on the plain one has a contrast of 4.9 to 1
        KEY_EDGE = high ? 0xFF9A9A9A : 0xFF0C0D0F;
        BACKDROP = high ? 0xFF000000 : 0xB0101114;
        BOX = high ? 0xFF000000 : 0xFF121316;
        TRACK = high ? 0xFF757575 : 0xFF464951;
        TRACK_HOT = high ? 0xFF757575 : 0xFF5A5E68;
        OFF = high ? 0xFFB0B0B0 : 0xFF4A4C52;
        FADE = high ? 0x60000000 : 0xB016171B;
        SHADE = high ? 0xE0000000 : 0x80000000;
        KNOB_ON = high ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Follows Minecraft's High Contrast option. Called as Tactile draws, so a change shows straight away. */
    static void matchContrast() {
        boolean high = Minecraft.getInstance().options.highContrast().get();
        if (high != highContrast) colours(high);
    }

    private Ui() {
    }

    static Identifier sprite(String path) {
        return Identifier.fromNamespaceAndPath("tactile_controller", path);
    }

    /** Screen pixels per GUI pixel. */
    static double guiScale() {
        var w = Minecraft.getInstance().getWindow();
        return (double) w.getScreenWidth() / w.getGuiScaledWidth();
    }

    /** A dark panel with a one-pixel edge and a faint top highlight. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, false);
    }

    /** As {@link #panel}, fully opaque when nothing behind should show through. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean opaque) {
        g.fill(x, y, x + w, y + h, opaque ? PANEL | 0xFF000000 : PANEL);
        g.outline(x, y, w, h, PANEL_EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, PANEL_HIGHLIGHT);
    }

    /** A line between two GUI points, drawn in whole screen pixels so it stays crisp. */
    static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int color) {
        double s = guiScale();
        int thick = Math.max(1, (int) Math.round(s / 2));
        int ax = (int) Math.round(x0 * s), ay = (int) Math.round(y0 * s);
        int bx = (int) Math.round(x1 * s), by = (int) Math.round(y1 * s);
        g.pose().pushMatrix();
        g.pose().scale((float) (1 / s), (float) (1 / s));
        int dx = Math.abs(bx - ax), dy = -Math.abs(by - ay);
        int sx = ax < bx ? 1 : -1, sy = ay < by ? 1 : -1;
        int err = dx + dy;
        for (int guard = 0; guard < 4000; guard++) {
            g.fill(ax, ay, ax + thick, ay + thick, color);
            if (ax == bx && ay == by) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                ax += sx;
            }
            if (e2 <= dx) {
                err += dx;
                ay += sy;
            }
        }
        g.pose().popMatrix();
    }

    /** Arrows and brackets drawn the way they're written: in Arabic and Hebrew the game mirrors them. */
    static FormattedCharSequence asIs(String s) {
        return FormattedCharSequence.forward(s, Style.EMPTY);
    }

    /** Text cut to fit a width, with an ellipsis. */
    static String fit(Font font, String s, int width) {
        if (font.width(s) <= width) return s;
        return font.plainSubstrByWidth(s, width - font.width("…")) + "…";
    }

    /** A filled rectangle with its corner pixels cut, so it reads as rounded. */
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** A row or button. High contrast gives it an edge too. */
    static void control(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
        rounded(g, x, y, w, h, fill);
        if (highContrast) roundedOutline(g, x, y, w, h, DIVIDER);
    }

    static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (highContrast && color == ACCENT) g.outline(x + 1, y + 1, w - 2, h - 2, color); // the selected one, twice as thick
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** The frame every Tactile screen sits in: one opaque panel with a soft shadow and a thin edge. */
    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        matchContrast();
        g.fill(x - 2, y + 2, x + w + 2, y + h + 4, 0x40000000);
        g.fill(x - 1, y + 1, x + w + 1, y + h + 2, 0x50000000);
        rounded(g, x, y, w, h, FRAME);
        roundedOutline(g, x, y, w, h, FRAME_EDGE);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, PANEL_HIGHLIGHT);
    }

    static void hline(GuiGraphicsExtractor g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, DIVIDER);
    }

    static void vline(GuiGraphicsExtractor g, int x, int y0, int y1) {
        g.fill(x, y0, x + 1, y1, DIVIDER);
    }

    /** A controller button name in a small key cap, like a keyboard hint. Returns its width. */
    static int key(GuiGraphicsExtractor g, Font font, int x, int y, String name) {
        int w = font.width(name) + 6;
        rounded(g, x, y - 2, w, 12, KEY);
        g.text(font, name, x + 3, y, TEXT, false);
        return w;
    }

    /**
     * A row of hints such as "[L1] [R1] Section   [B] Back". Each hint is a list of key names then
     * what they do.
     */
    static void hints(GuiGraphicsExtractor g, Font font, int x, int y, String[]... hints) {
        for (String[] h : hints) {
            for (int i = 0; i < h.length - 1; i++) x += key(g, font, x, y, h[i]) + 2;
            g.text(font, h[h.length - 1], x + 2, y, TEXT_DIM, false);
            x += font.width(h[h.length - 1]) + 2 + 10;
        }
    }

    /** The hints that fit a width. The last one, which is the way out, goes last. */
    static String[][] fitHints(Font font, int width, String[]... hints) {
        List<String[]> kept = new ArrayList<>(List.of(hints));
        while (kept.size() > 1 && hintsWidth(font, kept.toArray(String[][]::new)) > width) kept.remove(kept.size() - 2);
        return kept.toArray(String[][]::new);
    }

    static int hintsWidth(Font font, String[]... hints) {
        int total = -10;
        for (String[] h : hints) total += hintWidth(font, h) + 10;
        return total;
    }

    private static int hintWidth(Font font, String[] h) {
        int w = 0;
        for (int i = 0; i < h.length - 1; i++) w += font.width(h[i]) + 6 + 2;
        return w + font.width(h[h.length - 1]) + 2;
    }

    /** Between two colours: a at 0, b at 1. */
    static int mix(int a, int b, double t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF, cb = b >>> shift & 0xFF;
            out |= (int) Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    /** What B does on a page: back to another of Tactile's, or out of them. Also on the button that does the same. */
    static Component wayOut(@Nullable Screen parent) {
        return Component.translatable(parent != null && ButtonHints.ownScreen(parent) ? "tactile_controller.hint.back" : "tactile_controller.hint.close");
    }

    static void tickMark(GuiGraphicsExtractor g, int x, int y) {
        int[] drop = {3, 4, 5, 4, 3, 2, 1};
        for (int i = 0; i < drop.length; i++) g.fill(x + i, y + drop[i], x + i + 1, y + drop[i] + 2, SELECTED);
    }

    /** A tick and "now", after the action a button has already. */
    static void now(GuiGraphicsExtractor g, Font font, int x, int y) {
        tickMark(g, x, y);
        g.text(font, Component.translatable("tactile_controller.controls.now"), x + 10, y, SELECTED, false);
    }

    static int nowWidth(Font font) {
        return 10 + font.width(Component.translatable("tactile_controller.controls.now"));
    }

    static String[] hint(String... keysThenLabel) {
        return keysThenLabel;
    }

    /** Whether to mark a widget as selected: when it has focus from the keyboard or controller, not a mouse click. */
    static boolean showFocus(net.minecraft.client.gui.components.AbstractWidget w) {
        return w.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
    }

    /** A light haptic tick, for stepping a value. */
    static void tick() {
        io.github.aplite36.tactile.fabric.TactileClient.slotTick();
    }

    static String str(Component c) {
        return c.getString();
    }
}
