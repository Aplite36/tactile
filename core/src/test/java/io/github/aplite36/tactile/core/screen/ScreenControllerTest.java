package io.github.aplite36.tactile.core.screen;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScreenControllerTest {
    /** Each made-up report gets the next sequence number, like real ones. */
    private static int seq;

    static ControllerState state(int buttons, int lx, int ly, int ry, int rt) {
        return new ControllerState(++seq, buttons, 0, rt, lx, ly, 0, ry, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    static ControllerState press(Button... bs) {
        int bits = 0;
        for (Button b : bs) bits |= b.bit;
        return state(bits, 0, 0, 0, 0);
    }

    static final ControllerState IDLE = press();

    /** A 3x2 grid of 18 px slots starting at (100, 100), like a small chest. */
    static class FakeScreen implements ScreenBridge {
        double x = 50, y = 50;
        final List<Slot> slots = new ArrayList<>();
        final List<String> log = new ArrayList<>();
        int ticks;

        FakeScreen(boolean withSlots) {
            if (withSlots) {
                for (int row = 0; row < 2; row++)
                    for (int col = 0; col < 3; col++) slots.add(new Slot(100 + col * 18, 100 + row * 18, 18, 18));
            }
        }

        @Override public int width() { return 480; }
        @Override public int height() { return 270; }
        @Override public double cursorX() { return x; }
        @Override public double cursorY() { return y; }
        @Override public void moveCursor(double nx, double ny) { x = nx; y = ny; }
        @Override public List<Slot> slots() { return slots; }
        @Override public void mouseButton(int b, boolean down, boolean shift) { log.add((shift ? "shift-" : "") + (b == 0 ? "left" : "right") + (down ? "-down" : "-up")); }
        @Override public void scroll(double n) { log.add("scroll" + (n > 0 ? "+" : "-")); }
        @Override public void navigate(Direction d) { log.add("nav-" + d); focused = true; }
        @Override public void activateFocused() { log.add("enter"); }
        @Override public void back() { log.add("back"); }
        @Override public void switchTab(int d) { log.add("tab" + d); }
        @Override public void slotTick() { ticks++; }
        @Override public void clearHover() { log.add("hover-cleared"); x = -1000; y = -1000; }
        boolean focused;
        @Override public boolean hasFocus() { return focused; }
        @Override public void controllerActive() { }
        boolean carrying;
        @Override public boolean carrying() { return carrying; }
        @Override public void drag() { log.add("drag" + (int) ((x - 100) / 18)); }
        @Override public void forgetClick() { log.add("forget"); }
        boolean map;
        double mapX, mapY;
        @Override public boolean hasMap() { return map; }
        @Override public void moveMap(double dx, double dy) { mapX += dx; mapY += dy; }
        boolean pointerOnly;
        @Override public boolean pointerOnly() { return pointerOnly; }
    }

    @Test
    void sticksMoveAMapInsteadOfSelecting() {
        FakeScreen s = new FakeScreen(false);
        s.map = true;
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.frame(state(0, 32767, 0, 0, 0), 0.05, 0);
        assertTrue(s.mapX > 5 && s.mapY == 0, "left stick right looks right");
        c.frame(state(0, 0, 0, -32767, 0), 0.05, 50);
        assertTrue(s.mapY > 5, "right stick down looks down");
        assertTrue(s.log.isEmpty(), "nothing selected or scrolled: " + s.log);
        c.frame(press(Button.DPAD_DOWN), 0.05, 100);
        assertEquals(List.of("nav-DOWN"), s.log, "the D-pad still reaches the buttons");
    }

    @Test
    void aFingerRestingAtThePressPointClicksOnce() {
        FakeScreen s = new FakeScreen(true);
        TactileConfig cfg = new TactileConfig();
        ScreenController c = new ScreenController(s, cfg);
        s.x = 109; s.y = 109;
        int point = Math.round(cfg.triggerThreshold * 32767);
        for (int i = 0; i < 20; i++) c.frame(state(0, 0, 0, 0, point + (i % 2 == 0 ? 400 : -400)), 0.016, i * 16);
        assertEquals(1, s.log.stream().filter("left-down"::equals).count(), "one click: " + s.log);
        c.frame(state(0, 0, 0, 0, point - 3000), 0.016, 400);
        assertEquals("left-up", s.log.get(s.log.size() - 1), "easing off lets go");
    }

    static ControllerState pad(int x, int y, int extraButtons) {
        return new ControllerState(++seq, Button.R_PAD_TOUCH.bit | extraButtons, 0, 0, 0, 0, 0, 0, 0, 0, 0, x, y, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    /**
     * Touches down at (x0, y), rests, then slides to (x1, y) over {@code ms}, one report every 4 ms
     * (the puck's rate). Returns the time after the last report.
     */
    static long swipe(ScreenController c, int x0, int x1, int y0, int y1, long ms, long t) {
        for (int i = 0; i < 6; i++, t += 4) c.frame(pad(x0, y0, 0), 0.004, t);
        int n = (int) Math.max(1, ms / 4);
        for (int i = 1; i <= n; i++, t += 4) {
            c.frame(pad(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, 0), 0.004, t);
        }
        for (int i = 0; i < 20; i++, t += 4) c.frame(pad(x1, y1, 0), 0.004, t);
        return t;
    }

    /** The older stepping stick, with the free inventory pointer off. */
    static TactileConfig stepping() {
        TactileConfig c = new TactileConfig();
        c.menus.stickPointer = false;
        return c;
    }

    @Test
    void stickPointerMovesFreelyAndSlowsOverSlots() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.x = 109; s.y = 109; // over a slot
        c.frame(state(0, 32767, 0, 0, 0), 0.1, 0);
        double overSlot = s.x - 109;
        assertTrue(overSlot > 5 && overSlot < 18, "moves part way, not a whole slot (" + overSlot + ")");
        s.x = 2; s.y = 2; // off the slots
        c.frame(state(0, 32767, 0, 0, 0), 0.1, 100);
        double free = s.x - 2;
        assertTrue(free > overSlot * 1.8, "faster between slots (" + free + " vs " + overSlot + ")");
        c.frame(state(0, 0, 32767, 0, 0), 0.1, 200);
        assertTrue(s.y < 2 || s.y == 0, "stick up moves up");
        c.frame(state(0, 3000, 0, 0, 0), 0.1, 300);
        assertFalse(c.pointerMode(), "the stick pointer isn't the trackpad's mouse pointer");
    }

    @Test
    void leftStickStepsBetweenSlots() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, stepping());
        s.x = 109; s.y = 109;
        c.frame(state(0, 32767, 0, 0, 0), 0.016, 0);
        assertEquals(127, s.x, 0.01, "one step right");
        c.frame(state(0, 32767, 0, 0, 0), 0.016, 100);
        assertEquals(127, s.x, 0.01, "no repeat before the delay");
        c.frame(state(0, 32767, 0, 0, 0), 0.016, 400);
        assertEquals(145, s.x, 0.01, "repeats while held");
        assertEquals(2, s.ticks, "a tick per step");
        c.frame(state(0, 5000, 0, 0, 0), 0.016, 450);
        c.frame(state(0, 0, -32767, 0, 0), 0.016, 500);
        assertEquals(127, s.y, 0.01, "stick down steps down");
        assertFalse(c.pointerMode());
    }

    @Test
    void stickHeldWhenTheScreenOpensWaitsForCentre() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, stepping());
        s.x = 109; s.y = 109;
        c.reset(state(0, 32767, 0, 0, 0));
        c.frame(state(0, 32767, 0, 0, 0), 0.016, 0);
        assertEquals(109, s.x, 0.01, "still walking from before: no step");
        c.frame(IDLE, 0.016, 16);
        c.frame(state(0, 32767, 0, 0, 0), 0.016, 32);
        assertEquals(127, s.x, 0.01);
    }

    @Test
    void trackpadMovesACursorAndClicks() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        long t = 0;
        for (int i = 0; i < 30; i++, t += 4) c.frame(pad(i % 2 == 0 ? 0 : 60, i % 3 == 0 ? 0 : -50, 0), 0.004, t);
        assertEquals(50, s.x, 0.01, "touching down and resting with a little noise doesn't move");
        assertEquals(50, s.y, 0.01);
        t = swipe(c, 0, 6554, 0, 6554, 100, t);
        assertTrue(s.x > 70, "a swipe right moves right (" + s.x + ")");
        assertTrue(s.y < 30, "a swipe up moves up (" + s.y + ")");
        assertTrue(c.pointerMode());
        double x = s.x, y = s.y;
        for (int i = 0; i < 40; i++, t += 4) c.frame(pad(6554 + (i % 2) * 40, 6554 - (i % 3) * 30, 0), 0.004, t);
        assertEquals(x, s.x, 1.0, "a resting finger doesn't drift");
        assertEquals(y, s.y, 1.0);
        c.frame(pad(6554, 6554, Button.R_PAD_CLICK.bit), 0.004, t);
        c.frame(pad(6554, 6554, 0), 0.004, t + 4);
        assertEquals(List.of("left-down", "left-up"), s.log);
    }

    @Test
    void fastSwipesGoFurtherThanSlowOnes() {
        FakeScreen slow = new FakeScreen(true), fast = new FakeScreen(true);
        swipe(new ScreenController(slow, new TactileConfig()), -10000, 10000, 0, 0, 1500, 0);
        swipe(new ScreenController(fast, new TactileConfig()), -10000, 10000, 0, 0, 60, 0);
        double slowMove = slow.x - 50, fastMove = fast.x - 50;
        assertTrue(slowMove > 14, "slow movement still moves (" + slowMove + ")");
        assertTrue(fastMove > slowMove * 2, "fast " + fastMove + " vs slow " + slowMove);
        // A third of the pad slowly is about a thirteenth of the screen width; quickly, about a third.
        assertEquals(480 * 0.305 * 0.35 * 0.7, slowMove, 11);
        assertEquals(480 * 0.305 * 1.4 * 0.7, fastMove, 42);
    }

    @Test
    void framesWithoutANewReportDontMoveTwice() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        long t = swipe(c, 0, 3000, 0, 0, 40, 0);
        ControllerState same = pad(9000, 0, 0);
        c.frame(same, 0.004, t);
        double x = s.x;
        c.frame(same, 0.004, t + 4);
        c.frame(same, 0.004, t + 8);
        assertEquals(x, s.x, 0.0001);
    }

    @Test
    void controllerOpenedInventoryStartsOnASlot() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.Y));
        c.frame(press(Button.Y), 0.016, 0);
        assertEquals(109, s.x, 0.01);
        assertEquals(109, s.y, 0.01);
    }

    @Test
    void dpadJumpsBetweenSlotsWithRepeat() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.x = 109; s.y = 109;
        c.frame(press(Button.DPAD_RIGHT), 0.016, 0);
        assertEquals(127, s.x, 0.01);
        c.frame(press(Button.DPAD_RIGHT), 0.016, 100);
        assertEquals(127, s.x, 0.01, "no repeat before the delay");
        c.frame(press(Button.DPAD_RIGHT), 0.016, 400);
        assertEquals(145, s.x, 0.01, "repeats when held");
        c.frame(IDLE, 0.016, 450);
        c.frame(press(Button.DPAD_DOWN), 0.016, 500);
        assertEquals(127, s.y, 0.01);
        assertEquals(145, s.x, 0.01, "straight down, not diagonal");
        c.frame(IDLE, 0.016, 550);
        c.frame(press(Button.DPAD_DOWN), 0.016, 600);
        assertEquals(127, s.y, 0.01, "nothing further down");
    }

    @Test
    void aDpadDirectionHeldFromBeforeWaitsToBeLetGo() {
        FakeScreen s = new FakeScreen(false);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.DPAD_DOWN));
        for (long t = 0; t < 1000; t += 50) c.frame(press(Button.DPAD_DOWN), 0.05, t);
        assertEquals(List.of("nav-DOWN"), s.log, "only the menu's first selection");
        c.frame(IDLE, 0.05, 1000);
        c.frame(press(Button.DPAD_DOWN), 0.05, 1050);
        assertEquals(List.of("nav-DOWN", "nav-DOWN"), s.log);
    }

    @Test
    void buttonsInAnInventory() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.frame(press(Button.A), 0.016, 0);
        c.frame(press(Button.A), 0.016, 16);
        c.frame(IDLE, 0.016, 32);
        c.frame(press(Button.X), 0.016, 48);
        c.frame(IDLE, 0.016, 64);
        c.frame(press(Button.Y), 0.016, 80);
        c.frame(IDLE, 0.016, 96);
        c.frame(state(0, 0, 0, 0, 32767), 0.016, 112);
        c.frame(IDLE, 0.016, 128);
        c.frame(press(Button.RB), 0.016, 144);
        c.frame(press(Button.B), 0.016, 160);
        assertEquals(List.of("left-down", "left-up", "right-down", "right-up", "shift-left-down", "shift-left-up",
                "forget", "left-down", "forget", "left-up", "tab1", "back"), s.log);
    }

    @Test
    void holdingADirectionCountsItsRepeats() {
        List<Integer> held = new ArrayList<>();
        FakeScreen s = new FakeScreen(false) {
            @Override public void navigateHeld(Direction d, int repeats) { held.add(repeats); }
        };
        ScreenController c = new ScreenController(s, new TactileConfig());
        for (long t = 0; t < 600; t += 10) c.frame(press(Button.DPAD_RIGHT), 0.01, t);
        c.frame(IDLE, 0.01, 600);
        c.frame(press(Button.DPAD_RIGHT), 0.01, 610);
        assertEquals(List.of("nav-RIGHT", "nav-RIGHT"), s.log, "a press moves once");
        assertEquals(List.of(1, 2, 3), held);
    }

    @Test
    void menusSelectWithStickAndDpad() {
        FakeScreen s = new FakeScreen(false);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.frame(press(Button.DPAD_DOWN), 0.016, 0);
        c.frame(IDLE, 0.016, 16);
        c.frame(state(0, 0, -32767, 0, 0), 0.016, 32);
        c.frame(IDLE, 0.016, 48);
        c.frame(press(Button.A), 0.016, 64);
        c.frame(IDLE, 0.016, 80);
        assertEquals(List.of("nav-DOWN", "nav-DOWN", "enter"), s.log);
        s.log.clear();
        long t = swipe(c, 0, 3000, 0, 0, 40, 96);
        c.frame(pad(3000, 0, Button.A.bit), 0.016, t);
        c.frame(IDLE, 0.016, t + 16);
        assertEquals(List.of("left-down", "left-up"), s.log, "after using the trackpad, A clicks");
        s.log.clear();
        c.frame(press(Button.DPAD_UP), 0.016, t + 32);
        assertEquals(List.of("hover-cleared", "nav-UP"), s.log, "back to selecting");
    }

    @Test
    void rightStickScrolls() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        for (int i = 0; i < 10; i++) c.frame(state(0, 0, 0, 32767, 0), 0.05, i * 50L);
        long ups = s.log.stream().filter("scroll+"::equals).count();
        assertTrue(ups >= 4 && ups <= 5, ups + " notches in half a second");
    }

    @Test
    void heldButtonsFromBeforeTheScreenDontCount() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.Y));
        c.frame(press(Button.Y), 0.016, 0);
        assertTrue(s.log.isEmpty(), "the Y that opened the inventory doesn't quick-move");
    }

    @Test
    void aHeldIntoANewScreenDoesNotClick() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.A)); // A on "Close" in the quick menu brings back the inventory
        c.frame(press(Button.A), 0.016, 0);
        c.frame(press(Button.A), 0.016, 16);
        assertTrue(s.log.isEmpty(), "no click on the restored inventory: " + s.log);
        c.frame(IDLE, 0.016, 32);
        c.frame(press(Button.A), 0.016, 48);
        assertEquals(List.of("left-down"), s.log);
    }

    @Test
    void diagonalStickNoiseDoesNotRace() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, stepping());
        s.x = 109; s.y = 127;
        c.frame(state(0, 23500, 23000, 0, 0), 0.016, 0); // a little more right than up
        int steps = s.ticks;
        for (int i = 1; i < 10; i++) {
            boolean flip = i % 2 == 0;
            c.frame(state(0, flip ? 23500 : 23000, flip ? 23000 : 23500, 0, 0), 0.016, i * 16L);
        }
        assertEquals(steps, s.ticks, "wobbling around 45 degrees isn't a stream of presses");
    }

    @Test
    void menuOpenedWithTheControllerStartsWithAButtonSelected() {
        FakeScreen s = new FakeScreen(false);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.MENU));
        c.frame(press(Button.MENU), 0.016, 0);
        c.frame(IDLE, 0.016, 16);
        c.frame(press(Button.A), 0.016, 32);
        assertEquals(List.of("nav-DOWN", "enter"), s.log);
    }

    @Test
    void trackpadResumesWhereItWasAfterSelecting() {
        FakeScreen s = new FakeScreen(false);
        ScreenController c = new ScreenController(s, new TactileConfig());
        long t = swipe(c, 0, 3000, 0, 0, 40, 0);
        double x = s.x;
        c.frame(press(Button.DPAD_DOWN), 0.016, t);
        c.frame(IDLE, 0.016, t + 16);
        swipe(c, 0, 1500, 0, 0, 40, t + 32);
        assertTrue(s.x > x && s.x < x + 40, "carries on from " + x + ", not the corner (" + s.x + ")");
    }

    private static final int FULL = 32767;

    private static ControllerState r2(int buttons) {
        return state(buttons, 0, 0, 0, FULL);
    }

    @Test
    void r2SpreadsFromTheSlotItsOnAndNeverDoubleClicks() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.carrying = true;
        s.x = 109; s.y = 109;
        c.frame(r2(0), 0.004, 0);
        assertEquals(List.of("forget", "left-down", "forget", "drag0"), s.log);
        s.log.clear();
        c.frame(r2(Button.DPAD_RIGHT.bit), 0.004, 4);
        assertEquals(List.of("drag1"), s.log);
        s.log.clear();
        c.frame(IDLE, 0.004, 8);
        assertEquals(List.of("left-up"), s.log);
    }

    @Test
    void aFastMoveSpreadsOverEverySlotItPasses() {
        FakeScreen s = new FakeScreen(true);
        TactileConfig config = new TactileConfig();
        config.menus.stickPointerSpeed = 8;
        ScreenController c = new ScreenController(s, config);
        s.carrying = true;
        s.x = 109; s.y = 109;
        c.frame(r2(0), 0.004, 0);
        s.log.clear();
        c.frame(state(0, FULL, 0, 0, FULL), 0.045, 45);
        assertTrue(s.x > 136, "crossed two slots in one frame (" + s.x + ")");
        assertEquals(List.of("drag1", "drag2"), s.log);
    }

    @Test
    void r2WithAnEmptyHandPicksUpThenSpreadsOnceItMoves() {
        FakeScreen s = new FakeScreen(true) {
            @Override public void mouseButton(int b, boolean down, boolean shift) {
                super.mouseButton(b, down, shift);
                carrying = true;
            }
        };
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.x = 109; s.y = 109;
        c.frame(r2(0), 0.004, 0);
        c.frame(r2(0), 0.004, 4);
        assertEquals(List.of("forget", "left-down", "forget"), s.log, "a tap only picks up");
        s.log.clear();
        c.frame(r2(Button.DPAD_RIGHT.bit), 0.004, 8);
        assertEquals(List.of("left-up", "forget", "left-down", "forget", "drag0", "drag1"), s.log);
        assertEquals(127, s.x, 0.01);
    }

    @Test
    void aIsStillAnOrdinaryClick() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.x = 109; s.y = 109;
        c.frame(press(Button.A), 0.004, 0);
        c.frame(IDLE, 0.004, 4);
        assertEquals(List.of("left-down", "left-up"), s.log);
    }

    @Test
    void dpadScrollsAListAtItsEdge() {
        FakeScreen s = new FakeScreen(false) {
            @Override public double scrollList(Direction d) {
                log.add("scroll-list");
                slots.set(0, new Slot(100, 80, 80, 20, false)); // the row it was on, now one up
                slots.set(1, new Slot(100, 100, 80, 20, false));
                return 20;
            }
        };
        s.slots.add(new ScreenBridge.Slot(100, 100, 80, 20, false));
        s.slots.add(new ScreenBridge.Slot(300, 300, 18, 18));
        ScreenController c = new ScreenController(s, new TactileConfig());
        s.x = 140; s.y = 110;
        c.frame(press(Button.DPAD_DOWN), 0.004, 0);
        assertEquals(List.of("scroll-list"), s.log);
        assertEquals(110, s.y, 0.01, "lands on the next row, which is where the last one was");
    }

    @Test
    void xHeldAsAnInventoryOpensDoesntPickUpHalf() {
        FakeScreen s = new FakeScreen(true);
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.X));
        c.frame(press(Button.X), 0.016, 0);
        assertFalse(s.log.contains("right-down"), "" + s.log);
        c.frame(press(), 0.016, 16);
        c.frame(press(Button.X), 0.016, 32);
        assertTrue(s.log.contains("right-down"), "a fresh press still does");
    }

    @Test
    void dpadHeldAsAMenuOpensDoesntStep() {
        FakeScreen s = new FakeScreen(false);
        s.focused = true;
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press(Button.DPAD_DOWN));
        for (int t = 0; t < 1000; t += 16) c.frame(press(Button.DPAD_DOWN), 0.016, t);
        assertEquals(List.of(), s.log);
        c.frame(press(), 0.016, 1000);
        c.frame(press(Button.DPAD_DOWN), 0.016, 1016);
        assertEquals(List.of("nav-DOWN"), s.log);
    }

    @Test
    void padClickWithTheCursorOffScreenLeavesTheSelectionAlone() {
        FakeScreen s = new FakeScreen(false);
        s.focused = true;
        s.x = s.y = -1000;
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.reset(press());
        c.frame(press(Button.R_PAD_CLICK), 0.016, 0);
        c.frame(press(), 0.016, 16);
        assertFalse(s.log.contains("left-down"), "nothing is under it: " + s.log);
        assertFalse(c.pointerMode());
        c.frame(press(Button.A), 0.016, 32);
        assertEquals(List.of("enter"), s.log, "A presses what's selected");
    }

    @Test
    void withNothingToSelectTheDpadAndStickMoveACursor() {
        FakeScreen s = new FakeScreen(false);
        s.pointerOnly = true;
        s.x = s.y = -1000;
        ScreenController c = new ScreenController(s, new TactileConfig());
        c.frame(press(Button.DPAD_RIGHT), 0.016, 0);
        assertEquals(240 + ScreenController.POINTER_STEP, s.x, 0.01, "one step from the middle");
        assertEquals(135, s.y, 0.01);
        assertTrue(c.pointerMode(), "with the cursor showing");
        c.frame(press(), 0.016, 16);
        double before = s.y;
        for (int t = 32; t < 232; t += 16) c.frame(state(0, 0, -32767, 0, 0), 0.016, t);
        assertTrue(s.y > before + 20, "the stick moves it down: " + s.y);
        assertTrue(c.pointerMode());
        c.frame(press(), 0.016, 240);
        c.frame(press(Button.A), 0.016, 256);
        c.frame(press(), 0.016, 272);
        assertEquals(List.of("left-down", "left-up"), s.log, "A clicks, and nothing was navigated");
    }
}
