package io.github.aplite36.tactile.core.screen;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OnScreenKeyboardTest {
    static final class Log implements OnScreenKeyboard.Output {
        final StringBuilder text = new StringBuilder();
        final List<String> events = new ArrayList<>();
        int ticks;

        public void type(String t) { text.append(t); }
        public void backspace() { if (text.length() > 0) text.setLength(text.length() - 1); events.add("bs"); }
        public void cursor(int dir) { events.add("cursor" + dir); }
        public void complete() { events.add("tab"); }
        public void newLine() { events.add("newLine"); }
        public void finish() { events.add("finish"); }
        public void close() { events.add("close"); }
        public void tick(int side) { ticks++; events.add("tick" + side); }
        public void suggest(int dir) { events.add("suggest" + dir); }
        public void previousCommand() { events.add("previous"); }
    }

    static ControllerState buttons(Button... bs) {
        int bits = 0;
        for (Button b : bs) bits |= b.bit;
        return state(bits, 0, 0, 0, 0, 0);
    }

    static ControllerState state(int bits, int lpx, int lpy, int rpx, int rpy, int lt) {
        return new ControllerState(0, bits, lt, 0, 0, 0, 0, 0, lpx, lpy, 0, rpx, rpy, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    /** Raw pad value for a share 0..1 across the pad. */
    static int raw(double share) {
        return (int) Math.round(share * 65535 - 32768);
    }

    @Test
    void everyRowIsTenKeysWide() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        k.setCommand(true);
        assertEquals(OnScreenKeyboard.ROWS + 1, k.rows());
        assertEquals(10, k.keys().stream().filter(x -> x.row() == 0).mapToDouble(OnScreenKeyboard.Key::w).sum(), 1e-9);
        k.setCommand(false);
        for (int row = 0; row < OnScreenKeyboard.ROWS; row++) {
            double end = 0;
            for (OnScreenKeyboard.Key key : k.keys()) if (key.row() == row) end = Math.max(end, key.x() + key.w());
            assertEquals(row == 2 ? 9.5 : 10, end, 1e-9, "row " + row);
        }
    }

    @Test
    void rightPadClickTypesTheKeyUnderTheThumb() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        // h sits at x 5.5..6.5 on row 2: on the right pad, a fifth of the way across.
        int x = raw(1.0 / 5), y = raw(1 - 2.5 / 5); // pad Y grows upwards
        k.frame(state(Button.R_PAD_TOUCH.bit, 0, 0, x, y, 0), 0, false, out);
        assertEquals("h", k.rightThumb().text());
        assertEquals(1, out.ticks);
        k.frame(state(Button.R_PAD_TOUCH.bit | Button.R_PAD_CLICK.bit, 0, 0, x, y, 0), 10, false, out);
        assertEquals("h", out.text.toString());
    }

    @Test
    void sendFinishesLikeMenuAndNewLineIsItsOwnKey() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        assertTrue(k.keys().stream().noneMatch(x -> x.kind() == OnScreenKeyboard.Kind.NEW_LINE), "only where there are lines");
        k.setMultiLine(true);
        assertEquals("q", k.selected().text());
        assertEquals(10, k.keys().stream().filter(x -> x.row() == 4).mapToDouble(OnScreenKeyboard.Key::w).sum(), 1e-9);
        for (OnScreenKeyboard.Kind kind : List.of(OnScreenKeyboard.Kind.NEW_LINE, OnScreenKeyboard.Kind.SEND)) {
            k.activate(k.keys().stream().filter(x -> x.kind() == kind).findFirst().orElseThrow(), 0, out);
        }
        assertEquals(List.of("newLine", "finish"), out.events);
    }

    @Test
    void leftPadCoversTheLeftHalf() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(state(Button.L_PAD_TOUCH.bit | Button.L_PAD_CLICK.bit, raw(0.05), raw(1 - 0.3), 0, 0, 0), 0, false, out);
        assertEquals("q", out.text.toString());
    }

    @Test
    void aTypesTheSelectionAndMenuFinishes() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(buttons(Button.DPAD_RIGHT), 0, false, out);
        k.frame(buttons(), 10, false, out);
        k.frame(buttons(Button.A), 20, false, out);
        assertEquals("w", out.text.toString());
        assertFalse(out.events.contains("finish"));
        k.frame(buttons(), 30, false, out);
        k.frame(buttons(Button.MENU), 40, false, out);
        assertTrue(out.events.contains("finish"));
    }

    @Test
    void heldButtonsAtOpenDontType() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(buttons(Button.A));
        k.frame(buttons(Button.A), 0, false, out);
        assertEquals("", out.text.toString());
    }

    @Test
    void shortcuts() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(buttons(Button.Y), 0, false, out);
        k.frame(buttons(), 10, false, out);
        assertEquals(" ", out.text.toString());
        k.frame(buttons(Button.X), 20, false, out);
        assertEquals("", out.text.toString());
        k.frame(buttons(Button.X), 20 + OnScreenKeyboard.REPEAT_DELAY_MS + 1, false, out);
        assertEquals(2, out.events.stream().filter("bs"::equals).count(), "holding X repeats");
        k.frame(buttons(Button.LB), 1000, false, out);
        k.frame(buttons(Button.RB), 1010, false, out);
        k.frame(buttons(Button.B), 1020, false, out);
        assertTrue(out.events.containsAll(List.of("cursor-1", "cursor1", "close")));
    }

    @Test
    void ltHoldsShiftAndShiftKeyIsOneShot() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(state(Button.A.bit, 0, 0, 0, 0, 32767), 0, false, out);
        k.frame(state(0, 0, 0, 0, 0, 32767), 10, false, out);
        k.frame(state(Button.A.bit, 0, 0, 0, 0, 32767), 20, false, out);
        k.frame(state(0, 0, 0, 0, 0, 0), 30, false, out);
        k.frame(state(Button.A.bit, 0, 0, 0, 0, 0), 40, false, out);
        assertEquals("QQq", out.text.toString());

        OnScreenKeyboard.Key shift = k.keys().stream().filter(x -> x.kind() == OnScreenKeyboard.Kind.SHIFT).findFirst().orElseThrow();
        k.activate(shift, 1000, out);
        k.frame(buttons(), 1010, false, out);
        k.frame(buttons(Button.A), 1020, false, out);
        k.frame(buttons(), 1030, false, out);
        k.frame(buttons(Button.A), 1040, false, out);
        assertEquals("QQqQq", out.text.toString());

        k.activate(shift, 2000, out);
        k.activate(shift, 2100, out);
        assertTrue(k.capsLock(), "double tap is caps lock");
    }

    @Test
    void viewSwapsToSymbols() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(buttons(Button.VIEW), 0, false, out);
        assertEquals(OnScreenKeyboard.Layer.SYMBOLS, k.layer());
        k.frame(buttons(), 10, false, out);
        k.frame(buttons(Button.A), 20, false, out);
        assertEquals("!", out.text.toString());
    }

    @Test
    void movingUpAndDownKeepsTheColumn() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.move(0, 1, out); // q -> a
        assertEquals("a", k.selected().text());
        k.move(0, 1, out); // a -> shift (x 0..1.5)
        assertEquals(OnScreenKeyboard.Kind.SHIFT, k.selected().kind());
        k.move(0, -3, out); // wraps to the number row
        assertEquals("1", k.selected().text());
    }

    @Test
    void aFingerRestingAtThePressPointHoldsShift() {
        Log out = new Log();
        OnScreenKeyboard k = new OnScreenKeyboard();
        k.frame(state(0, 0, 0, 0, 0, 16800), 0, false, out);
        k.frame(state(0, 0, 0, 0, 0, 16000), 10, false, out);
        assertTrue(k.shifted(), "a shaking finger still holds it");
        k.frame(state(0, 0, 0, 0, 0, 13000), 20, false, out);
        assertFalse(k.shifted(), "easing off lets go");
    }

    static ControllerState rightPad(int bits, double x, double y, int pressure) {
        return new ControllerState(0, bits | Button.R_PAD_TOUCH.bit, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                raw(x), raw(1 - y), pressure, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    @Test
    void aRollingThumbTypesTheKeyItPressed() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(rightPad(0, 0.45, 0.5, 1000), 0, false, out);
        assertEquals("j", k.rightThumb().text());
        k.frame(rightPad(0, 0.45, 0.5, 9000), 10, false, out);   // pressing lightly holds j
        assertTrue(k.gripped(k.rightThumb()));
        k.frame(rightPad(Button.R_PAD_CLICK.bit, 0.55, 0.55, 30000), 20, false, out); // rolled over k as it clicked
        assertEquals("j", out.text.toString());
        k.frame(rightPad(0, 0.55, 0.55, 1000), 30, false, out);  // eased off: free again
        assertEquals("k", k.rightThumb().text());
    }

    @Test
    void aFirmSlideStillMovesBetweenKeys() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(rightPad(0, 0.2, 0.5, 9000), 0, false, out);
        k.frame(rightPad(0, 0.6, 0.5, 9000), 10, false, out);
        assertEquals("k", k.rightThumb().text());
    }

    @Test
    void ticksComeFromTheThumbThatMoved() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(state(Button.L_PAD_TOUCH.bit, raw(0.1), raw(0.5), 0, 0, 0), 0, false, out);
        k.frame(rightPad(0, 0.2, 0.5, 0), 10, false, out);
        assertEquals(List.of("tick-1", "tick1"), out.events);
    }

    @Test
    void pressedKeysLightUpThenFade() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(rightPad(Button.R_PAD_CLICK.bit, 0.2, 0.5, 30000), 0, false, out);
        OnScreenKeyboard.Key h = k.rightThumb();
        assertTrue(k.held(h));
        assertEquals(1, k.glow(h, 500));
        k.frame(rightPad(0, 0.2, 0.5, 0), 1000, false, out);
        assertFalse(k.held(h));
        assertEquals(0.5, k.glow(h, 1000 + OnScreenKeyboard.GLOW_MS / 2), 0.01);
        assertEquals(0, k.glow(h, 1000 + OnScreenKeyboard.GLOW_MS));
    }

    @Test
    void theCommandRowKeepsTheThumbOnItsKeyAndHasTheCommandKeys() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(rightPad(Button.R_PAD_CLICK.bit, 0.2, 0.5, 30000), 0, false, out);
        k.setCommand(true);
        k.frame(rightPad(Button.R_PAD_CLICK.bit, 0.2, 0.5, 30000), 10, false, out);
        assertEquals("h", k.rightThumb().text());
        assertEquals("h", out.text.toString());
        for (OnScreenKeyboard.Key key : k.keys()) if (key.row() == 0) k.activate(key, 20, out);
        assertEquals("h~^@_:", out.text.toString());
        assertTrue(out.events.containsAll(List.of("previous", "suggest-1", "suggest1", "tab")));
    }

    @Test
    void holdingAClickOnDeleteRepeats() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        ControllerState del = rightPad(Button.R_PAD_CLICK.bit, 0.9, 0.7, 30000);
        k.frame(del, 0, false, out);
        k.frame(del, OnScreenKeyboard.REPEAT_DELAY_MS, false, out);
        k.frame(del, OnScreenKeyboard.REPEAT_DELAY_MS + OnScreenKeyboard.REPEAT_EVERY_MS, false, out);
        assertEquals(3, out.events.stream().filter("bs"::equals).count());
    }

    @Test
    void twoRepeatingButtonsHeldTogetherDontRunAway() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        for (int i = 0; i < 60; i++) k.frame(buttons(Button.X, Button.LB), i * 16, false, out);
        long deletes = out.events.stream().filter("bs"::equals).count();
        long moves = out.events.stream().filter("cursor-1"::equals).count();
        assertTrue(deletes + moves <= 10, deletes + " deletes and " + moves + " moves in a second");
    }

    @Test
    void inputsHeldAtOpenDontActUntilPressedAgain() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(buttons(Button.DPAD_DOWN, Button.X));
        for (int i = 0; i < 60; i++) k.frame(buttons(Button.DPAD_DOWN, Button.X), i * 16, false, out);
        assertEquals(List.of(), out.events);
        k.frame(buttons(), 1000, false, out);
        k.frame(buttons(Button.X), 1016, false, out);
        assertTrue(out.events.contains("bs"));
    }

    @Test
    void shiftHeldAsTheKeyboardClosesIsntKept() {
        OnScreenKeyboard k = new OnScreenKeyboard();
        Log out = new Log();
        k.reset(ControllerState.NEUTRAL);
        k.frame(state(0, 0, 0, 0, 0, 32767), 0, false, out);
        assertTrue(k.shifted());
        k.reset(ControllerState.NEUTRAL);
        assertFalse(k.shifted());
    }

    @Test
    void openingAgainNeverStartsOnTheKeyThatFinishes() {
        for (boolean command : new boolean[]{false, true}) {
            OnScreenKeyboard k = new OnScreenKeyboard();
            k.setCommand(command);
            long t = 0;
            for (int i = 0; i < 20 && k.selected().kind() != OnScreenKeyboard.Kind.SEND; i++) {
                boolean last = k.selected().row() == k.rows() - 1;
                k.frame(buttons(last ? Button.DPAD_RIGHT : Button.DPAD_DOWN), t += 50, false, new Log());
                k.frame(buttons(), t += 50, false, new Log());
            }
            assertEquals(OnScreenKeyboard.Kind.SEND, k.selected().kind());
            k.reset(buttons());
            assertEquals("q", k.selected().text());
        }
    }
}
