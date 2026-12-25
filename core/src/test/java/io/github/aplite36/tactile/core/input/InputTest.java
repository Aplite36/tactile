package io.github.aplite36.tactile.core.input;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InputTest {
    @org.junit.jupiter.api.AfterEach
    void parkAgain() {
        io.github.aplite36.tactile.core.config.Parked.on = false;
    }

    static ControllerState state(int buttons, int lx, int ly, int rx, int ry, int lt, int rt) {
        return new ControllerState(0, buttons, lt, rt, lx, ly, rx, ry, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    static ControllerState stick(float x, float y) {
        return state(0, Math.round(x * 32767), Math.round(y * 32767), 0, 0, 0, 0);
    }

    static ControllerState buttons(Button... bs) {
        int bits = 0;
        for (Button b : bs) bits |= b.bit;
        return state(bits, 0, 0, 0, 0, 0, 0);
    }

    static class FakeGame implements GameBridge {
        boolean screen;
        float right, forward;
        final Set<Action> held = EnumSet.noneOf(Action.class);
        final List<Action> presses = new ArrayList<>();
        float yaw, pitch;

        @Override public boolean screenOpen() { return screen; }
        @Override public void setMovement(float r, float f) { right = r; forward = f; }
        final Set<String> keysHeld = new java.util.HashSet<>();
        final List<String> keyPresses = new ArrayList<>();
        @Override public void setHeld(String id, boolean d) {
            Action a = Action.builtin(id);
            if (a == null) { if (d) keysHeld.add(id); else keysHeld.remove(id); return; }
            if (d) held.add(a); else held.remove(a);
        }
        @Override public void press(String id) {
            Action a = Action.builtin(id);
            if (a == null) keyPresses.add(id); else presses.add(a);
        }
        @Override public void turn(float y, float p) { yaw += y; pitch += p; }
        boolean pausable;
        @Override public boolean canPause() { return pausable; }
    }

    static ControllerState gripped(ControllerState s) {
        return new ControllerState(s.seq(), s.buttons() | Button.L_GRIP.bit | Button.R_GRIP.bit,
                s.leftTrigger(), s.rightTrigger(), s.leftX(), s.leftY(), s.rightX(), s.rightY(),
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    @Test
    void puttingTheControllerDownLetsGoAndCanPause() {
        FakeGame g = new FakeGame();
        g.pausable = true;
        TactileConfig c = new TactileConfig();
        c.grip.pauseWhenSetDown = true;
        GameplayController gc = new GameplayController(g, c);
        gc.tick(gripped(state(Button.RT_CLICK.bit, 0, 0, 0, 0, 0, 32767)), 0);
        assertTrue(g.held.contains(Action.ATTACK));
        gc.tick(state(0, 0, 0, 0, 0, 0, 0), 100);
        gc.tick(state(0, 0, 0, 0, 0, 0, 0), 300);
        assertFalse(gc.isSetDown(), "a moment without grips isn't putting it down");
        gc.tick(state(0, 0, 0, 0, 0, 0, 0), 600);
        assertTrue(gc.isSetDown());
        assertTrue(g.held.isEmpty());
        assertEquals(List.of(Action.PAUSE), g.presses, "pauses once");
        gc.tick(state(0, 0, 0, 0, 0, 0, 0), 700);
        assertEquals(1, g.presses.size());
        gc.tick(gripped(state(0, 0, 0, 0, 0, 0, 0)), 800);
        assertFalse(gc.isSetDown(), "picking it up ends it");
    }

    @Test
    void pausingWhenPutDownWorksWithoutLettingGo() {
        FakeGame g = new FakeGame();
        g.pausable = true;
        TactileConfig c = new TactileConfig();
        c.grip.pauseWhenSetDown = true;
        c.grip.releaseWhenSetDown = false;
        GameplayController gc = new GameplayController(g, c);
        for (long t = 0; t < 2000; t += 50) gc.tick(state(0, 0, 0, 0, 0, 0, 0), t);
        assertEquals(List.of(Action.PAUSE), g.presses, "pauses once");
    }

    @Test
    void aStillControllerWithAThumbOnAStickIsntPutDown() {
        FakeGame g = new FakeGame();
        GameplayController gc = new GameplayController(g, new TactileConfig());
        for (long t = 0; t < 2000; t += 50) gc.tick(buttons(Button.L_STICK_TOUCH), t);
        assertFalse(gc.isSetDown());
    }

    @Test
    void cameraAccelerationBuildsUpAtFullStick() {
        FakeGame plain = new FakeGame(), fast = new FakeGame();
        TactileConfig off = new TactileConfig(), on = new TactileConfig();
        on.camera.acceleration = true;
        GameplayController a = new GameplayController(plain, off), b = new GameplayController(fast, on);
        ControllerState full = state(0, 0, 0, 32767, 0, 0, 0);
        for (int i = 0; i < 100; i++) {
            a.frame(full, 0.01);
            b.frame(full, 0.01);
        }
        assertEquals(off.camera.yawSpeed, plain.yaw, 1);
        assertTrue(fast.yaw > plain.yaw * 1.5, fast.yaw + " vs " + plain.yaw);
        assertEquals(450, fast.yaw, 5, "twice as fast after half a second");
        float before = fast.yaw;
        b.frame(state(0, 0, 0, 16000, 0, 0, 0), 0.01);
        b.frame(state(0, 0, 0, 16000, 0, 0, 0), 0.01);
        float halfStep = fast.yaw - before;
        assertTrue(halfStep < on.camera.yawSpeed * 0.02, "easing off resets it");
    }

    @Test
    void deadZoneRemovesRestingDrift() {
        float[] out = new float[2];
        StickMath.shape(0.03f, 0.05f, 0.12f, 0.95f, 1, out);
        assertArrayEquals(new float[]{0, 0}, out);
        StickMath.shape(0, 1, 0.12f, 0.95f, 1, out);
        assertEquals(1, out[1], 1e-6);
        StickMath.shape(0, 0.535f, 0.12f, 0.95f, 1, out);
        assertEquals(0.5, out[1], 0.01);
        StickMath.shape(0.7071f, 0.7071f, 0.1f, 0.95f, 2, out);
        assertEquals(out[0], out[1], 1e-6, "direction kept");
        StickMath.shape(0, 0.525f, 0.1f, 0.95f, 2, out);
        assertEquals(0.25, out[1], 0.01, "quadratic curve");
    }

    @Test
    void doubleFlickStartsAndStopsSprint() {
        SprintDetector d = new SprintDetector();
        assertFalse(d.update(1, 0, 350));
        assertFalse(d.update(0.2f, 100, 350));
        assertTrue(d.update(1, 200, 350), "second flick within window");
        assertTrue(d.update(0.7f, 400, 350), "easing off a little keeps sprint");
        assertFalse(d.update(0.3f, 500, 350), "letting go stops it");
    }

    @Test
    void slowSecondPushDoesNotSprint() {
        SprintDetector d = new SprintDetector();
        d.update(1, 0, 350);
        d.update(0, 100, 350);
        assertFalse(d.update(1, 600, 350));
        assertFalse(d.update(1, 650, 350), "holding forward alone never sprints");
    }

    @Test
    void walkingAndDefaultButtons() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        c.tick(stick(0, 0.5f), 0);
        assertTrue(g.forward > 0.3 && g.forward < 0.6, "analog walking speed: " + g.forward);
        c.tick(buttons(Button.A), 50);
        assertEquals(0, g.forward, "stick released");
        assertTrue(g.held.contains(Action.JUMP));
        c.tick(buttons(), 100);
        assertFalse(g.held.contains(Action.JUMP));
        c.tick(buttons(Button.RB), 150);
        c.tick(buttons(Button.RB), 200);
        c.tick(buttons(Button.Y), 250);
        assertEquals(List.of(Action.HOTBAR_NEXT, Action.INVENTORY), g.presses, "one press per push");
    }

    @Test
    void triggersAttackAndUse() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        c.tick(state(0, 0, 0, 0, 0, 5000, 0), 0);
        assertFalse(g.held.contains(Action.USE), "light touch below threshold");
        c.tick(state(0, 0, 0, 0, 0, 20000, 30000), 50);
        assertTrue(g.held.containsAll(Set.of(Action.USE, Action.ATTACK)));
        c.tick(buttons(), 100);
        assertTrue(g.held.isEmpty());
    }

    @Test
    void aFingerRestingAtThePressPointAttacksOnce() {
        List<Boolean> attacks = new ArrayList<>();
        FakeGame g = new FakeGame() {
            @Override public void setHeld(String id, boolean d) {
                if (id.equals(Action.ATTACK.id())) attacks.add(d);
            }
        };
        TactileConfig cfg = new TactileConfig();
        GameplayController c = new GameplayController(g, cfg);
        int point = Math.round(cfg.triggerThreshold * 32767);
        for (int i = 0; i < 20; i++) c.tick(state(0, 0, 0, 0, 0, 0, point + (i % 2 == 0 ? 400 : -400)), i * 50);
        assertEquals(List.of(true), attacks, "a shaking finger is one press");
        c.tick(state(0, 0, 0, 0, 0, 0, point - 3000), 1000);
        assertEquals(List.of(true, false), attacks, "easing off lets go");
    }

    @Test
    void sneakHoldAndToggle() {
        FakeGame g = new FakeGame();
        TactileConfig cfg = new TactileConfig();
        GameplayController c = new GameplayController(g, cfg);
        c.tick(buttons(Button.L3), 0);
        assertTrue(g.held.contains(Action.SNEAK));
        c.tick(buttons(), 50);
        assertFalse(g.held.contains(Action.SNEAK));

        cfg.movement.sneakMode = TactileConfig.SneakMode.TOGGLE;
        c.tick(buttons(Button.L3), 100);
        c.tick(buttons(), 150);
        assertTrue(g.held.contains(Action.SNEAK), "stays on after release");
        c.tick(buttons(Button.L3), 200);
        c.tick(buttons(), 250);
        assertFalse(g.held.contains(Action.SNEAK));
    }

    @Test
    void sprintModes() {
        FakeGame g = new FakeGame();
        TactileConfig cfg = new TactileConfig();
        GameplayController c = new GameplayController(g, cfg);
        c.tick(stick(0, 1), 0);
        assertFalse(g.held.contains(Action.SPRINT));
        c.tick(stick(0, 0), 100);
        c.tick(stick(0, 1), 200);
        assertTrue(g.held.contains(Action.SPRINT), "double flick");
        c.tick(stick(0, 0), 300);
        assertFalse(g.held.contains(Action.SPRINT));

        cfg.movement.sprintMode = TactileConfig.SprintMode.FULL_FORWARD;
        c.tick(stick(0, 1), 400);
        assertTrue(g.held.contains(Action.SPRINT));

        cfg.movement.sprintMode = TactileConfig.SprintMode.BUTTON;
        cfg.bindings.put(io.github.aplite36.tactile.core.input.Control.L4, Action.SPRINT.id());
        c.tick(stick(0, 1), 500);
        assertFalse(g.held.contains(Action.SPRINT));
        c.tick(state(Button.L4.bit, 0, 32767, 0, 0, 0, 0), 550);
        assertTrue(g.held.contains(Action.SPRINT));
    }

    @Test
    void screensReleaseEverything() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        c.tick(state(Button.A.bit, 0, 32767, 0, 0, 0, 32767), 0);
        assertFalse(g.held.isEmpty());
        g.screen = true;
        c.tick(state(Button.A.bit, 0, 32767, 0, 0, 0, 32767), 50);
        assertTrue(g.held.isEmpty());
        assertEquals(0, g.forward);
        c.tick(buttons(Button.B), 100);
        assertTrue(g.presses.isEmpty(), "B in a screen doesn't drop an item");
    }

    @Test
    void cameraTurnsWithFrameTime() {
        FakeGame g = new FakeGame();
        TactileConfig cfg = new TactileConfig();
        GameplayController c = new GameplayController(g, cfg);
        ControllerState right = state(0, 0, 0, 32767, 0, 0, 0);
        for (int i = 0; i < 60; i++) c.frame(right, 1 / 60.0);
        assertEquals(cfg.camera.yawSpeed, g.yaw, 1, "one second at full stick");
        c.frame(state(0, 0, 0, 0, 32767, 0, 0), 0.5);
        assertTrue(g.pitch < 0, "stick up looks up");
        g.yaw = 0;
        c.frame(state(0, 0, 0, 1000, 1000, 0, 0), 1);
        assertEquals(0, g.yaw, "inside dead zone");
        c.frame(right, 5);
        assertEquals(cfg.camera.yawSpeed * 0.1, g.yaw, 1, "long frames are capped");
    }

    @Test
    void version1CameraDefaultsAreUpgraded() {
        TactileConfig old = new TactileConfig();
        old.version = 1;
        old.camera.yawSpeed = 330;
        old.camera.pitchSpeed = 220;
        old.camera.curve = 2;
        old.repair();
        assertEquals(270, old.camera.yawSpeed);
        assertEquals(1.8f, old.camera.curve);

        TactileConfig tuned = new TactileConfig();
        tuned.version = 1;
        tuned.camera.yawSpeed = 400;
        tuned.repair();
        assertEquals(400, tuned.camera.yawSpeed, "a speed the player chose is kept");
    }

    /** Small pushes should feel the same after the speed change; full push is slower. */
    @Test
    void newCameraCurveKeepsFineAim() {
        float[] out = new float[2];
        TactileConfig.Camera c = new TactileConfig().camera;
        for (float push : new float[]{0.3f, 0.4f}) {
            StickMath.shape(push, 0, c.deadZone, StickMath.OUTER_ZONE, 2.0f, out);
            float before = out[0] * 330;
            StickMath.shape(push, 0, c.deadZone, StickMath.OUTER_ZONE, c.curve, out);
            float after = out[0] * c.yawSpeed;
            assertEquals(before, after, before * 0.12, "push " + push);
        }
    }

    @Test
    void configRepairFillsGaps() {
        TactileConfig cfg = new TactileConfig();
        cfg.movement = null;
        cfg.camera.curve = 99;
        cfg.bindings = null;
        cfg.version = 0;
        cfg.repair();
        assertNotNull(cfg.movement);
        assertEquals(5, cfg.camera.curve);
        assertEquals(Action.JUMP.id(), cfg.bindings.get(Control.A));
        assertEquals(TactileConfig.CURRENT_VERSION, cfg.version);
    }

    @Test
    void olderTrackpadSpeedsKeepTheirFeelUnlessLeftAlone() {
        TactileConfig cfg = new TactileConfig();
        cfg.version = 4;
        cfg.menus.trackpadSpeed = 0.7f;
        cfg.repair();
        assertEquals(1, cfg.menus.trackpadSpeed, 1e-6, "what 70% was is 100% now");
        assertEquals(1, cfg.trackpads.trackballSpeed, 1e-6, "and 100% is the new, slower one");
        cfg.menus.trackpadSpeed = 1.5f;
        cfg.repair();
        assertEquals(1.5f, cfg.menus.trackpadSpeed, 1e-6, "only once");
    }

    @Test
    void buttonThatClosedAMenuDoesNothingInGame() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        g.screen = true;
        c.tick(buttons(), 0);
        // B is pressed and the screen side closes the menu between two game ticks...
        g.screen = false;
        c.tick(buttons(Button.B), 100); // ...so the next tick sees B held with no menu
        c.tick(buttons(Button.B), 150);
        assertTrue(g.presses.isEmpty(), "no drop, got " + g.presses);
        c.tick(buttons(), 200);
        c.tick(buttons(Button.B), 250);
        assertEquals(List.of(Action.DROP), g.presses, "a fresh press works again");
    }

    @Test
    void menuButtonThatResumedDoesNotPauseAgain() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        g.screen = true;
        c.tick(buttons(), 0);
        g.screen = false; // Menu pressed and the pause screen closed between ticks
        c.tick(buttons(Button.MENU), 50);
        assertFalse(g.presses.contains(Action.PAUSE));
    }

    @Test
    void triggerHeldWhileClosingDoesNotAttack() {
        FakeGame g = new FakeGame();
        GameplayController c = new GameplayController(g, new TactileConfig());
        g.screen = true;
        c.tick(state(0, 0, 0, 0, 0, 0, 0), 0);
        g.screen = false; // RT squeezed and the screen closed between ticks
        c.tick(state(0, 0, 0, 0, 0, 0, 32767), 50);
        assertFalse(g.held.contains(Action.ATTACK), "RT held from the inventory doesn't start breaking");
        c.tick(state(0, 0, 0, 0, 0, 0, 0), 100);
        c.tick(state(0, 0, 0, 0, 0, 0, 32767), 150);
        assertTrue(g.held.contains(Action.ATTACK));
    }

    private static GameplayController sneaking(FakeGame g, TactileConfig c) {
        c.movement.sneakMode = TactileConfig.SneakMode.TOGGLE;
        GameplayController gc = new GameplayController(g, c);
        gc.tick(buttons(Button.L3, Button.L_GRIP), 0);
        gc.tick(buttons(Button.L_GRIP), 50);
        assertTrue(g.held.contains(Action.SNEAK));
        return gc;
    }

    @Test
    void toggledSneakEndsWhenNoButtonCanEndIt() {
        FakeGame g = new FakeGame();
        TactileConfig c = new TactileConfig();
        GameplayController gc = sneaking(g, c);
        c.bindings.put(Control.L3, Action.PERSPECTIVE.id());
        gc.tick(buttons(Button.L_GRIP), 100);
        assertFalse(g.held.contains(Action.SNEAK));
    }

    @Test
    void toggledSneakDoesntComeBackAfterChangingToHoldAndBack() {
        FakeGame g = new FakeGame();
        TactileConfig c = new TactileConfig();
        GameplayController gc = sneaking(g, c);
        c.movement.sneakMode = TactileConfig.SneakMode.HOLD;
        gc.tick(buttons(Button.L_GRIP), 100);
        c.movement.sneakMode = TactileConfig.SneakMode.TOGGLE;
        gc.tick(buttons(Button.L_GRIP), 150);
        assertFalse(g.held.contains(Action.SNEAK));
    }

    @Test
    void pauseWhenPutDownWorksWithoutLettingGo() {
        FakeGame g = new FakeGame();
        g.pausable = true;
        TactileConfig c = new TactileConfig();
        c.grip.pauseWhenSetDown = true;
        c.grip.releaseWhenSetDown = false;
        GameplayController gc = new GameplayController(g, c);
        for (long t = 0; t < 1000; t += 50) gc.tick(state(0, 0, 0, 0, 0, 0, 0), t);
        assertEquals(List.of(Action.PAUSE), g.presses, "pauses once");
        assertFalse(gc.isSetDown());
    }

    @Test
    void aGapInReportsIsntPuttingTheControllerDown() {
        FakeGame g = new FakeGame();
        g.pausable = true;
        TactileConfig c = new TactileConfig();
        c.grip.pauseWhenSetDown = true;
        GameplayController gc = new GameplayController(g, c);
        gc.tick(gripped(state(0, 0, 0, 0, 0, 0, 0)), 0);
        for (long t = 50; t < 2000; t += 50) gc.tick(ControllerState.NEUTRAL, t);
        assertEquals(List.of(), g.presses, "no reports says nothing about where it is");
        for (long t = 2000; t < 3000; t += 50) gc.tick(state(0, 0, 0, 0, 0, 0, 0), t);
        assertEquals(List.of(Action.PAUSE), g.presses, "lying still does pause");
        for (long t = 3000; t < 4000; t += 50) gc.tick(ControllerState.NEUTRAL, t);
        for (long t = 4000; t < 5000; t += 50) gc.tick(state(0, 0, 0, 0, 0, 0, 0), t);
        assertEquals(1, g.presses.size(), "and a gap while it lies there doesn't pause again");
    }

    @Test
    void aButtonHeldAsTheControllerComesBackIsntAPress() {
        FakeGame g = new FakeGame();
        GameplayController gc = new GameplayController(g, new TactileConfig());
        gc.reset();
        gc.tick(buttons(Button.Y), 0);
        gc.tick(buttons(Button.Y), 50);
        assertEquals(List.of(), g.presses);
        gc.tick(buttons(), 100);
        gc.tick(buttons(Button.Y), 150);
        assertEquals(List.of(Action.INVENTORY), g.presses, "a fresh press counts");
    }
}
