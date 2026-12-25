package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GyroTest {
    @org.junit.jupiter.api.BeforeEach
    void withParkedFeatures() {
        io.github.aplite36.tactile.core.config.Parked.on = true;
    }

    @org.junit.jupiter.api.AfterEach
    void parkAgain() {
        io.github.aplite36.tactile.core.config.Parked.on = false;
    }

    private static int seq;
    private static final float LSB_PER_DPS = 32768f / 2000f;
    private static final int ONE_G = 16384;

    /** A report with the given rotation (degrees a second) and gravity (in g, controller axes). */
    static ControllerState imu(int buttons, double gx, double gy, double gz, double ax, double ay, double az) {
        return imu(buttons, 0, 0, gx, gy, gz, ax, ay, az);
    }

    static ControllerState imu(int buttons, int rx, int ry, double gx, double gy, double gz, double ax, double ay, double az) {
        return new ControllerState(++seq, buttons, 0, 0, 0, 0, rx, ry, 0, 0, 0, 0, 0, 0, 0,
                (int) Math.round(ax * ONE_G), (int) Math.round(ay * ONE_G), (int) Math.round(az * ONE_G),
                (int) Math.round(gx * LSB_PER_DPS), (int) Math.round(gy * LSB_PER_DPS), (int) Math.round(gz * LSB_PER_DPS),
                false, 0, 0, 0, 0, -1);
    }

    static final int GRIPS = Button.L_GRIP.bit | Button.R_GRIP.bit;

    @Test
    void stillControllerSetsItsOwnZero() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        GyroAim g = new GyroAim();
        for (int t = 0; t <= 1200; t += 14) g.observe(imu(0, 0.5, -0.3, 1.2, 0, 0, 1), t, cfg);
        assertEquals(1.2, cfg.biasZ, 0.05);
        assertEquals(0.5, cfg.biasX, 0.05);
        assertEquals(-0.3, cfg.biasY, 0.05);
    }

    @Test
    void movingNeverCountsAsZero() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        GyroAim g = new GyroAim();
        for (int t = 0; t <= 3000; t += 14) g.observe(imu(0, 0, 0, 3 * Math.sin(t / 50.0), 0, 0, 1), t, cfg);
        assertEquals(0, cfg.biasZ, 1e-6);
    }

    @Test
    void manualCalibrationReportsBack() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.autoCalibrate = false;
        GyroAim g = new GyroAim();
        boolean[] result = new boolean[2];
        g.calibrate(0, ok -> {
            result[0] = true;
            result[1] = ok;
        });
        assertTrue(g.calibrating());
        for (int t = 0; t <= 1700; t += 14) g.observe(imu(0, 0, 0, 2.0, 0, 0, 1), t, cfg);
        assertTrue(result[0] && result[1]);
        assertEquals(2.0, cfg.biasZ, 0.05);
        assertFalse(g.calibrating());
    }

    private static float[] turn(GyroAim g, TactileConfig.Gyro cfg, ControllerState s) {
        g.observe(s, 0, cfg);
        float[] out = new float[2];
        // Several frames so smoothing settles; return the last frame scaled to one second.
        for (int i = 0; i < 20; i++) g.frame(s, 0.01, 72, cfg, out);
        out[0] *= 100;
        out[1] *= 100;
        return out;
    }

    @Test
    void turningLeftTurnsLeftAndTiltingUpLooksUp() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.sensitivity = 1;
        float[] left = turn(new GyroAim(), cfg, imu(0, 0, 0, 90, 0, 0, 1));
        assertEquals(-90, left[0], 1);
        assertEquals(0, left[1], 0.5);
        float[] up = turn(new GyroAim(), cfg, imu(0, 60, 0, 0, 0, 0, 1));
        assertEquals(-60, up[1], 1, "tilting the far edge up looks up");
        cfg.invertPitch = true;
        assertEquals(60, turn(new GyroAim(), cfg, imu(0, 60, 0, 0, 0, 0, 1))[1], 1);
    }

    @Test
    void playerSpaceYawFollowsGravity() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.sensitivity = 1;
        // Held upright (gravity along the controller's Y) and turned about that axis: still a left turn.
        float[] upright = turn(new GyroAim(), cfg, imu(0, 0, 90, 0, 0, 1, 0));
        assertEquals(-90, upright[0], 1);
        cfg.playerSpace = false;
        float[] local = turn(new GyroAim(), cfg, imu(0, 0, 90, 0, 0, 1, 0));
        assertEquals(0, local[0], 0.5, "without player space only the Z axis turns");
    }

    @Test
    void sensitivityAndVerticalRatioScale() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.sensitivity = 3;
        cfg.verticalRatio = 0.5f;
        float[] out = turn(new GyroAim(), cfg, imu(0, 40, 0, 40, 0, 0, 1));
        assertEquals(-120, out[0], 2);
        assertEquals(-60, out[1], 2);
    }

    @Test
    void slowShakeIsSmoothedFastMovesAreNot() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.sensitivity = 1;
        GyroAim g = new GyroAim();
        float[] out = new float[2];
        // A single fast frame goes straight through.
        g.observe(imu(0, 0, 0, 100, 0, 0, 1), 0, cfg);
        g.frame(imu(0, 0, 0, 100, 0, 0, 1), 0.01, 72, cfg, out);
        assertEquals(-1.0, out[0], 0.01);
        // Slow jitter back and forth: much smaller than the raw jitter.
        GyroAim s = new GyroAim();
        double total = 0;
        for (int i = 0; i < 40; i++) {
            double v = (i % 2 == 0) ? 2 : -2;
            s.frame(imu(0, 0, 0, v, 0, 0, 1), 0.01, 72, cfg, out);
            total = Math.max(total, Math.abs(out[0]));
        }
        assertTrue(total < 0.02 * 0.6, "jitter shrinks (" + total + ")");
    }

    @Test
    void sensorNoiseDoesNotCreep() {
        TactileConfig.Gyro cfg = new TactileConfig.Gyro();
        cfg.sensitivity = 1;
        float[] out = turn(new GyroAim(), cfg, imu(0, 0, 0, 0.2, 0, 0, 1));
        assertTrue(Math.abs(out[0]) < 0.2 * 0.5, "tiny readings are tightened (" + out[0] + ")");
    }

    // Gameplay: modes, hold button, flick stick.

    @Test
    void gyroIsOffUntilEnabledThenFollowsTheGrips() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        GameplayController gc = new GameplayController(game, c);
        ControllerState turning = imu(GRIPS, 0, 0, 90, 0, 0, 1);
        gc.tick(turning, 0);
        gc.frame(turning, 0.05);
        assertEquals(0, game.yaw, 1e-6, "gyro starts off");
        c.gyro.enabled = true;
        gc.frame(turning, 0.05);
        assertTrue(game.yaw < -5, "with both grips held it aims (" + game.yaw + ")");
        float before = game.yaw;
        ControllerState oneGrip = imu(Button.L_GRIP.bit, 0, 0, 90, 0, 0, 1);
        gc.frame(oneGrip, 0.05);
        assertEquals(before, game.yaw, 1e-6, "one grip isn't enough");
    }

    @Test
    void stickTouchAlwaysAndToggleModes() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        c.gyro.enabled = true;
        GameplayController gc = new GameplayController(game, c);
        c.gyro.mode = TactileConfig.GyroMode.STICK_TOUCH;
        assertFalse(gc.gyroActive(imu(GRIPS, 0, 0, 0, 0, 0, 1)));
        assertTrue(gc.gyroActive(imu(Button.R_STICK_TOUCH.bit, 0, 0, 0, 0, 0, 1)));
        c.gyro.mode = TactileConfig.GyroMode.ALWAYS;
        assertTrue(gc.gyroActive(imu(0, 0, 0, 0, 0, 0, 1)));

        c.gyro.mode = TactileConfig.GyroMode.TOGGLE;
        c.bindings.put(Control.R4, Action.GYRO_TOGGLE.id());
        ControllerState idle = imu(GRIPS, 0, 0, 0, 0, 0, 1);
        assertFalse(gc.gyroActive(idle));
        gc.tick(imu(GRIPS | Button.R4.bit, 0, 0, 0, 0, 0, 1), 0);
        gc.tick(idle, 50);
        assertTrue(gc.gyroActive(idle), "the toggle button turns it on");
        assertTrue(game.presses.isEmpty(), "the toggle isn't sent to the game");
    }

    @Test
    void holdButtonFlipsTheGyro() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        c.gyro.enabled = true;
        c.gyro.mode = TactileConfig.GyroMode.ALWAYS;
        c.bindings.put(Control.R5, Action.GYRO_HOLD.id());
        GameplayController gc = new GameplayController(game, c);
        ControllerState held = imu(GRIPS | Button.R5.bit, 0, 0, 0, 0, 0, 1);
        gc.tick(held, 0);
        assertFalse(gc.gyroActive(held), "holding it pauses an always-on gyro, to re-centre your hands");
        ControllerState released = imu(GRIPS, 0, 0, 0, 0, 0, 1);
        gc.tick(released, 50);
        assertTrue(gc.gyroActive(released));
    }

    @Test
    void flickStickFacesWhereTheStickPoints() {
        FlickStick f = new FlickStick();
        double total = 0;
        for (int i = 0; i < 20; i++) total += f.frame(1, 0, 0.01, 100);
        assertEquals(90, total, 0.01, "a flick right turns a quarter turn right");
        // Rotating the stick round to straight down, while held, turns another quarter.
        for (int a = 90; a <= 180; a += 10) {
            double r = Math.toRadians(a);
            total += f.frame(Math.sin(r), Math.cos(r), 0.01, 100);
        }
        assertEquals(180, total, 0.5);
        // Letting go does nothing more.
        total += f.frame(0, 0, 0.01, 100);
        assertEquals(180, total, 0.5);
        // A flick down-left turns around the short way.
        double back = 0;
        for (int i = 0; i < 20; i++) back += f.frame(-0.71, -0.71, 0.01, 100);
        assertEquals(-135, back, 0.5);
    }

    @Test
    void flickTakesTimeButNotLong() {
        FlickStick f = new FlickStick();
        double first = f.frame(0, -1, 0.016, 100);
        assertTrue(Math.abs(first) > 10 && Math.abs(first) < 180, "the first frame starts the turn (" + first + ")");
    }

    @Test
    void flickStickReplacesTheStickCamera() {
        InputTest.FakeGame game = new InputTest.FakeGame();
        TactileConfig c = new TactileConfig();
        c.camera.flickStick = true;
        GameplayController gc = new GameplayController(game, c);
        ControllerState up = imu(GRIPS, 0, 32767, 0, 0, 0, 0, 0, 1);
        for (int i = 0; i < 10; i++) gc.frame(up, 0.02);
        assertEquals(0, game.yaw, 0.01, "pointing straight up keeps facing ahead");
        assertEquals(0, game.pitch, 0.01, "and never pitches");
    }
}
