package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrackpadsTest {
    @org.junit.jupiter.api.BeforeEach
    void withParkedFeatures() {
        io.github.aplite36.tactile.core.config.Parked.on = true;
    }

    @org.junit.jupiter.api.AfterEach
    void parkAgain() {
        io.github.aplite36.tactile.core.config.Parked.on = false;
    }

    private static int seq;

    /** A report with the left pad touched at x (0..1), or the right pad at (x, y). */
    static ControllerState leftPad(int extra, double x) {
        int raw = (int) Math.round(x * 65535 - 32768);
        return new ControllerState(++seq, Button.L_PAD_TOUCH.bit | Button.L_GRIP.bit | extra, 0, 0, 0, 0, 0, 0,
                raw, 0, 500, 0, 0, 0, 0, 0, 0, 16384, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    static ControllerState rightPad(boolean touched, double x, double y) {
        int rx = (int) Math.round(x * 65535 - 32768), ry = (int) Math.round(y * 65535 - 32768);
        return new ControllerState(++seq, (touched ? Button.R_PAD_TOUCH.bit : 0) | Button.L_GRIP.bit, 0, 0, 0, 0, 0, 0,
                0, 0, 0, rx, ry, 500, 0, 0, 0, 16384, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    @Test
    void stripStepsOneSlotPerSpacing() {
        HotbarStrip s = new HotbarStrip();
        assertEquals(0, s.sample(true, 0.30, 0.1));
        assertEquals(0, s.sample(true, 0.31, 0.1));
        assertEquals(0, s.sample(true, 0.33, 0.1), "landing wobble is skipped");
        assertEquals(0, s.sample(true, 0.40, 0.1));
        assertEquals(1, s.sample(true, 0.44, 0.1));
        assertEquals(2, s.sample(true, 0.66, 0.1));
        assertEquals(-1, s.sample(true, 0.50, 0.1));
        assertEquals(0, s.sample(false, 0, 0.1));
        assertEquals(0, s.sample(true, 0.9, 0.1), "lifting and landing elsewhere doesn't jump");
    }

    @Test
    void stripOnTheLeftPadScrollsTheHotbarWithATick() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        int[] ticks = new int[1];
        GameBridge counting = new DelegatingGame(game) {
            @Override
            public void hapticTick() {
                ticks[0]++;
            }
        };
        GameplayController gc = new GameplayController(counting, new TactileConfig());
        for (double x = 0.2; x <= 0.55; x += 0.01) gc.frame(leftPad(0, x), 0.01);
        long next = game.presses.stream().filter(a -> a == Action.HOTBAR_NEXT).count();
        assertEquals(3, next, "a slide of about three spacings moves three slots");
        assertEquals(3, ticks[0]);
        game.presses.clear();
        // Clicking the pad (radial menu) doesn't scroll.
        for (double x = 0.2; x <= 0.55; x += 0.01) gc.frame(leftPad(Button.L_PAD_CLICK.bit, x), 0.01);
        assertTrue(game.presses.isEmpty());
    }

    @Test
    void radialSlicesGoClockwiseFromTheTop() {
        assertEquals(-1, RadialMenu.slice(0.1, 0.1));
        assertEquals(0, RadialMenu.slice(0, 1));
        assertEquals(2, RadialMenu.slice(1, 0));
        assertEquals(4, RadialMenu.slice(0, -1));
        assertEquals(6, RadialMenu.slice(-1, 0));
        assertEquals(1, RadialMenu.slice(0.7, 0.7));
        assertEquals(7, RadialMenu.slice(-0.7, 0.7));
    }

    @Test
    void trackballTurnsWhileSlidingAndGlidesAfter() {
        TrackballCamera t = new TrackballCamera();
        double[] out = new double[2];
        double total = 0;
        long ms = 0;
        for (double x = 0.3; x <= 0.6001; x += 0.03, ms += 14) {
            t.sample(true, x, 0.5, ms, 1);
            total += t.frame(0.014, 0.5, out)[0];
        }
        // The first two readings are landing wobble, so the slide counts from 0.33.
        // Smoothing trails a slide this fast (two pads a second) by a little, and the glide makes up for it.
        assertEquals(0.27 * 180, total, 12, "sliding a share of the pad turns about that share of 180 degrees");
        t.sample(false, 0, 0, ms, 1);
        double glide = 0;
        for (int i = 0; i < 200; i++) glide += t.frame(0.01, 0.5, out)[0];
        assertTrue(glide > 5, "letting go mid-slide keeps turning a little (" + glide + ")");
        assertEquals(0, t.frame(0.01, 0.5, out)[0], 1e-9, "and then stops");
    }

    @Test
    void noGlideStopsAtOnce() {
        TrackballCamera t = new TrackballCamera();
        double[] out = new double[2];
        long ms = 0;
        for (double x = 0.3; x <= 0.6001; x += 0.03, ms += 14) {
            t.sample(true, x, 0.5, ms, 1);
            t.frame(0.014, 0, out);
        }
        t.sample(false, 0, 0, ms, 1);
        double glide = 0;
        for (int i = 0; i < 100; i++) glide += t.frame(0.01, 0, out)[0];
        assertTrue(glide < 3, "glide 0 barely coasts (" + glide + ")");
    }

    @Test
    void trackballIsOffByDefaultAndTurnsTheCameraWhenOn() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        GameplayController gc = new GameplayController(game, c);
        for (double x = 0.3; x <= 0.6; x += 0.03) gc.frame(rightPad(true, x, 0.5), 0.014);
        assertEquals(0, game.yaw, 1e-6);
        c.trackpads.trackball = true;
        for (double x = 0.3; x <= 0.6; x += 0.03) gc.frame(rightPad(true, x, 0.5), 0.014);
        assertTrue(game.yaw > 21, "sliding right turns right (" + game.yaw + ")");
    }

    /** A report with the right pad touched at (x, y), y up, and the right stick tilted or touched. */
    static ControllerState padAndStick(int bits, double x, double y, int stickX) {
        int rx = (int) Math.round(x * 65535 - 32768), ry = (int) Math.round(y * 65535 - 32768);
        return new ControllerState(++seq, bits | Button.L_GRIP.bit, 0, 0, 0, 0, stickX, 0,
                0, 0, 0, rx, ry, 500, 0, 0, 0, 16384, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    private static final int PAD = Button.R_PAD_TOUCH.bit, THUMB_ON_STICK = Button.R_STICK_TOUCH.bit;

    private InputTest.FakeGame game;

    private GameplayController aiming() {
        io.github.aplite36.tactile.core.config.Parked.on = false; // on its own, without the parked features
        TactileConfig c = new TactileConfig();
        c.trackpads.trackball = true;
        c.bindings.put(Control.R_PAD_CLICK, Action.INVENTORY.id());
        game = new InputTest.FakeGame();
        return new GameplayController(game, c);
    }

    private static void swipe(GameplayController gc, int bits, int stickX) {
        for (double x = 0.3; x <= 0.6; x += 0.03) gc.frame(padAndStick(bits, x, 0.5, stickX), 0.014);
    }

    @Test
    void swipingUpLooksUpAndInvertFlipsIt() {
        GameplayController gc = aiming();
        for (double y = 0.3; y <= 0.6; y += 0.03) gc.frame(padAndStick(PAD, 0.5, y, 0), 0.014);
        assertTrue(game.pitch < -21, "up is negative pitch (" + game.pitch + ")");
        TactileConfig c = new TactileConfig();
        c.trackpads.trackball = true;
        c.camera.invertY = true;
        game = new InputTest.FakeGame();
        gc = new GameplayController(game, c);
        for (double y = 0.3; y <= 0.6; y += 0.03) gc.frame(padAndStick(PAD, 0.5, y, 0), 0.014);
        assertTrue(game.pitch > 21, "inverted (" + game.pitch + ")");
    }

    @Test
    void aRestingThumbHoldsTheCameraStill() {
        GameplayController gc = aiming();
        for (int i = 0; i < 300; i++) gc.frame(padAndStick(PAD, 0.5 + 0.003 * Math.sin(i), 0.5 + 0.003 * Math.cos(i * 1.7), 0), 0.004);
        assertEquals(0, game.yaw, 1e-6);
        assertEquals(0, game.pitch, 1e-6);
    }

    @Test
    void thePadIsIgnoredWhileTheThumbIsOnTheStick() {
        GameplayController gc = aiming();
        gc.frame(padAndStick(THUMB_ON_STICK, 0, 0, 0), 0.014);
        swipe(gc, PAD | THUMB_ON_STICK, 0);
        swipe(gc, PAD, 0);
        assertEquals(0, game.yaw, 1e-6, "a touch that began on the stick stays ignored until it lifts");
        gc.frame(padAndStick(0, 0, 0, 0), 0.014);
        swipe(gc, PAD, 0);
        assertTrue(game.yaw > 21, "after lifting, a new swipe works (" + game.yaw + ")");
    }

    @Test
    void tiltingTheStickTurnsOnlyByTheStickAndStopsTheGlide() {
        InputTest.FakeGame stickOnly = new InputTest.FakeGame();
        GameplayController plain = new GameplayController(stickOnly, new TactileConfig());
        swipe(plain, 0, 20000);
        GameplayController gc = aiming();
        swipe(gc, PAD, 20000);
        assertEquals(stickOnly.yaw, game.yaw, 1e-4, "the pad adds nothing to the stick");

        gc = aiming();
        swipe(gc, PAD, 0);
        gc.frame(padAndStick(0, 0, 0, 0), 0.014); // lifted: gliding
        gc.frame(padAndStick(0, 0, 0, -20000), 0.0001);
        double at = game.yaw;
        for (int i = 0; i < 20; i++) gc.frame(padAndStick(0, 0, 0, 0), 0.014);
        assertEquals(at, game.yaw, 1e-6, "moving the stick stops a glide for good");
    }

    @Test
    void aGrazeOfTheStickDoesNotEndASwipe() {
        GameplayController gc = aiming();
        swipe(gc, PAD, 0);
        double before = game.yaw;
        for (double x = 0.6; x <= 0.8; x += 0.03) gc.frame(padAndStick(PAD | THUMB_ON_STICK, x, 0.5, 0), 0.014);
        assertTrue(game.yaw > before + 15, "still turning");
    }

    @Test
    void aPressOfThePadIsIgnoredToo() {
        int press = PAD | Button.R_PAD_CLICK.bit;
        GameplayController gc = aiming();
        gc.tick(padAndStick(press, 0.5, 0.5, 20000), 0);
        gc.tick(padAndStick(press, 0.5, 0.5, 0), 50);
        assertTrue(game.presses.isEmpty(), "pressed while steering: " + game.presses);
        gc.tick(padAndStick(0, 0.5, 0.5, 0), 100);
        gc.tick(padAndStick(press, 0.5, 0.5, 0), 150);
        assertEquals(1, game.presses.size(), "pressed on purpose");
    }

    @Test
    void radialDefaultsAreEightAndRepairKeepsEight() {
        TactileConfig c = new TactileConfig();
        assertEquals(8, c.trackpads.radial.size());
        c.trackpads.radial.remove(0);
        c.trackpads.radial.set(0, "nonsense");
        c.repair();
        assertEquals(8, c.trackpads.radial.size());
        assertEquals(Action.NONE.id(), c.trackpads.radial.get(0));
        assertEquals(Action.NONE.id(), c.action(Control.L_PAD_CLICK));
    }

    /** Passes everything to a FakeGame; tests override what they want to watch. */
    static class DelegatingGame implements GameBridge {
        final InputTest.FakeGame g;

        DelegatingGame(InputTest.FakeGame g) {
            this.g = g;
        }

        @Override public boolean screenOpen() { return g.screenOpen(); }
        @Override public void setMovement(float r, float f) { g.setMovement(r, f); }
        @Override public void setHeld(String a, boolean d) { g.setHeld(a, d); }
        @Override public void press(String a) { g.press(a); }
        @Override public void turn(float y, float p) { g.turn(y, p); }
        @Override public boolean canPause() { return g.canPause(); }
    }

    /** As the game drives it: while a menu is open only tick runs. */
    @Test
    void aMenuForgetsTheThumbOnTheHotbarStrip() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        GameplayController gc = new GameplayController(game, new TactileConfig());
        for (int i = 0; i < 4; i++) gc.frame(leftPad(0, 0.2), 0.01);
        game.screen = true;
        gc.tick(leftPad(0, 0.2), 0);
        game.screen = false;
        gc.tick(leftPad(0, 0.8), 50);
        for (int i = 0; i < 4; i++) gc.frame(leftPad(0, 0.8), 0.01);
        assertTrue(game.presses.isEmpty(), "landing elsewhere after a menu doesn't change slot: " + game.presses);
    }

    @Test
    void aMenuStopsTheTrackballsGlide() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        c.trackpads.trackball = true;
        c.trackpads.trackballGlide = 1;
        GameplayController gc = new GameplayController(game, c);
        for (double x = 0.2; x < 0.8; x += 0.05) gc.frame(rightPad(true, x, 0.5), 0.01);
        gc.frame(rightPad(false, 0.8, 0.5), 0.01);
        float before = game.yaw;
        gc.frame(rightPad(false, 0.8, 0.5), 0.01);
        assertNotEquals(before, game.yaw, "it was gliding");
        game.screen = true;
        gc.tick(rightPad(false, 0.8, 0.5), 0);
        game.screen = false;
        float after = game.yaw;
        gc.frame(rightPad(false, 0.8, 0.5), 0.01);
        assertEquals(after, game.yaw, "still after the menu");
    }

    @Test
    void losingTheControllerForgetsTheHotbarStrip() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        GameplayController gc = new GameplayController(game, new TactileConfig());
        for (int i = 0; i < 4; i++) gc.frame(leftPad(0, 0.2), 0.01);
        gc.reset();
        for (int i = 0; i < 4; i++) gc.frame(leftPad(0, 0.8), 0.01);
        assertTrue(game.presses.isEmpty(), "" + game.presses);
    }
}
