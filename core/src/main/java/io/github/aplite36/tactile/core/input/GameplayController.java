package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;

import java.util.EnumSet;
import java.util.Set;

/**
 * Turns controller state into game input. {@link #tick} runs once per game tick for
 * movement and buttons; {@link #frame} runs every rendered frame for the camera, so turning
 * stays smooth at any frame rate.
 *
 * <p>Held keys are only written when they change, so a keyboard and mouse keep working
 * alongside the controller.
 */
public final class GameplayController {
    /** Stick travel (after shaping) where camera acceleration starts building. */
    static final double ACCEL_START = 0.9;
    /** Seconds at full stick until the camera turns at its fastest. */
    private static final double ACCEL_SECONDS = 0.5;

    private final GameBridge game;
    private TactileConfig config;

    private final Set<Control> down = EnumSet.noneOf(Control.class);
    private final Set<Control> wasDown = EnumSet.noneOf(Control.class);
    private final BindingEngine engine = new BindingEngine();
    private final BindingEngine.Output output = new BindingEngine.Output() {
        @Override
        public void press(String action) {
            Action a = Action.builtin(action);
            if (a == Action.GYRO_TOGGLE) gyroToggled = !gyroToggled;
            else game.press(action);
        }

        @Override
        public void setHeld(String action, boolean down) {
            Action a = Action.builtin(action);
            if (a == Action.SNEAK) {
                if (config.movement.sneakMode == TactileConfig.SneakMode.TOGGLE) {
                    if (down) sneakToggled = !sneakToggled;
                } else {
                    sneakByButton = down;
                }
            } else if (a == Action.SPRINT) {
                sprintByButton = down;
            } else if (a == Action.GYRO_HOLD) {
                gyroHold = down;
            } else {
                game.setHeld(action, down);
            }
        }
    };
    private boolean sneakByButton, sprintByButton, sneakHeld, sprintHeld;
    /** Controls held when a menu closed; they count again once released. */
    private final Set<Control> ignored = EnumSet.noneOf(Control.class);
    private boolean screenWasOpen;
    private final SprintDetector sprint = new SprintDetector();
    private final float[] shaped = new float[2];
    private boolean sneakToggled;
    private boolean moving;
    private final SetDownDetector setDown = new SetDownDetector();
    private boolean wasSetDown;
    /** Seconds the camera stick has been near full, for acceleration. */
    private double accelSeconds;
    private final GyroAim gyro = new GyroAim();
    private final FlickStick flick = new FlickStick();
    private boolean gyroToggled, gyroHold, gyroWasActive;
    private double reportRateHz;
    private final float[] gyroTurn = new float[2];
    private final HotbarStrip strip = new HotbarStrip();
    private final TrackballCamera trackball = new TrackballCamera();
    private final RightPadGuard rightPad = new RightPadGuard();
    private final double[] trackballTurn = new double[2];
    private int lastPadSeq = Integer.MIN_VALUE;
    static final double PAD_SPAN = 65535.0;
    /** Seconds of frames so far, as the trackball's clock. */
    private double frameClock;

    public GameplayController(GameBridge game, TactileConfig config) {
        this.game = game;
        this.config = config;
    }

    public void setConfig(TactileConfig config) {
        this.config = config;
    }

    public void tick(ControllerState s, long nowMs) {
        tick(s, nowMs, java.util.Set.of());
    }

    /** {@code presses} are the buttons pressed since the last tick: one already up again still counts for this tick. */
    public void tick(ControllerState s, long nowMs, java.util.Set<Control> presses) {
        TactileConfig c = config;
        gyro.observe(s, nowMs, c.gyro);
        wasDown.clear();
        wasDown.addAll(down);
        down.clear();
        for (Control control : Control.values()) {
            float point = Control.pressPoint(c.triggerThreshold, wasDown.contains(control) || ignored.contains(control));
            if (control.isDown(s, point) || presses.contains(control)) down.add(control);
        }
        if (!game.screenOpen()) {
            rightPad.update(s, c.camera.deadZone);
            if (rightPad.ignoring()) down.remove(Control.R_PAD_CLICK);
        }

        if (game.screenOpen()) {
            // ScreenController handles screens.
            screenWasOpen = true;
            releaseAll();
            resetCamera();
            return;
        }
        // A button that closed a menu (B, Menu, Steam) is still held for a moment afterwards.
        // Ignore anything held when the menu closed until it's let go, so it doesn't also
        // drop an item or reopen the menu.
        if (screenWasOpen) {
            screenWasOpen = false;
            ignored.addAll(down);
        }
        ignored.retainAll(down);
        down.removeAll(ignored);

        // Put down: let go of everything, and optionally pause. Picking it up carries on.
        boolean already = setDown.isDown();
        if (!presses.isEmpty()) setDown.reset();
        boolean isSetDown = setDown.update(s, nowMs);
        if (isSetDown && !already && c.grip.pauseWhenSetDown && game.canPause()) game.press(Action.PAUSE.id());
        if (isSetDown && c.grip.releaseWhenSetDown) {
            if (!wasSetDown) {
                wasSetDown = true;
                releaseAll();
            }
            return;
        }
        wasSetDown = false;

        TactileConfig.Movement m = c.movement;
        StickMath.shape(s.leftStickX(), s.leftStickY(), m.deadZone, StickMath.OUTER_ZONE, 1f, shaped);
        float right = shaped[0], forward = shaped[1];
        if (right != 0 || forward != 0 || moving) {
            game.setMovement(right, forward);
            moving = right != 0 || forward != 0;
        }

        // Only a press ends toggled sneak, so it mustn't outlive the setting or its button.
        if (m.sneakMode != TactileConfig.SneakMode.TOGGLE || !bound(c, Action.SNEAK)) sneakToggled = false;
        engine.tick(down, c, output);
        boolean stickSprint = switch (m.sprintMode) {
            case DOUBLE_FLICK -> sprint.update(forward, nowMs, m.doubleFlickMs);
            case FULL_FORWARD -> forward >= SprintDetector.FULL;
            case BUTTON -> false;
        };
        boolean wantSneak = m.sneakMode == TactileConfig.SneakMode.TOGGLE ? sneakToggled : sneakByButton;
        boolean wantSprint = sprintByButton || stickSprint;
        if (wantSneak != sneakHeld) {
            game.setHeld(Action.SNEAK.id(), wantSneak);
            sneakHeld = wantSneak;
        }
        if (wantSprint != sprintHeld) {
            game.setHeld(Action.SPRINT.id(), wantSprint);
            sprintHeld = wantSprint;
        }
    }

    /** Per-frame camera turn: right stick (or flick stick) and gyro. {@code dtSeconds} is the time since the last frame. */
    public void frame(ControllerState s, double dtSeconds) {
        if (game.screenOpen() || wasSetDown) {
            resetCamera();
            return;
        }
        double dt = Math.min(dtSeconds, 0.1);
        if (dt <= 0) return;
        TactileConfig.Camera cam = config.camera;
        float yaw = 0, pitch = 0;
        if (cam.flickStick && Parked.on) {
            accelSeconds = 0;
            yaw += (float) flick.frame(s.rightStickX(), s.rightStickY(), dt, cam.flickMs);
        } else {
            flick.reset();
            StickMath.shape(s.rightStickX(), s.rightStickY(), cam.deadZone, StickMath.OUTER_ZONE, cam.curve, shaped);
            if (shaped[0] == 0 && shaped[1] == 0) {
                accelSeconds = 0;
            } else {
                double mult = 1;
                if (cam.acceleration && Math.hypot(shaped[0], shaped[1]) > ACCEL_START) {
                    accelSeconds += dt;
                    double t = Math.min(1, accelSeconds / ACCEL_SECONDS);
                    mult = 1 + (cam.accelerationMax - 1) * t * t;
                } else {
                    accelSeconds = 0;
                }
                yaw += (float) (shaped[0] * cam.yawSpeed * mult * dt);
                float p = (float) (-shaped[1] * cam.pitchSpeed * dt);
                pitch += cam.invertY ? -p : p;
            }
        }
        TactileConfig.Trackpads pads = config.trackpads;
        rightPad.update(s, cam.deadZone);
        boolean stickInUse = Math.hypot(s.rightStickX(), s.rightStickY()) > cam.deadZone;
        // The stick takes over from the pad at once, stopping any glide too.
        boolean ball = pads.trackball && !rightPad.ignoring() && !stickInUse;
        frameClock += dt;
        if (s.seq() != lastPadSeq) {
            lastPadSeq = s.seq();
            // Pressing the pad (for the radial menu) mustn't also nudge the hotbar.
            boolean stripTouch = pads.hotbarStrip && s.pressed(Button.L_PAD_TOUCH) && !s.pressed(Button.L_PAD_CLICK);
            int steps = strip.sample(stripTouch, (s.leftPadX() + 32768) / PAD_SPAN, pads.stripSpacing);
            for (int i = 0; i < Math.abs(steps); i++) {
                game.press(steps > 0 ? Action.HOTBAR_NEXT.id() : Action.HOTBAR_PREVIOUS.id());
                game.hapticTick();
            }
            double py = 1 - s.rightPadYShare(); // the trackball wants y up-positive
            if (cam.invertY) py = 1 - py;
            trackball.sample(ball && s.pressed(Button.R_PAD_TOUCH), (s.rightPadX() + 32768) / PAD_SPAN,
                    py, Math.round(frameClock * 1000), pads.trackballSpeed * TactileConfig.PAD_BASE);
        }
        if (ball) {
            trackball.frame(dt, pads.trackballGlide, trackballTurn);
            yaw += (float) trackballTurn[0];
            pitch += (float) trackballTurn[1];
        } else {
            trackball.reset();
        }
        if (gyroActive(s)) {
            gyroWasActive = true;
            gyro.frame(s, dt, reportRateHz, config.gyro, gyroTurn);
            yaw += gyroTurn[0];
            pitch += gyroTurn[1];
        } else {
            stopGyro();
        }
        if (yaw != 0 || pitch != 0) game.turn(yaw, pitch);
    }

    private static boolean bound(TactileConfig c, Action a) {
        for (Control control : Control.values()) if (c.action(control).equals(a.id())) return true;
        return false;
    }

    /** Whether the right trackpad is being ignored because the thumb is on the right stick. */
    public boolean rightPadIgnored() {
        return rightPad.ignoring();
    }

    /** Whether the gyro aims right now, from its mode and the hold button. */
    public boolean gyroActive(ControllerState s) {
        TactileConfig.Gyro g = config.gyro;
        if (!g.enabled || !Parked.on) return false;
        boolean on = switch (g.mode) {
            case GRIPS -> s.pressed(Button.L_GRIP) && s.pressed(Button.R_GRIP);
            case STICK_TOUCH -> s.pressed(Button.R_STICK_TOUCH);
            case TOGGLE -> gyroToggled;
            case ALWAYS -> true;
        };
        return on != gyroHold;
    }

    /** Forgets where thumbs were and any glide, so nothing carries on after a menu or a lost controller. */
    private void resetCamera() {
        stopGyro();
        flick.reset();
        strip.reset();
        trackball.reset();
        rightPad.reset();
        accelSeconds = 0;
    }

    private void stopGyro() {
        if (gyroWasActive) {
            gyro.resetMotion();
            gyroWasActive = false;
        }
    }

    /** The controller's measured report rate, for gyro smoothing. 0 if not known. */
    public void setReportRate(double hz) {
        reportRateHz = hz;
    }

    /** Re-zero the gyro: hold still or set it down. {@code done} gets whether it worked. */
    public void calibrateGyro(long nowMs, java.util.function.Consumer<Boolean> done) {
        gyro.calibrate(nowMs, done);
    }

    public boolean gyroCalibrating() {
        return gyro.calibrating();
    }

    /** True while the controller is put down and its input is ignored. */
    public boolean isSetDown() {
        return wasSetDown;
    }

    /** Lets go of everything, e.g. when the controller disconnects. */
    public void releaseAll() {
        engine.releaseAll(output);
        sneakByButton = sprintByButton = false;
        gyroHold = false;
        if (sneakHeld) game.setHeld(Action.SNEAK.id(), false);
        if (sprintHeld) game.setHeld(Action.SPRINT.id(), false);
        sneakHeld = sprintHeld = false;
        if (moving) {
            game.setMovement(0, 0);
            moving = false;
        }
        sprint.reset();
    }

    /** Ends toggled sneak, as Minecraft does for its own toggles when the player dies or leaves. */
    public void forgetSneak() {
        sneakToggled = false;
    }

    /** Called when the controller goes away: also forgets toggles. */
    public void reset() {
        releaseAll();
        sneakToggled = false;
        gyroToggled = false;
        resetCamera();
        down.clear();
        wasDown.clear();
        ignored.clear();
        screenWasOpen = true; // whatever is down when it comes back was pressed for something else
        setDown.reset();
        wasSetDown = false;
    }
}
