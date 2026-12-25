package io.github.aplite36.tactile.core.screen;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.input.Control;

import java.util.ArrayList;
import java.util.List;

/**
 * A keyboard for typing with the controller, shown when a text box has focus.
 *
 * <p>Each trackpad covers its half of the keyboard: touch to see which key is under the thumb,
 * click the pad to type it. Pressing lightly holds on to the key, so a thumb that rolls as it
 * presses still types the key it was on. The D-pad or left stick also moves a selection, and A types that.
 * A on Send or Done finishes, as Menu does (sends chat). X deletes, Y types a space, LB and RB move the text cursor,
 * holding LT is shift, RT completes a command, View swaps letters and symbols, B closes.
 *
 * <p>While a command is being typed there's an extra row on top with the characters commands use
 * and keys for the last command and the game's suggestions.
 */
public final class OnScreenKeyboard {
    /** Where the typing goes. */
    public interface Output {
        void type(String text);

        void backspace();

        /** Moves the text cursor: -1 left, 1 right. */
        void cursor(int dir);

        /** Tab: completes a command or name. */
        void complete();

        /** Moves through the game's suggestions: -1 up, 1 down. */
        default void suggest(int dir) {
        }

        /** Puts back the last command sent; again for the one before it. */
        default void previousCommand() {
        }

        /** Starts a new line in signs and books. */
        void newLine();

        /** Menu, or the Send or Done key: done typing. Sends chat, saves a sign; elsewhere puts the keyboard away. */
        void finish();

        void close();

        /** The key under a thumb, or the selection, changed: -1 left thumb, 1 right thumb, 0 the selection. */
        void tick(int side);

        /** A key was typed with a button (A, X, Y), not a pad click: a light tap to confirm it. */
        default void tapped() {
        }
    }

    public enum Layer { LETTERS, SYMBOLS }

    public enum Kind { CHAR, SHIFT, BACKSPACE, SPACE, NEW_LINE, SEND, LAYER, UP, DOWN, COMPLETE, PREVIOUS }

    /** One key. x and w are in key widths (a row is 10 wide); row 0 is the top. */
    public record Key(Kind kind, String text, int row, double x, double w) {
        public double centre() {
            return x + w / 2;
        }

        boolean contains(double px) {
            return px >= x && px < x + w;
        }
    }

    public static final int ROWS = 5;
    public static final double WIDTH = 10;
    static final long REPEAT_DELAY_MS = 350;
    static final long REPEAT_EVERY_MS = 70;
    static final long CAPS_TAP_MS = 400;
    static final double STICK_MOVE = 0.5;
    /** How far a pressing thumb may roll, in keys, before it counts as moving to another key. */
    static final double ROLL = 0.9;
    /** Pressure must fall to this share of the light press before the key is let go. */
    static final double LET_GO = 0.6;
    static final float PRESSURE_MAX = 32768f;
    /** How long a key stays lit after it's let go. */
    static final long GLOW_MS = 180;

    private Layer layer = Layer.LETTERS;
    private boolean shift, caps;
    private long shiftAtMs;
    private boolean command, multiLine;
    private List<Key> keys = build(layer, false, false);
    private float lightPress = 0.25f;
    private Key selected;
    private Key leftThumb, rightThumb;
    /** Per pad: where the thumb pressed, as shares of the pad, or NaN when it isn't pressing. */
    private final double[] lockX = {Double.NaN, Double.NaN}, lockY = {Double.NaN, Double.NaN};
    /** Per pad: when a held key types again, or 0 when the click doesn't repeat. */
    private final long[] padRepeatAt = new long[2];
    /** The last key pressed by the left pad, right pad and buttons, for lighting it up. */
    private final Key[] lit = new Key[3];
    private final long[] litAt = new long[3];
    private final boolean[] litHeld = new boolean[3];
    private int litButton;
    /** Where each thumb is, in key widths across and rows down; NaN when lifted. */
    private double leftX = Double.NaN, leftY = Double.NaN, rightX = Double.NaN, rightY = Double.NaN;
    private int was;
    private boolean ltWas, rtWas;
    private int repeatBit;
    /** Every repeating input that was down last frame: the one repeating and any others held with it. */
    private int repeatWas;
    private boolean padsEnabled = true;
    private long repeatAtMs;

    public OnScreenKeyboard() {
        selected = keys.get(10); // q
    }

    private static List<Key> build(Layer layer, boolean command, boolean multiLine) {
        List<Key> k = new ArrayList<>();
        boolean letters = layer == Layer.LETTERS;
        if (command) {
            row(k, -1, 0, "~^@_:");
            k.add(new Key(Kind.PREVIOUS, "", -1, 5, 1.5));
            k.add(new Key(Kind.UP, "", -1, 6.5, 1));
            k.add(new Key(Kind.DOWN, "", -1, 7.5, 1));
            k.add(new Key(Kind.COMPLETE, "", -1, 8.5, 1.5));
        }
        row(k, 0, 0, "1234567890");
        row(k, 1, 0, letters ? "qwertyuiop" : "!@#$%^&*()");
        row(k, 2, letters ? 0.5 : 0, letters ? "asdfghjkl" : "-_=+|\\:;'`");
        if (letters) {
            k.add(new Key(Kind.SHIFT, "", 3, 0, 1.5));
            row(k, 3, 1.5, "zxcvbnm");
        } else {
            k.add(new Key(Kind.CHAR, "?", 3, 0, 1.5));
            row(k, 3, 1.5, "\"<>[]{}");
        }
        k.add(new Key(Kind.BACKSPACE, "", 3, 8.5, 1.5));
        k.add(new Key(Kind.LAYER, "", 4, 0, 1.5));
        k.add(new Key(Kind.CHAR, ",", 4, 1.5, 1));
        k.add(new Key(Kind.CHAR, letters ? "/" : "~", 4, 2.5, 1));
        k.add(new Key(Kind.SPACE, " ", 4, 3.5, multiLine ? 2 : 3.5));
        k.add(new Key(Kind.CHAR, ".", 4, multiLine ? 5.5 : 7, 1));
        if (multiLine) k.add(new Key(Kind.NEW_LINE, "", 4, 6.5, 2));
        k.add(new Key(Kind.SEND, "", 4, multiLine ? 8.5 : 8, multiLine ? 1.5 : 2));
        if (command) k.replaceAll(key -> new Key(key.kind(), key.text(), key.row() + 1, key.x(), key.w()));
        return List.copyOf(k);
    }

    private static void row(List<Key> k, int row, double x, String chars) {
        for (int i = 0; i < chars.length(); i++) k.add(new Key(Kind.CHAR, String.valueOf(chars.charAt(i)), row, x + i, 1));
    }

    public List<Key> keys() {
        return keys;
    }

    /** How many rows there are right now: one more while typing a command. */
    public int rows() {
        return command ? ROWS + 1 : ROWS;
    }

    public boolean command() {
        return command;
    }

    /** Adds or removes the command row, keeping the selection and thumbs on the same keys. */
    public void setCommand(boolean on) {
        if (on == command) return;
        command = on;
        keys = build(layer, command, multiLine);
        selected = sameKey(selected);
        leftThumb = sameKey(leftThumb);
        rightThumb = sameKey(rightThumb);
        leftY += on ? 1 : -1; // NaN when lifted, and stays so
        rightY += on ? 1 : -1;
    }

    /** Adds or removes the New line key, for signs and books. */
    public void setMultiLine(boolean on) {
        if (on == multiLine) return;
        multiLine = on;
        layOut();
    }

    /** Lays the keys out again, with the selection and thumbs on whatever is in the same spot. */
    private void layOut() {
        keys = build(layer, command, multiLine);
        selected = sameSpot(selected);
        leftThumb = sameSpot(leftThumb);
        rightThumb = sameSpot(rightThumb);
    }

    private Key sameSpot(Key k) {
        return k == null ? null : keyAt(k.centre(), k.row() + 0.5);
    }

    private Key sameKey(Key k) {
        if (k == null) return null;
        for (Key n : keys()) if (same(n, k)) return n;
        return keys().get(0);
    }

    /** The same key, whichever row it's on now. */
    private static boolean same(Key a, Key b) {
        return a.kind() == b.kind() && a.text().equals(b.text()) && a.x() == b.x();
    }

    /** Pressure, as a share of full, that counts as a light press. */
    public void setLightPress(float share) {
        lightPress = share;
    }

    /** Whether a thumb is pressing lightly on this key, ready to click it. */
    public boolean gripped(Key k) {
        return k == leftThumb && !Double.isNaN(lockX[0]) || k == rightThumb && !Double.isNaN(lockX[1]);
    }

    /** Whether this key is being held down. */
    public boolean held(Key k) {
        for (int i = 0; i < lit.length; i++) if (litHeld[i] && lit[i] != null && same(lit[i], k)) return true;
        return false;
    }

    /** How brightly a key is lit from being pressed: 1 while held, fading to 0 after. */
    public double glow(Key k, long nowMs) {
        double g = 0;
        for (int i = 0; i < lit.length; i++) {
            if (lit[i] == null || !same(lit[i], k)) continue;
            g = Math.max(g, litHeld[i] ? 1 : 1 - (nowMs - litAt[i]) / (double) GLOW_MS);
        }
        return Math.max(0, Math.min(1, g));
    }

    private void light(int source, Key k, long nowMs) {
        lit[source] = k;
        litAt[source] = nowMs;
        litHeld[source] = true;
    }

    /** Lights the key a button stands for, while the button is held. */
    private void lightButton(int bit, Kind kind, long nowMs) {
        for (Key k : keys()) {
            if (k.kind() != kind) continue;
            light(2, k, nowMs);
            litButton = bit;
        }
    }

    private void unlight(int source, long nowMs) {
        if (!litHeld[source]) return;
        litHeld[source] = false;
        litAt[source] = nowMs;
    }

    public Layer layer() {
        return layer;
    }

    public boolean shifted() {
        return shift || caps;
    }

    public boolean capsLock() {
        return caps;
    }

    public Key selected() {
        return selected;
    }

    /** The key under the left thumb, or null when it isn't touching. */
    public Key leftThumb() {
        return leftThumb;
    }

    public Key rightThumb() {
        return rightThumb;
    }

    /** {x, y} of a thumb in key widths and rows, or null when it isn't touching. */
    public double[] thumbSpot(boolean right) {
        double x = right ? rightX : leftX, y = right ? rightY : leftY;
        return Double.isNaN(x) ? null : new double[]{x, y};
    }

    /** What a character key types right now, with shift applied. */
    public String typed(Key key) {
        return shifted() ? key.text().toUpperCase(java.util.Locale.ROOT) : key.text();
    }

    /** The key at a spot on the keyboard, in key widths and rows; the nearest one at the edges. */
    public Key keyAt(double x, double y) {
        int row = (int) Math.max(0, Math.min(rows() - 1, Math.floor(y)));
        Key best = null;
        double bestDist = Double.MAX_VALUE;
        for (Key k : keys()) {
            if (k.row() != row) continue;
            if (k.contains(x)) return k;
            double d = Math.abs(k.centre() - x);
            if (d < bestDist) {
                bestDist = d;
                best = k;
            }
        }
        return best;
    }

    /** Whether touching and clicking the trackpads types. */
    public void setPadsEnabled(boolean on) {
        padsEnabled = on;
    }

    /** Takes the current buttons as already held, so the press that opened the keyboard doesn't type. */
    public void reset(ControllerState s) {
        was = s.buttons();
        ltWas = s.leftTriggerValue() > 0.5f;
        rtWas = s.rightTriggerValue() > 0.5f;
        repeatBit = 0;
        repeatWas = repeating(s);
        shift = caps;
        leftThumb = rightThumb = null;
        java.util.Arrays.fill(lockX, Double.NaN);
        java.util.Arrays.fill(lockY, Double.NaN);
        java.util.Arrays.fill(padRepeatAt, 0);
        java.util.Arrays.fill(lit, null);
        java.util.Arrays.fill(litHeld, false);
        // Finished with A last time: don't start there, or the next A finishes at once.
        if (selected != null && selected.kind() == Kind.SEND) selected = keyAt(0.5, rows() - 3.5);
    }

    public void frame(ControllerState s, long nowMs, boolean invertY, Output out) {
        int now = s.buttons();
        int pressed = now & ~was;
        was = now;

        // Shift first, so a key pressed in the same moment as LT comes out capital.
        boolean lt = s.leftTriggerValue() > Control.pressPoint(0.5f, ltWas) || s.pressed(Button.LT_CLICK);
        if (lt && !ltWas) shift = true;
        if (!lt && ltWas && !caps) shift = false;
        ltWas = lt;
        leftThumb = thumb(s, Button.L_PAD_TOUCH, s.leftPadXShare(), s.leftPadYShare(), s.leftPadPressure(), Button.L_PAD_CLICK, invertY, leftThumb, out);
        rightThumb = thumb(s, Button.R_PAD_TOUCH, s.rightPadXShare(), s.rightPadYShare(), s.rightPadPressure(), Button.R_PAD_CLICK, invertY, rightThumb, out);
        padClick(0, leftThumb, Button.L_PAD_CLICK, now, pressed, nowMs, out);
        padClick(1, rightThumb, Button.R_PAD_CLICK, now, pressed, nowMs, out);
        if ((now & litButton) == 0) unlight(2, nowMs);

        // Buttons that repeat while held: moving the selection, deleting, moving the text cursor.
        int repeating = repeating(s);
        int fresh = repeating & ~repeatWas;
        repeatWas = repeating;
        int fire = 0;
        if (fresh != 0) {
            fire = Integer.lowestOneBit(fresh);
            repeatBit = fire;
            repeatAtMs = nowMs + REPEAT_DELAY_MS;
        } else if (repeatBit != 0 && (repeating & repeatBit) != 0) {
            if (nowMs >= repeatAtMs) {
                fire = repeatBit;
                repeatAtMs = nowMs + REPEAT_EVERY_MS;
            }
        } else {
            repeatBit = 0;
        }
        if (fire == Button.DPAD_UP.bit) move(0, -1, out);
        else if (fire == Button.DPAD_DOWN.bit) move(0, 1, out);
        else if (fire == Button.DPAD_LEFT.bit) move(-1, 0, out);
        else if (fire == Button.DPAD_RIGHT.bit) move(1, 0, out);
        else if (fire == Button.X.bit) {
            lightButton(Button.X.bit, Kind.BACKSPACE, nowMs);
            out.backspace();
            out.tapped();
        }
        else if (fire == Button.LB.bit) out.cursor(-1);
        else if (fire == Button.RB.bit) out.cursor(1);

        if (Button.A.in(pressed) && selected != null) {
            light(2, selected, nowMs);
            litButton = Button.A.bit;
            activate(selected, nowMs, out);
            out.tapped();
        }
        if (Button.Y.in(pressed)) {
            lightButton(Button.Y.bit, Kind.SPACE, nowMs);
            out.type(" ");
            out.tapped();
        }
        if (Button.VIEW.in(pressed)) swapLayer();
        boolean rt = s.rightTriggerValue() > Control.pressPoint(0.5f, rtWas) || s.pressed(Button.RT_CLICK);
        if (rt && !rtWas) {
            lightButton(Button.RT_CLICK.bit, Kind.COMPLETE, nowMs);
            out.complete();
        }
        rtWas = rt;
        if (Button.MENU.in(pressed)) out.finish();
        if (Button.B.in(pressed)) out.close();
    }

    /** Types on a pad click. Delete and the suggestion arrows repeat while the click is held. */
    private void padClick(int pad, Key k, Button click, int now, int pressed, long nowMs, Output out) {
        if (!click.in(now) || k == null) {
            padRepeatAt[pad] = 0;
            unlight(pad, nowMs);
        } else if (click.in(pressed)) {
            light(pad, k, nowMs);
            boolean repeats = k.kind() == Kind.BACKSPACE || k.kind() == Kind.UP || k.kind() == Kind.DOWN;
            padRepeatAt[pad] = repeats ? nowMs + REPEAT_DELAY_MS : 0;
            activate(k, nowMs, out);
        } else if (padRepeatAt[pad] != 0 && nowMs >= padRepeatAt[pad]) {
            padRepeatAt[pad] = nowMs + REPEAT_EVERY_MS;
            activate(k, nowMs, out);
        }
    }

    private Key thumb(ControllerState s, Button touch, double px, double py, int pressure, Button click, boolean invertY,
                      Key before, Output out) {
        boolean right = touch == Button.R_PAD_TOUCH;
        int pad = right ? 1 : 0;
        double offset = right ? WIDTH / 2 : 0;
        if (!padsEnabled || !s.pressed(touch)) {
            lockX[pad] = lockY[pad] = Double.NaN;
            if (right) rightX = rightY = Double.NaN;
            else leftX = leftY = Double.NaN;
            return null;
        }
        if (invertY) py = 1 - py;
        double kx = offset + px * WIDTH / 2, ky = py * rows();
        // A press holds on to its key: through the whole click, and until the thumb eases off or slides away.
        boolean locked = !Double.isNaN(lockX[pad]);
        boolean clicked = s.pressed(click);
        float share = pressure / PRESSURE_MAX;
        if (locked && !clicked && (share < lightPress * LET_GO
                || Math.hypot((px - lockX[pad]) * WIDTH / 2, (py - lockY[pad]) * rows()) > ROLL)) {
            lockX[pad] = lockY[pad] = Double.NaN;
            locked = false;
        }
        if (locked && before != null) return before;
        if (right) {
            rightX = kx;
            rightY = ky;
        } else {
            leftX = kx;
            leftY = ky;
        }
        Key k = keyAt(kx, ky);
        if (k != before) {
            out.tick(right ? 1 : -1);
            selected = k;
        }
        if (clicked || share >= lightPress) {
            lockX[pad] = px;
            lockY[pad] = py;
        }
        return k;
    }

    private static int repeating(ControllerState s) {
        return direction(s) | (s.buttons() & (Button.X.bit | Button.LB.bit | Button.RB.bit));
    }

    /** The D-pad, or the left stick pushed past halfway, as one D-pad bit. */
    private static int direction(ControllerState s) {
        int d = s.buttons() & Button.DPAD_BITS;
        if (d != 0) return Integer.lowestOneBit(d);
        float x = s.leftStickX(), y = s.leftStickY();
        if (Math.hypot(x, y) < STICK_MOVE) return 0;
        if (Math.abs(x) > Math.abs(y)) return x > 0 ? Button.DPAD_RIGHT.bit : Button.DPAD_LEFT.bit;
        return y > 0 ? Button.DPAD_UP.bit : Button.DPAD_DOWN.bit;
    }

    void move(int dx, int dy, Output out) {
        List<Key> ks = keys();
        if (selected == null) selected = ks.get(0);
        Key next;
        if (dy != 0) {
            int row = Math.floorMod(selected.row() + dy, rows());
            next = keyAt(selected.centre(), row + 0.5);
        } else {
            List<Key> row = new ArrayList<>();
            for (Key k : ks) if (k.row() == selected.row()) row.add(k);
            int i = Math.max(0, row.indexOf(selected));
            next = row.get(Math.floorMod(i + dx, row.size()));
        }
        if (next != selected) {
            selected = next;
            out.tick(0);
        }
    }

    void activate(Key k, long nowMs, Output out) {
        switch (k.kind()) {
            case CHAR -> {
                out.type(typed(k));
                if (shift && !caps && !ltWas) shift = false;
            }
            case SPACE -> out.type(" ");
            case BACKSPACE -> out.backspace();
            case NEW_LINE -> out.newLine();
            case SEND -> out.finish();
            case LAYER -> swapLayer();
            case UP -> out.suggest(-1);
            case DOWN -> out.suggest(1);
            case COMPLETE -> out.complete();
            case PREVIOUS -> out.previousCommand();
            case SHIFT -> {
                if (caps) {
                    caps = false;
                    shift = false;
                } else if (shift && nowMs - shiftAtMs < CAPS_TAP_MS) {
                    caps = true;
                } else {
                    shift = !shift;
                    shiftAtMs = nowMs;
                }
            }
        }
    }

    private void swapLayer() {
        layer = layer == Layer.LETTERS ? Layer.SYMBOLS : Layer.LETTERS;
        layOut();
    }
}
