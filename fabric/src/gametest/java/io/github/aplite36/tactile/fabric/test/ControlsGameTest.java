package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.PermissionScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import net.minecraft.world.phys.Vec3;

/**
 * Plays a real single-player world with a simulated controller and checks that each
 * default control does what it should.
 */
public final class ControlsGameTest implements FabricClientGameTest {
    static final int FULL = 32767;

    static ControllerState state(int buttons, int lx, int ly, int rx, int ry, int lt, int rt) {
        return new ControllerState(++seq, buttons, lt, rt, lx, ly, rx, ry, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    public static ControllerState press(Button... buttons) {
        int bits = 0;
        for (Button b : buttons) bits |= b.bit;
        return state(bits, 0, 0, 0, 0, 0, 0);
    }

    /** Each made-up report gets the next sequence number, like real ones. */
    static int seq;

    static ControllerState leftPad(int extra, int x, int y) {
        return new ControllerState(++seq, Button.L_PAD_TOUCH.bit | extra, 0, 0, 0, 0, 0, 0, x, y, 1000, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    static ControllerState pad(int x, int y) {
        return new ControllerState(++seq, Button.R_PAD_TOUCH.bit, 0, 0, 0, 0, 0, 0, 0, 0, 0, x, y, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    static boolean cursorOnSlot(net.minecraft.client.Minecraft mc) {
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
        double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        for (GameParts.SlotAt s : GameParts.slots(mc.gui.screen())) {
            if (s.slot().isActive() && s.contains(x, y)) return true;
        }
        return false;
    }

    /** Held flat, turning about the vertical axis at this raw rate (positive is left). */
    static ControllerState gyro(int rawZ) {
        return new ControllerState(++seq, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 16384, 0, 0, rawZ, false, 0, 0, 0, 0, -1);
    }

    static final ControllerState IDLE = state(0, 0, 0, 0, 0, 0, 0);

    /** Touches the right pad at a share of its width and height, then clicks and lifts. */
    /** The command row: suggestions, filling one in, a tilde, and the last command again. */
    static void commandTyping(ClientGameTestContext ctx) {
        tap(ctx, press(Button.DPAD_DOWN));
        ctx.runOnClient(mc -> ((net.minecraft.client.gui.components.EditBox) mc.gui.screen().getFocused()).setValue("/gamem"));
        ctx.waitTicks(5);
        check(TactileClient.keyboardKeys().command(), "a slash brings up the command row");
        ctx.takeScreenshot("tactile-command-suggestions");
        tap(ctx, state(Button.RT_CLICK.bit, 0, 0, 0, 0, 0, 0));
        check("/gamemode".equals(chatText(ctx)), "R2 fills in the suggestion (" + chatText(ctx) + ")");
        ctx.runOnClient(mc -> ((net.minecraft.client.gui.components.EditBox) mc.gui.screen().getFocused()).setValue("/gamemode "));
        ctx.waitTicks(5);
        TactileClient.simulate(state(0, 0, 0, 0, -FULL, 0, 0));
        ctx.waitTicks(2);
        TactileClient.simulate(IDLE);
        ctx.waitTicks(2);
        // A thumb pressing down on a key, to see the lit key and the command row.
        TactileClient.simulate(new ControllerState(++seq, Button.R_PAD_TOUCH.bit | Button.R_PAD_CLICK.bit, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 20000, 30000, 30000, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
        ctx.waitTicks(1);
        ctx.takeScreenshot("tactile-command-keyboard");
        TactileClient.simulate(IDLE);
        ctx.waitTicks(2);
        String filled = chatText(ctx);
        check(filled.equals("/gamemode creative"), "right stick down picks the second suggestion, and Fill in uses it (" + filled + ")");
        ctx.runOnClient(mc -> ((net.minecraft.client.gui.components.EditBox) mc.gui.screen().getFocused()).setValue("/time query gametime"));
        ctx.waitTicks(3);
        tap(ctx, press(Button.MENU));
        ctx.waitTicks(3);
        tap(ctx, press(Button.DPAD_DOWN));
        ctx.runOnClient(mc -> ((net.minecraft.client.gui.components.EditBox) mc.gui.screen().getFocused()).setValue("/"));
        ctx.waitTicks(3);
        typeOnRightPad(ctx, 0.1, 0.08); // Last
        check("/time query gametime".equals(chatText(ctx)), "Last puts back the last command (" + chatText(ctx) + ")");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);

        // A command block's text box gets the command row too.
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen(
                new net.minecraft.world.level.block.entity.CommandBlockEntity(mc.player.blockPosition(),
                        net.minecraft.world.level.block.Blocks.COMMAND_BLOCK.defaultBlockState()))));
        ctx.waitTicks(12);
        ctx.runOnClient(mc -> {
            for (var c : mc.gui.screen().children()) {
                if (c instanceof net.minecraft.client.gui.components.EditBox b) {
                    TactileClient.testMoveCursor(b.getX() + b.getWidth() / 2.0, b.getY() + 10);
                    b.setValue("setblock ~ ~");
                    break;
                }
            }
        });
        tap(ctx, press(Button.A));
        ctx.waitTicks(3);
        check(TactileClient.keyboardShown() && TactileClient.keyboardKeys().command(), "a command block's box gets the command row");
        ctx.takeScreenshot("tactile-command-block-keyboard");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    static TactileControlsScreen controls(net.minecraft.client.Minecraft mc) {
        return (TactileControlsScreen) mc.gui.screen();
    }

    static String action(ClientGameTestContext ctx, io.github.aplite36.tactile.core.input.Control c) {
        return ctx.computeOnClient(mc -> TactileClient.config().action(c));
    }

    /** The Controls screen worked with the controller alone: change, swap, undo, find, and leaving. */
    static void controlsScreen(ClientGameTestContext ctx) {
        var A = io.github.aplite36.tactile.core.input.Control.A;
        var L3 = io.github.aplite36.tactile.core.input.Control.L3;
        var MENU = io.github.aplite36.tactile.core.input.Control.MENU;
        ctx.runOnClient(mc -> mc.gui.setScreen(new TactileControlsScreen(null)));
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> controls(mc).selected()) == A, "Controls opens on A");
        tap(ctx, press(Button.A));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.PICK, "A opens the list of actions");
        tap(ctx, press(Button.DPAD_DOWN));
        tap(ctx, press(Button.A));
        check(action(ctx, A).equals("SNEAK") && action(ctx, L3).equals("SNEAK"), "choosing Sneak changes A and leaves L3 alone");
        ctx.takeScreenshot("tactile-controls-lost-jump");
        ctx.runOnClient(mc -> controls(mc).select(L3));
        tap(ctx, press(Button.A));
        tap(ctx, press(Button.DPAD_UP));
        tap(ctx, press(Button.A));
        check(action(ctx, L3).equals("JUMP") && ctx.computeOnClient(mc -> controls(mc).editor().lost().isEmpty()),
                "putting Jump on L3 by hand clears the bar");
        // The trackpad pointer mustn't turn Y back into a click.
        TactileClient.simulate(new ControllerState(++seq, Button.R_PAD_TOUCH.bit, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
        ctx.waitTicks(1);
        TactileClient.simulate(new ControllerState(++seq, Button.R_PAD_TOUCH.bit, 0, 0, 0, 0, 0, 0, 0, 0, 0, 6000, 0, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
        ctx.waitTicks(2);
        tap(ctx, press(Button.Y));
        tap(ctx, press(Button.Y));
        check(action(ctx, A).equals("JUMP") && action(ctx, L3).equals("SNEAK"), "Y undoes both, even after using the trackpad");

        // Moving round the page: down the side, across to Steam, and up to Layout.
        ctx.runOnClient(mc -> controls(mc).select(A));
        tap(ctx, press(Button.DPAD_DOWN));
        tap(ctx, press(Button.DPAD_LEFT));
        check(ctx.computeOnClient(mc -> controls(mc).selected()) == io.github.aplite36.tactile.core.input.Control.STEAM,
                "left from R3 reaches Steam");
        tap(ctx, press(Button.A));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.NONE, "Steam can't be changed");
        ctx.runOnClient(mc -> controls(mc).select(io.github.aplite36.tactile.core.input.Control.RT));
        tap(ctx, press(Button.DPAD_UP));
        tap(ctx, press(Button.A));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.LAYOUTS, "up from R2 is Layout, and A opens it");
        tap(ctx, press(Button.DPAD_DOWN));
        tap(ctx, press(Button.A));
        check(action(ctx, io.github.aplite36.tactile.core.input.Control.B).equals("SNEAK"), "A applies the layout below");
        tap(ctx, press(Button.Y));
        check(action(ctx, io.github.aplite36.tactile.core.input.Control.B).equals("DROP"), "and Y takes it back");
        tap(ctx, press(Button.B));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.NONE, "B closes the box, not the screen");

        // Press to find takes Steam without opening the quick menu.
        tap(ctx, press(Button.X));
        check(ctx.computeOnClient(mc -> controls(mc).isListening()), "X waits for a press");
        tap(ctx, press(Button.STEAM));
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof TactileControlsScreen c
                && c.selected() == io.github.aplite36.tactile.core.input.Control.STEAM), "and finds Steam");

        // Leaving with nothing to pause with asks first.
        ctx.runOnClient(mc -> {
            controls(mc).select(MENU);
            controls(mc).editor().set(MENU, "NONE");
        });
        tap(ctx, press(Button.B));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.LEAVE, "leaving with no Pause button asks first");
        ctx.takeScreenshot("tactile-controls-leaving");
        tap(ctx, press(Button.A));
        tap(ctx, press(Button.Y));
        tap(ctx, press(Button.B));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null) && action(ctx, MENU).equals("PAUSE"),
                "undoing it lets B leave straight away");
    }

    static void controlsShots(ClientGameTestContext ctx, int scale) {
        String name = "mockup-gui" + scale + "-controls-";
        ctx.runOnClient(mc -> mc.gui.setScreen(new TactileControlsScreen(null)));
        ctx.waitTicks(2);
        ctx.takeScreenshot(name + "main");
        ctx.runOnClient(mc -> controls(mc).select(io.github.aplite36.tactile.core.input.Control.L4));
        ctx.waitTicks(2);
        ctx.takeScreenshot(name + "back");
        TactileClient.simulate(IDLE);
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> controls(mc).select(io.github.aplite36.tactile.core.input.Control.A));
        tap(ctx, press(Button.A));
        check(ctx.computeOnClient(mc -> mc.getLastInputType().isKeyboard() && mc.gui.screen().getFocused() != null),
                "the list of actions shows what's selected");
        ctx.takeScreenshot(name + "actions");
        tap(ctx, press(Button.DPAD_UP)); // wherever the edge is, it stays in the box
        for (int i = 0; i < 9; i++) tap(ctx, press(Button.DPAD_DOWN));
        tap(ctx, press(Button.DPAD_RIGHT));
        tap(ctx, press(Button.A));
        check(ctx.computeOnClient(mc -> controls(mc).popup()) == TactileControlsScreen.Popup.MORE, "the D-pad reaches More actions and mods");
        ctx.takeScreenshot(name + "more");
        if (scale == 2) {
            tap(ctx, press(Button.A));
            check(action(ctx, io.github.aplite36.tactile.core.input.Control.A).equals("key:key.examplemod.map"),
                    "another mod's key is first in the long list, and A picks it");
            ctx.takeScreenshot("tactile-controls-mod-key");
            tap(ctx, press(Button.Y));
            tap(ctx, press(Button.A));
            for (int i = 0; i < 9; i++) tap(ctx, press(Button.DPAD_DOWN));
            tap(ctx, press(Button.DPAD_RIGHT));
            tap(ctx, press(Button.A));
        }
        tap(ctx, press(Button.RB));
        ctx.takeScreenshot(name + "more-next");
        ctx.runOnClient(mc -> controls(mc).select(io.github.aplite36.tactile.core.input.Control.L_PAD_CLICK));
        tap(ctx, press(Button.A));
        ctx.takeScreenshot(name + "pad");
        ctx.runOnClient(mc -> controls(mc).select(io.github.aplite36.tactile.core.input.Control.RT));
        tap(ctx, press(Button.DPAD_UP));
        tap(ctx, press(Button.A));
        ctx.takeScreenshot(name + "layouts");
        ctx.runOnClient(mc -> {
            controls(mc).select(io.github.aplite36.tactile.core.input.Control.A);
            controls(mc).startListening();
        });
        ctx.waitTicks(2);
        ctx.takeScreenshot(name + "listening");
    }

    static void typeOnRightPad(ClientGameTestContext ctx, double sx, double sy) {
        int x = (int) Math.round(sx * 65535 - 32768), y = (int) Math.round((1 - sy) * 65535 - 32768); // pad Y grows upwards
        int touch = Button.R_PAD_TOUCH.bit;
        for (int bits : new int[]{touch, touch | Button.R_PAD_CLICK.bit, touch}) {
            TactileClient.simulate(new ControllerState(++seq, bits, 0, 0, 0, 0, 0, 0, 0, 0, 0, x, y, 1000, 0,
                    0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
            ctx.waitTicks(2);
        }
        TactileClient.simulate(IDLE);
        ctx.waitTicks(2);
    }

    /** Middle of a container slot on screen, by its index in the open menu. */
    static double[] slotCentre(ClientGameTestContext ctx, int index) {
        return ctx.computeOnClient(mc -> {
            for (GameParts.SlotAt s : GameParts.slots(mc.gui.screen())) {
                if (s.slot().index == index) return new double[]{s.centreX(), s.centreY()};
            }
            return new double[]{-1, -1};
        });
    }

    static String chatText(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.gui.screen() != null
                && mc.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox box ? box.getValue() : "?");
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getenv("TACTILE_STORE_SHOTS") != null) return; // only the store screenshots this time
        try (TestSingleplayerContext world = ctx.worldBuilder()
                .adjustSettings(w -> w.setAllowCommands(true)).create()) {
            world.getServer().runCommand("gamerule doDaylightCycle false");
            world.getServer().runCommand("gamemode creative @a");
            world.getConnection().waitForChunksRender();
            ctx.waitTicks(20);
            // Stand still, on the ground, facing a known way.
            ctx.runOnClient(mc -> {
                mc.player.setYRot(0);
                mc.player.setXRot(0);
            });
            ctx.waitTicks(5);

            // Left stick forward walks forward (-Z.. depends on yaw; check distance only).
            Vec3 start = ctx.computeOnClient(mc -> mc.player.position());
            TactileClient.simulate(state(0, 0, FULL / 2, 0, 0, 0, 0));
            ctx.waitTicks(20);
            double half = ctx.computeOnClient(mc -> horizontal(mc.player.position(), start));
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);
            Vec3 mid = ctx.computeOnClient(mc -> mc.player.position());
            TactileClient.simulate(state(0, 0, FULL, 0, 0, 0, 0));
            ctx.waitTicks(20);
            double full = ctx.computeOnClient(mc -> horizontal(mc.player.position(), mid));
            check(half > 0.5, "half stick walks (moved " + half + ")");
            check(full > half * 1.4, "full stick walks faster than half (" + full + " vs " + half + ")");
            check(!ctx.computeOnClient(mc -> mc.player.isSprinting()), "holding forward alone doesn't sprint");

            // Double flick sprints.
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            TactileClient.simulate(state(0, 0, FULL, 0, 0, 0, 0));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            TactileClient.simulate(state(0, 0, FULL, 0, 0, 0, 0));
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.player.isSprinting()), "double flick sprints");
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);

            // With sprint on a button, the same wiggle mustn't set off vanilla's double-tap sprint.
            ctx.runOnClient(mc -> {
                mc.player.setSprinting(false);
                TactileClient.config().movement.sprintMode = io.github.aplite36.tactile.core.config.TactileConfig.SprintMode.BUTTON;
            });
            for (int i = 0; i < 3; i++) {
                TactileClient.simulate(state(0, 0, FULL, 0, 0, 0, 0));
                ctx.waitTicks(2);
                TactileClient.simulate(IDLE);
                ctx.waitTicks(2);
            }
            TactileClient.simulate(state(0, 0, FULL, 0, 0, 0, 0));
            ctx.waitTicks(5);
            check(!ctx.computeOnClient(mc -> mc.player.isSprinting()), "stick wiggles don't start vanilla's double-tap sprint");
            ctx.runOnClient(mc -> TactileClient.config().movement.sprintMode
                    = io.github.aplite36.tactile.core.config.TactileConfig.SprintMode.DOUBLE_FLICK);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);

            // Right stick turns the camera; stick up looks up.
            float yaw0 = ctx.computeOnClient(mc -> mc.player.getYRot());
            TactileClient.simulate(state(0, 0, 0, FULL, 0, 0, 0));
            ctx.waitTicks(10);
            float yaw1 = ctx.computeOnClient(mc -> mc.player.getYRot());
            TactileClient.simulate(state(0, 0, 0, 0, FULL, 0, 0));
            ctx.waitTicks(5);
            float pitch = ctx.computeOnClient(mc -> mc.player.getXRot());
            TactileClient.simulate(IDLE);
            check(yaw1 - yaw0 > 20, "right stick turns right (" + (yaw1 - yaw0) + " degrees)");
            check(pitch < -10, "stick up looks up (pitch " + pitch + ")");

            // Gyro: turning the controller left turns left. Flick stick: pushing right faces right.
            ctx.waitTicks(5);
            // Both are parked: on in the config, they do nothing until they're brought back.
            ctx.runOnClient(mc -> {
                TactileClient.config().gyro.enabled = true;
                TactileClient.config().gyro.mode = io.github.aplite36.tactile.core.config.TactileConfig.GyroMode.ALWAYS;
            });
            float parkedYaw = ctx.computeOnClient(mc -> mc.player.getYRot());
            TactileClient.simulate(gyro(45 * 32768 / 2000));
            ctx.waitTicks(10);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            check(Math.abs(ctx.computeOnClient(mc -> mc.player.getYRot()) - parkedYaw) < 0.01, "the gyro does nothing while it's parked");
            ctx.runOnClient(mc -> io.github.aplite36.tactile.core.config.Parked.on = true);
            float gyaw0 = ctx.computeOnClient(mc -> mc.player.getYRot());
            TactileClient.simulate(gyro(45 * 32768 / 2000));
            ctx.waitTicks(20);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            float gyaw1 = ctx.computeOnClient(mc -> mc.player.getYRot());
            check(gyaw1 - gyaw0 < -20, "turning the controller left aims left with the gyro (" + (gyaw1 - gyaw0) + " degrees)");
            ctx.runOnClient(mc -> {
                TactileClient.config().gyro.enabled = false;
                TactileClient.config().gyro.mode = io.github.aplite36.tactile.core.config.TactileConfig.GyroMode.GRIPS;
                TactileClient.config().camera.flickStick = true;
            });
            float fyaw0 = ctx.computeOnClient(mc -> mc.player.getYRot());
            TactileClient.simulate(state(0, 0, 0, FULL, 0, 0, 0));
            ctx.waitTicks(10);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            float fyaw1 = ctx.computeOnClient(mc -> mc.player.getYRot());
            check(Math.abs(fyaw1 - fyaw0 - 90) < 3, "flick stick right turns a quarter turn (" + (fyaw1 - fyaw0) + " degrees)");
            ctx.runOnClient(mc -> TactileClient.config().camera.flickStick = false);

            // The radial menu is parked and off the left pad by default: put it back to keep it covered.
            ctx.runOnClient(mc -> TactileClient.config().bindings.put(
                    io.github.aplite36.tactile.core.input.Control.L_PAD_CLICK, "RADIAL_MENU"));
            // Left pad: sliding picks hotbar slots; clicking opens the radial menu, and pointing right
            // then lifting runs the right-hand slice (change view). Right pad: trackball camera when on.
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            for (int x = -20000; x <= 12000; x += 1500) {
                TactileClient.simulate(leftPad(0, x, 0));
                ctx.waitTicks(1);
            }
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            int slot = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
            check(slot >= 3 && slot <= 5, "sliding on the left pad moves along the hotbar (slot " + (slot + 1) + ")");
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            var view0 = ctx.computeOnClient(mc -> mc.options.getCameraType());
            TactileClient.simulate(leftPad(Button.L_PAD_CLICK.bit, 0, 0));
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof io.github.aplite36.tactile.fabric.gui.RadialMenuScreen),
                    "clicking the left pad opens the radial menu");
            TactileClient.simulate(leftPad(0, 0, 0));
            ctx.waitTicks(2);
            TactileClient.simulate(leftPad(0, 28000, 0));
            ctx.waitTicks(3);
            ctx.takeScreenshot("tactile-radial-menu");
            TactileClient.simulate(IDLE);
            ctx.waitTicks(4);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "lifting the thumb closes the radial menu");
            check(ctx.computeOnClient(mc -> mc.options.getCameraType()) != view0, "and runs the slice it pointed at (change view)");
            ctx.runOnClient(mc -> mc.options.setCameraType(view0));
            ctx.runOnClient(mc -> TactileClient.config().bindings.remove(io.github.aplite36.tactile.core.input.Control.L_PAD_CLICK));

            // Chat keyboard: D-pad down opens chat with the keyboard up; the right pad types h and i,
            // A types the selection but never sends, X deletes, Menu sends.
            TactileClient.simulate(press(Button.DPAD_DOWN));
            ctx.waitTicks(3);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen), "D-pad down opens chat");
            check(TactileClient.keyboardShown(), "the on-screen keyboard shows over chat");
            typeOnRightPad(ctx, 0.2, 0.5);  // h
            typeOnRightPad(ctx, 0.5, 0.3);  // i
            check("hi".equals(chatText(ctx)), "clicking the right pad types the key under the thumb (" + chatText(ctx) + ")");
            ctx.takeScreenshot("tactile-chat-keyboard");
            TactileClient.simulate(press(Button.A));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check("hii".equals(chatText(ctx)), "A types the selected key (" + chatText(ctx) + ")");
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen), "and A doesn't send");
            TactileClient.simulate(press(Button.X));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check("hi".equals(chatText(ctx)), "X deletes (" + chatText(ctx) + ")");
            TactileClient.simulate(press(Button.MENU));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Menu sends and closes chat");
            check(ctx.computeOnClient(mc -> mc.gui.hud.getChat().getRecentChat().contains("hi")), "the message was sent");
            commandTyping(ctx);

            ctx.runOnClient(mc -> TactileClient.config().trackpads.trackball = true);
            float tyaw0 = ctx.computeOnClient(mc -> mc.player.getYRot());
            for (int x = -20000; x <= 10000; x += 2500) {
                TactileClient.simulate(pad(x, 0));
                ctx.waitTicks(1);
            }
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);
            float tyaw1 = ctx.computeOnClient(mc -> mc.player.getYRot());
            check(tyaw1 - tyaw0 > 30, "with the trackball on, sliding on the right pad turns right (" + (tyaw1 - tyaw0) + " degrees)");
            float tilt0 = ctx.computeOnClient(mc -> mc.player.getXRot());
            for (int y = -20000; y <= 10000; y += 2500) {
                TactileClient.simulate(pad(0, y));
                ctx.waitTicks(1);
            }
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);
            float tilt1 = ctx.computeOnClient(mc -> mc.player.getXRot());
            check(tilt1 < tilt0 - 20, "and sliding up looks up (" + (tilt1 - tilt0) + " degrees)");
            ctx.runOnClient(mc -> {
                TactileClient.config().trackpads.trackball = false;
                io.github.aplite36.tactile.core.config.Parked.on = false;
            });

            // L3 held sneaks.
            TactileClient.simulate(press(Button.L3));
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.player.isShiftKeyDown()), "L3 sneaks");
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            check(!ctx.computeOnClient(mc -> mc.player.isShiftKeyDown()), "releasing L3 stands up");

            // RB / LB move through the hotbar, one slot per press.
            int slot0 = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
            TactileClient.simulate(press(Button.RB));
            ctx.waitTicks(5);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            int slot1 = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
            check(slot1 == (slot0 + 1) % 9, "RB selects the next slot (" + slot0 + " -> " + slot1 + ")");
            TactileClient.simulate(press(Button.LB));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) == slot0, "LB goes back");

            // A jumps (creative still jumps normally on the ground).
            double y0 = ctx.computeOnClient(mc -> mc.player.getY());
            TactileClient.simulate(press(Button.A));
            ctx.waitTicks(4);
            double y1 = ctx.computeOnClient(mc -> mc.player.getY());
            TactileClient.simulate(IDLE);
            ctx.waitTicks(20);
            check(y1 - y0 > 0.3, "A jumps (rose " + (y1 - y0) + ")");

            // Y opens the inventory with a slot selected. The stick moves a pointer, the D-pad steps, the
            // trackpad moves a cursor, RB changes tab, and B closes it without dropping anything.
            world.getServer().runCommand("give @a minecraft:oak_planks 16");
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            ctx.waitTicks(5);
            int held0 = ctx.computeOnClient(mc -> mc.player.getMainHandItem().getCount());
            check(held0 == 16, "holding 16 planks to test dropping (" + held0 + ")");
            TactileClient.simulate(press(Button.Y));
            ctx.waitForScreen(CreativeModeInventoryScreen.class); // creative mode, so the creative inventory
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check(ctx.computeOnClient(ControlsGameTest::cursorOnSlot), "the inventory opens with a slot selected");
            double cx0 = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
            TactileClient.simulate(state(0, FULL, 0, 0, 0, 0, 0));
            ctx.waitTicks(6);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            double cxs = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
            check(cxs - cx0 > 5, "left stick moves the pointer right (" + cx0 + " -> " + cxs + ")");
            ctx.takeScreenshot("tactile-inventory-stick-pointer");
            TactileClient.simulate(press(Button.DPAD_RIGHT));
            ctx.waitTicks(1);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            double cx1 = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
            check(cx1 > cxs, "the D-pad steps right (" + cxs + " -> " + cx1 + ")");
            check(ctx.computeOnClient(ControlsGameTest::cursorOnSlot), "and lands on a slot");
            // Touch down, rest, then slide left and down a report per tick.
            for (int i = 0; i < 4; i++) {
                TactileClient.simulate(pad(0, 0));
                ctx.waitTicks(1);
            }
            for (int i = 1; i <= 8; i++) {
                TactileClient.simulate(pad(-1500 * i, -700 * i));
                ctx.waitTicks(1);
            }
            for (int i = 0; i < 3; i++) {
                TactileClient.simulate(pad(-12000, -5600));
                ctx.waitTicks(1);
            }
            double cx2 = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
            check(cx2 < cx1 - 10, "right trackpad moves the cursor (" + cx1 + " -> " + cx2 + ")");
            ctx.takeScreenshot("tactile-inventory-trackpad");
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            Object tab0 = ctx.computeOnClient(mc -> TactileClient.loader().creativeTab((CreativeModeInventoryScreen) mc.gui.screen()));
            TactileClient.simulate(press(Button.RB));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            Object tab1 = ctx.computeOnClient(mc -> TactileClient.loader().creativeTab((CreativeModeInventoryScreen) mc.gui.screen()));
            check(tab0 != tab1, "RB changes the creative tab");
            ctx.takeScreenshot("tactile-inventory");
            TactileClient.simulate(press(Button.B));
            ctx.waitFor(mc -> mc.gui.screen() == null);
            ctx.waitTicks(10); // B still held after the menu closed
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "B closes the inventory and it stays closed");
            int held1 = ctx.computeOnClient(mc -> mc.player.getMainHandItem().getCount());
            check(held1 == held0, "closing with B drops nothing (" + held0 + " -> " + held1 + ")");
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = true);
            ctx.waitTicks(2);
            ctx.takeScreenshot("tactile-hud-hints");
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHintsSide =
                    io.github.aplite36.tactile.core.config.TactileConfig.HintSide.LEFT);
            world.getServer().runCommand("say chat moves up to clear the hints");
            ctx.waitTicks(4);
            check(ctx.computeOnClient(mc -> TactileClient.chatLift() > 0), "chat moves up out of the way of hints on the left");
            ctx.takeScreenshot("tactile-hud-hints-left");
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHintsSide =
                    io.github.aplite36.tactile.core.config.TactileConfig.HintSide.RIGHT);
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = false);

            // Menu pauses; in the pause menu the stick moves between buttons; Menu again resumes.
            TactileClient.simulate(press(Button.MENU));
            ctx.waitFor(mc -> mc.gui.screen() != null);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            TactileClient.simulate(state(0, 0, -FULL, 0, 0, 0, 0));
            ctx.waitTicks(1);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.gui.screen().getFocused() != null), "the stick selects a pause menu button");
            ctx.takeScreenshot("tactile-pause-selected");
            TactileClient.simulate(press(Button.MENU));
            ctx.waitFor(mc -> mc.gui.screen() == null);
            ctx.waitTicks(10); // Menu still held after resuming
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Menu resumes and the game stays unpaused");
            System.out.println("[tactile-gametest] ok: inventory and pause menu controls");

            // Steam opens the quick menu, and again closes it. The settings screens draw.
            TactileClient.simulate(press(Button.STEAM));
            ctx.waitForScreen(QuickMenuScreen.class);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            ctx.takeScreenshot("tactile-quick-menu");
            TactileClient.simulate(press(Button.STEAM));
            ctx.waitFor(mc -> mc.gui.screen() == null);
            ctx.waitTicks(10);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Steam closes the quick menu and it stays closed");
            // On the buttons screen, "pick by pressing" takes any button, even B, without closing.
            ctx.runOnClient(mc -> mc.gui.setScreen(new TactileControlsScreen(null)));
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> ((TactileControlsScreen) mc.gui.screen()).startListening());
            ctx.waitTicks(2);
            TactileClient.simulate(press(Button.B));
            ctx.waitTicks(3);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof TactileControlsScreen bs
                    && bs.selected() == io.github.aplite36.tactile.core.input.Control.B && !bs.isListening()),
                    "pressing B while picking selects B and keeps the screen open");

            controlsScreen(ctx);

            // Screenshots of every new screen at the usual Mac size (GUI scale 2 here) and a big window (1),
            // with a few non-menu inputs held so the lit parts show.
            ControllerState showcase = state(Button.L4.bit | Button.R5.bit, 0, 0, FULL * 2 / 3, FULL / 3, FULL / 4, 0);
            for (int scale : new int[]{2, 1}) {
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(scale);
                    mc.resizeGui();
                });
                TactileClient.simulate(showcase);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                for (SettingsScreen.Section section : SettingsScreen.Section.shown()) {
                    ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null, section)));
                    ctx.waitTicks(2);
                    ctx.takeScreenshot("mockup-gui" + scale + "-settings-" + section.name().toLowerCase());
                }
                for (var deeper : SettingsGameTest.DEEPER) {
                    ctx.runOnClient(mc -> {
                        SettingsScreen screen = new SettingsScreen(null, deeper.section());
                        mc.gui.setScreen(screen);
                        screen.openPage(deeper.page());
                    });
                    ctx.waitTicks(2);
                    ctx.takeScreenshot("mockup-gui" + scale + "-settings-" + deeper.section().name().toLowerCase() + "-" + deeper.page().name().toLowerCase());
                }
                controlsShots(ctx, scale);
                ctx.runOnClient(mc -> mc.gui.setScreen(null));
                ctx.waitTicks(2);
                ctx.runOnClient(mc -> mc.gui.setScreen(new QuickMenuScreen(null)));
                ctx.waitTicks(2);
                ctx.takeScreenshot("mockup-gui" + scale + "-quick-menu");
                ctx.runOnClient(mc -> mc.gui.setScreen(new FirstRunScreen(null)));
                ctx.waitTicks(2);
                ctx.takeScreenshot("mockup-gui" + scale + "-first-run");
                ctx.runOnClient(mc -> mc.gui.setScreen(new PermissionScreen(null)));
                ctx.waitTicks(2);
                ctx.takeScreenshot("mockup-gui" + scale + "-permission");
                ctx.runOnClient(mc -> mc.gui.setScreen(null));
                TactileClient.simulate(IDLE);
                ctx.waitTicks(2);
            }
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(0);
                mc.resizeGui();
            });
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
            System.out.println("[tactile-gametest] ok: quick menu, settings screens");

            // Profiles: a new profile, RB in the quick menu switches back, and a shared code adds a copy.
            String first = ctx.computeOnClient(mc -> TactileClient.config().profile);
            ctx.runOnClient(mc -> TactileClient.useProfile(TactileClient.profiles().create(TactileClient.config())));
            String second = ctx.computeOnClient(mc -> TactileClient.config().profile);
            check(!second.equals(first), "a new profile is in use (" + first + " -> " + second + ")");
            ctx.runOnClient(mc -> TactileClient.config().camera.yawSpeed = 123);
            ctx.runOnClient(mc -> mc.gui.setScreen(new QuickMenuScreen(null)));
            ctx.waitTicks(2);
            TactileClient.simulate(press(Button.RB));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> TactileClient.config().profile.equals(first)
                            && TactileClient.config().camera.yawSpeed != 123),
                    "RB in the quick menu switches to the other profile and its settings");
            String code = ctx.computeOnClient(mc -> {
                mc.gui.setScreen(null);
                TactileClient.useProfile(TactileClient.profiles().load(TactileClient.config(), second));
                return TactileClient.profiles().export(TactileClient.config());
            });
            var imported = ctx.computeOnClient(mc -> TactileClient.profiles().importCode(TactileClient.config(), "  " + code + "\n"));
            check(imported != null && imported.camera.yawSpeed == 123 && !imported.profile.equals(second),
                    "a copied profile code adds a new profile with the same settings");
            ctx.runOnClient(mc -> {
                TactileClient.useProfile(TactileClient.profiles().load(TactileClient.config(), first));
                TactileClient.profiles().delete(TactileClient.config(), second);
                TactileClient.profiles().delete(TactileClient.config(), imported.profile);
            });
            check(ctx.computeOnClient(mc -> TactileClient.profiles().names(TactileClient.config()).size()) == 1,
                    "deleted profiles are gone");
            System.out.println("[tactile-gametest] ok: profiles");

            // Survival inventory: the D-pad reaches the recipe book button, A opens the book,
            // and RB steps through the book's tabs.
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("recipe give @a *");
            ctx.waitTicks(5);
            TactileClient.simulate(press(Button.Y));
            ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            boolean reached = false;
            for (int i = 0; i < 24 && !reached; i++) {
                double[] goal = ctx.computeOnClient(ControlsGameTest::recipeButton);
                double cx = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
                double cy = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledYPos(mc.getWindow()));
                if (goal == null) break;
                if (cx >= goal[0] && cx < goal[2] && cy >= goal[1] && cy < goal[3]) {
                    reached = true;
                    break;
                }
                double dx = (goal[0] + goal[2]) / 2 - cx, dy = (goal[1] + goal[3]) / 2 - cy;
                Button b = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? Button.DPAD_RIGHT : Button.DPAD_LEFT)
                        : (dy > 0 ? Button.DPAD_DOWN : Button.DPAD_UP);
                TactileClient.simulate(press(b));
                ctx.waitTicks(2);
                TactileClient.simulate(IDLE);
                ctx.waitTicks(2);
            }
            check(reached, "the D-pad reaches the recipe book button");
            TactileClient.simulate(press(Button.A));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(ControlsGameTest::recipeBookOpen), "A on it opens the recipe book");
            ctx.takeScreenshot("tactile-recipe-book");
            String tabBefore = ctx.computeOnClient(ControlsGameTest::recipeTab);
            TactileClient.simulate(press(Button.RB));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            String tabAfter = ctx.computeOnClient(ControlsGameTest::recipeTab);
            check(tabBefore != null && !tabBefore.equals(tabAfter), "RB changes the recipe book tab (" + tabBefore + " -> " + tabAfter + ")");
            TactileClient.simulate(press(Button.B));
            ctx.waitFor(mc -> mc.gui.screen() == null);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            world.getServer().runCommand("gamemode creative @a");
            ctx.waitTicks(5);
            System.out.println("[tactile-gametest] ok: recipe book from the controller");

            // Any key binding can go on a button.
            {
                ctx.runOnClient(mc -> {
                    TactileClient.config().bindings.put(io.github.aplite36.tactile.core.input.Control.DPAD_RIGHT, "key:key.hotbar.4");
                    mc.player.getInventory().setSelectedSlot(0);
                });
                tap(ctx, press(Button.DPAD_RIGHT));
                check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) == 3,
                        "a button set to a key binding presses it (hotbar 4)");
                ctx.runOnClient(mc -> {
                    var c = TactileClient.config();
                    c.bindings = io.github.aplite36.tactile.core.config.TactileConfig.defaultBindings();
                    mc.player.getInventory().setSelectedSlot(0);
                });
                ctx.waitTicks(20);
            }

            // Haptics: the effect library loads clean, game sounds play their effects, and so does damage.
            {
                java.util.List<String> problems = ctx.computeOnClient(mc -> TactileClient.haptics().library().problems());
                check(problems.isEmpty(), "the haptic effect library has no problems " + problems);
                check(ctx.computeOnClient(mc -> Float.isNaN(TactileClient.config().haptics.groupDb("Music"))
                        && Float.isNaN(TactileClient.config().haptics.groupDb("Ambience"))
                        && !Float.isNaN(TactileClient.config().haptics.groupDb("Combat"))), "haptics start light: Music and Ambience off, Combat on");
                ctx.runOnClient(mc -> {
                    TactileClient.config().haptics.group("Music").on = true;
                    var p = mc.player;
                    mc.getSoundManager().play(sound("entity.player.levelup", 1, p.getX(), p.getEyeY(), p.getZ()));
                    mc.getSoundManager().play(sound("block.note_block.harp", 0.5f, p.getX() + 2, p.getEyeY(), p.getZ()));
                    mc.getSoundManager().play(sound("block.stone.break", 1, p.getX() + 40, p.getEyeY(), p.getZ()));
                });
                ctx.waitTicks(2);
                java.util.List<String> played = ctx.computeOnClient(mc -> TactileClient.haptics().recent());
                check(played.contains("level_up"), "the level-up sound plays its haptic chime " + played);
                check(played.contains("note_block"), "a note block plays a haptic note");
                check(!played.contains("break_block"), "a block breaking 40 blocks away is too far to feel");
                int clip = ctx.computeOnClient(mc -> TactileClient.haptics().convertNow("level_up", 4000));
                check(clip > 400, "the game's level-up sound converts to a grip clip (" + clip + " samples)");
                world.getServer().runCommand("gamemode survival @a");
                ctx.waitTicks(5);
                world.getServer().runCommand("damage @p 2 minecraft:generic");
                ctx.waitTicks(5);
                check(ctx.computeOnClient(mc -> TactileClient.haptics().recent()).contains("hurt"), "taking damage plays the hurt effect");
                world.getServer().runCommand("effect give @p minecraft:instant_health 1 1");
                world.getServer().runCommand("gamemode creative @a");
                ctx.waitTicks(5);
            }

            // Accessibility: a door opening nearby is felt as a cue; your own steps aren't, and turning cues off stops them.
            {
                check(!ctx.computeOnClient(mc -> TactileClient.config().haptics.soundCues), "accessibility cues start off (first-run setup offers them)");
                ctx.runOnClient(mc -> {
                    TactileClient.config().haptics.soundCues = true;
                    TactileClient.config().haptics.group("Movement").on = true;
                    var p = mc.player;
                    mc.getSoundManager().play(sound("block.wooden_door.open", 1, p.getX() + 5, p.getEyeY(), p.getZ() + 0.5));
                    mc.getSoundManager().play(sound("block.stone.step", 1, p.getX(), p.getY(), p.getZ()));
                });
                ctx.waitTicks(2);
                java.util.List<String> cues = ctx.computeOnClient(mc -> TactileClient.haptics().recent());
                check(cues.contains("cue_door"), "with cues on, a door opening nearby is a cue " + cues);
                check(!cues.contains("cue_footsteps"), "your own footsteps aren't a cue");
                check(cues.contains("footsteps"), "your own footsteps are felt as footsteps");
                ctx.runOnClient(mc -> {
                    TactileClient.config().haptics.soundCues = false;
                    var p = mc.player;
                    mc.getSoundManager().play(sound("entity.zombie.ambient", 1, p.getX() + 6, p.getEyeY(), p.getZ()));
                });
                ctx.waitTicks(2);
                check(!ctx.computeOnClient(mc -> TactileClient.haptics().recent()).contains("cue_hostile"), "with cues off, a zombie isn't a cue");
                ctx.runOnClient(mc -> TactileClient.config().haptics.setFull(TactileClient.haptics().library().groups(), false));
            }

            // Inventory spread: pick up a stack, hold RT, and drag across slots with the right pad.
            {
                world.getServer().runCommand("gamemode survival @a");
                world.getServer().runCommand("clear @a");
                world.getServer().runCommand("give @a minecraft:cobblestone 15");
                ctx.waitTicks(5);
                TactileClient.simulate(press(Button.Y));
                ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
                ctx.waitTicks(2);
                TactileClient.simulate(IDLE);
                ctx.waitTicks(3);
                double[] hot = slotCentre(ctx, 36), a = slotCentre(ctx, 9), c = slotCentre(ctx, 11);
                ctx.runOnClient(mc -> TactileClient.testMoveCursor(hot[0], hot[1]));
                ctx.waitTicks(1);
                TactileClient.simulate(press(Button.A));
                ctx.waitTicks(2);
                TactileClient.simulate(IDLE);
                ctx.waitTicks(2);
                check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount()) == 15, "A picks up the stack");
                ctx.runOnClient(mc -> TactileClient.testMoveCursor(a[0], a[1]));
                ctx.waitTicks(4); // not a double click
                int rt = Button.R_PAD_TOUCH.bit;
                for (int i = 0; i < 3; i++) {
                    TactileClient.simulate(new ControllerState(++seq, rt, 0, FULL, 0, 0, 0, 0, 0, 0, 0, -20000, 0, 1000, 0,
                            0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
                    ctx.waitTicks(1);
                }
                for (int i = 0; i < 40; i++) {
                    double x = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
                    if (x > c[0] + 2) break;
                    TactileClient.simulate(new ControllerState(++seq, rt, 0, FULL, 0, 0, 0, 0, 0, 0, 0, -20000 + 700 * (i + 1), 0, 1000, 0,
                            0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
                    ctx.waitTicks(1);
                }
                TactileClient.simulate(IDLE);
                ctx.waitTicks(3);
                String counts = ctx.computeOnClient(mc -> {
                    var m = mc.player.inventoryMenu;
                    return m.getSlot(9).getItem().getCount() + "," + m.getSlot(10).getItem().getCount() + "," + m.getSlot(11).getItem().getCount();
                });
                check(counts.equals("5,5,5"), "holding RT and dragging with the right pad spreads the stack (" + counts + ")");
                TactileClient.simulate(press(Button.B));
                ctx.waitTicks(2);
                TactileClient.simulate(IDLE);
                ctx.waitTicks(2);
                world.getServer().runCommand("clear @a");
                world.getServer().runCommand("gamemode creative @a");
                ctx.waitTicks(3);
            }

            // RT breaks the block in front (creative breaks instantly).
            net.minecraft.core.BlockPos target = ctx.computeOnClient(mc -> mc.player.blockPosition().south(2));
            world.getServer().runCommand("setblock " + target.getX() + " " + target.getY() + " " + target.getZ() + " minecraft:stone");
            ctx.runOnClient(mc -> {
                mc.player.setYRot(0); // facing south (+Z)
                mc.player.setXRot(25);
            });
            world.getConnection().waitForChunksRender();
            ctx.waitTicks(5);
            boolean before = ctx.computeOnClient(mc -> !mc.level.getBlockState(target).isAir());
            TactileClient.simulate(state(0, 0, 0, 0, 0, 0, FULL));
            ctx.waitTicks(10);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(5);
            boolean after = ctx.computeOnClient(mc -> !mc.level.getBlockState(target).isAir());
            check(before && !after, "RT breaks a block (before " + before + ", after " + after + ")");
            TactileClient.simulate(null);
        }
    }

    static net.minecraft.client.resources.sounds.SimpleSoundInstance sound(String id, float pitch, double x, double y, double z) {
        return new net.minecraft.client.resources.sounds.SimpleSoundInstance(net.minecraft.resources.Identifier.withDefaultNamespace(id),
                net.minecraft.sounds.SoundSource.PLAYERS, 1, pitch, net.minecraft.util.RandomSource.create(), false, 0,
                net.minecraft.client.resources.sounds.SoundInstance.Attenuation.LINEAR, x, y, z, false);
    }

    /** Press and let go, with a few ticks for the game to see each. */
    static void tap(ClientGameTestContext ctx, ControllerState down) {
        TactileClient.simulate(down);
        ctx.waitTicks(2);
        TactileClient.simulate(IDLE);
        ctx.waitTicks(3);
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** The recipe book button's rectangle (x0, y0, x1, y1) on the open inventory, or null. */
    static double[] recipeButton(net.minecraft.client.Minecraft mc) {
        if (mc.gui.screen() == null) return null;
        for (var child : mc.gui.screen().children()) {
            if (child instanceof net.minecraft.client.gui.components.ImageButton w && w.isVisible()) {
                return new double[]{w.getX(), w.getY(), w.getRight(), w.getBottom()};
            }
        }
        return null;
    }

    static boolean recipeBookOpen(net.minecraft.client.Minecraft mc) {
        var book = GameParts.recipeBook(mc.gui.screen());
        return book != null && book.isVisible();
    }

    static String recipeTab(net.minecraft.client.Minecraft mc) {
        return GameParts.recipeTab(mc.gui.screen());
    }

    /** How many checks have passed, in all test classes. */
    public static int passed;

    public static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("Tactile in-game test failed: " + what);
        passed++;
        System.out.println("[tactile-gametest] ok: " + what);
    }
}
