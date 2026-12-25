package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.PermissionScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.RenameProfileScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** The settings pages, the quick menu and first-time setup, driven with the D-pad. */
public final class SettingsGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            ctx.waitTicks(40);
            settingsPages(ctx);
        } finally {
            TactileClient.simulate(null);
        }
    }

    record Deeper(SettingsScreen.Section section, SettingsScreen.Page page) {
    }

    static final java.util.List<Deeper> DEEPER = java.util.List.of(
            new Deeper(SettingsScreen.Section.STICKS, SettingsScreen.Page.ADVANCED),
            new Deeper(SettingsScreen.Section.STICKS, SettingsScreen.Page.TRACKPAD),
            new Deeper(SettingsScreen.Section.HAPTICS, SettingsScreen.Page.ADVANCED),
            new Deeper(SettingsScreen.Section.HAPTICS, SettingsScreen.Page.EFFECTS),
            new Deeper(SettingsScreen.Section.MENUS, SettingsScreen.Page.ADVANCED),
            new Deeper(SettingsScreen.Section.SETUP, SettingsScreen.Page.CONTROLLER),
            new Deeper(SettingsScreen.Section.SETUP, SettingsScreen.Page.PROFILES));

    static void tap(ClientGameTestContext ctx, Button... buttons) {
        for (Button b : buttons) {
            TactileClient.simulate(press(b));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
        }
    }

    static String highlighted(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            return path != null && path.leafComponent() instanceof net.minecraft.client.gui.components.AbstractWidget w ? w.getMessage().getString() : "";
        });
    }

    /** The settings pages: short, reachable with the D-pad, and B always goes back where you came from. */
    private static void settingsPages(ClientGameTestContext ctx) {
        ctx.waitTicks(5);
        // Every page: nothing but the lists scrolls, and D-pad down reaches each row in turn.
        java.util.List<Deeper> pages = new java.util.ArrayList<>(DEEPER);
        for (SettingsScreen.Section section : SettingsScreen.Section.shown()) {
            if (section != SettingsScreen.Section.BUTTONS) pages.add(new Deeper(section, SettingsScreen.Page.MAIN));
        }
        ctx.runOnClient(mc -> TactileClient.config().trackpads.trackball = true); // so its rows aren't greyed out
        for (Deeper p : pages) {
            ctx.runOnClient(mc -> {
                SettingsScreen screen = new SettingsScreen(null, p.section());
                mc.gui.setScreen(screen);
                if (p.page() != SettingsScreen.Page.MAIN) screen.openPage(p.page());
            });
            ctx.waitTicks(2);
            boolean isList = p.page() == SettingsScreen.Page.EFFECTS || p.page() == SettingsScreen.Page.PROFILES;
            check(isList || !ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).scrolls()), p + " fits without scrolling");
            java.util.List<String> cut = ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).cutOffNames());
            check(cut.isEmpty(), p + ": every name shows in full, cut off " + cut);
            tap(ctx, Button.DPAD_DOWN, Button.DPAD_UP); // so the highlight and its help show
            ctx.takeScreenshot("settings-" + p.section().name().toLowerCase() + "-" + p.page().name().toLowerCase());
            java.util.List<String> names = ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).rowNames());
            java.util.List<String> reached = new java.util.ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                reached.add(highlighted(ctx));
                tap(ctx, Button.DPAD_DOWN);
            }
            java.util.List<String> missed = new java.util.ArrayList<>(names);
            missed.removeAll(reached);
            missed.remove("Delete"); // greyed out with one profile
            missed.removeIf(n -> n.isEmpty()); // the controller picture
            check(missed.isEmpty(), p + ": D-pad down reaches every row, missed " + missed + ", went " + reached);
        }

        ctx.runOnClient(mc -> TactileClient.config().trackpads.trackball = false);

        // Help stays within the room kept for it.
        ctx.runOnClient(mc -> {
            var words = net.minecraft.locale.Language.getInstance();
            for (String key : HELP_VALUES) {
                check(words.has(key), key + " has text");
                check(mc.font.split(net.minecraft.network.chat.Component.translatable(key), 250).size() <= 2, key + " fits two lines");
            }
        });

        // Settings saved before the full trigger pulls and extra bindings were removed still load.
        var old = io.github.aplite36.tactile.fabric.SavedConfig.read("""
                {"version": 2, "twoStageTriggers": true, "triggerThreshold": 0.5,
                 "extras": [{"control": "A", "trigger": "CHORD", "with": "LB", "action": "DROP"}],
                 "bindings": {"A": "JUMP", "X": "LAYER", "LT_FULL": "DROP", "RT_FULL": "PICK_BLOCK", "R4": "SNEAK"}}""").repair();
        check(old.triggerThreshold == 0.5f && old.bindings.size() == 2
                && "SNEAK".equals(old.action(io.github.aplite36.tactile.core.input.Control.R4)),
                "older settings keep everything but the removed buttons " + old.bindings);

        // Look speed moves turning and tilting together, and each row's change sticks.
        var before = ctx.computeOnClient(mc -> new com.google.gson.Gson().toJson(TactileClient.config()));
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
        ctx.waitTicks(3);
        float yaw = ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed);
        float share = ctx.computeOnClient(mc -> TactileClient.config().camera.pitchSpeed / TactileClient.config().camera.yawSpeed);
        var sprint = ctx.computeOnClient(mc -> TactileClient.config().movement.sprintMode);
        tap(ctx, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed > yaw
                && Math.abs(TactileClient.config().camera.pitchSpeed / TactileClient.config().camera.yawSpeed - share) < 0.001),
                "look speed raises turning and tilting together");
        tap(ctx, Button.X);
        check(ctx.computeOnClient(mc -> Math.abs(TactileClient.config().camera.yawSpeed - 270) < 0.01), "X puts look speed back");
        tap(ctx, Button.DPAD_DOWN, Button.DPAD_DOWN, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> TactileClient.config().movement.sprintMode != sprint), "the D-pad steps to sprint and changes it");

        // Advanced: A opens it, B comes back to its row with the count, B again leaves.
        tap(ctx, Button.DPAD_DOWN, Button.DPAD_DOWN, Button.A, Button.A);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).page() == SettingsScreen.Page.TRACKPAD
                && TactileClient.config().trackpads.trackball), "two presses switch right trackpad aiming on");
        tap(ctx, Button.B, Button.DPAD_DOWN, Button.A);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).page()) == SettingsScreen.Page.ADVANCED, "A opens Advanced");
        tap(ctx, Button.DPAD_DOWN, Button.DPAD_DOWN, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.acceleration), "moving the slider off its left end turns speeding up on");
        tap(ctx, Button.DPAD_LEFT);
        check(ctx.computeOnClient(mc -> !TactileClient.config().camera.acceleration), "and back at the left end it's off");
        tap(ctx, Button.B);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).page()) == SettingsScreen.Page.MAIN
                && highlighted(ctx).equals("Advanced"), "B goes back to the Advanced row, highlight on " + highlighted(ctx));
        tap(ctx, Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "B again leaves settings");

        // L1 and R1 step through the sections; Controls opens with one A, and B comes back.
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
        ctx.waitTicks(3);
        tap(ctx, Button.LB);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).section()) == SettingsScreen.Section.BUTTONS, "L1 steps to Controls");
        tap(ctx, Button.A);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof TactileControlsScreen), "one A opens the Controls screen");
        tap(ctx, Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof SettingsScreen), "B comes back to settings");
        tap(ctx, Button.RB);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).section()) == SettingsScreen.Section.STICKS
                && highlighted(ctx).equals("Look speed"), "R1 past Controls goes back into the rows, highlight on " + highlighted(ctx));

        // Haptics Off is silent, greys the rest out, and gives hand-picked effects back afterwards.
        ctx.runOnClient(mc -> {
            TactileClient.config().haptics.group("Mining").on = true;
            mc.gui.setScreen(new SettingsScreen(null, SettingsScreen.Section.HAPTICS));
        });
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_RIGHT); // Custom wraps round to Off
        check(ctx.computeOnClient(mc -> TactileClient.config().haptics.off), "haptics can be switched off");
        int played = ctx.computeOnClient(mc -> {
            int n = TactileClient.haptics().recent().size();
            String last = String.join(",", TactileClient.haptics().recent());
            TactileClient.slotTick();
            TactileClient.haptics().play("hurt");
            TactileClient.previewHaptics();
            return String.join(",", TactileClient.haptics().recent()).equals(last) ? 0 : 1 + n;
        });
        check(played == 0, "nothing plays while haptics are off");
        tap(ctx, Button.DPAD_DOWN);
        check(highlighted(ctx).equals("Advanced"), "with haptics off, down skips the greyed-out rows, highlight on " + highlighted(ctx));
        tap(ctx, Button.DPAD_UP, Button.DPAD_RIGHT, Button.DPAD_RIGHT, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> !TactileClient.config().haptics.off && TactileClient.config().haptics.group("Mining").on
                && !TactileClient.config().haptics.group("Movement").on), "Custom brings the picked effects back");

        // Choose effects: right steps Combat from Normal to Strong, and X puts it back.
        ctx.runOnClient(mc -> {
            SettingsScreen screen = new SettingsScreen(null, SettingsScreen.Section.HAPTICS);
            mc.gui.setScreen(screen);
            screen.openPage(SettingsScreen.Page.EFFECTS);
        });
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> TactileClient.config().haptics.groupDb("Combat")) == 5, "right makes Combat strong");
        tap(ctx, Button.X);
        check(ctx.computeOnClient(mc -> TactileClient.config().haptics.groupDb("Combat")) == 0, "X puts it back to normal");

        // The quick menu has the four rows, and first-time setup is one page.
        ctx.runOnClient(mc -> mc.gui.setScreen(new QuickMenuScreen(null)));
        ctx.waitTicks(2);
        ctx.takeScreenshot("settings-quick-menu");
        check(highlighted(ctx).equals("Controls") || highlighted(ctx).isEmpty(), "the quick menu starts at the top");
        ctx.runOnClient(mc -> mc.gui.setScreen(new FirstRunScreen(null)));
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_DOWN);
        ctx.takeScreenshot("settings-first-time");
        check(ctx.computeOnClient(mc -> !((FirstRunScreen) mc.gui.screen()).scrolls()), "first-time setup fits on one page");
        boolean hintsRow = false;
        for (int i = 0; i < 8 && !hintsRow; i++) {
            hintsRow = highlighted(ctx).equals("Button hints in game");
            if (!hintsRow) tap(ctx, Button.DPAD_DOWN);
        }
        tap(ctx, Button.DPAD_RIGHT);
        check(hintsRow && ctx.computeOnClient(mc -> TactileClient.config().menus.hudHints), "and turns the button hints on");
        tap(ctx, Button.DPAD_LEFT);

        // Opened with the controller, these start on the first thing to do, not the one after it.
        tap(ctx, Button.DPAD_DOWN);
        ctx.runOnClient(mc -> mc.gui.setScreen(new PermissionScreen(null)));
        ctx.waitTicks(2);
        check(highlighted(ctx).equals("Ask macOS"), "the macOS steps start on the first one, highlight on " + highlighted(ctx));
        tap(ctx, Button.DPAD_DOWN);
        ctx.runOnClient(mc -> mc.gui.setScreen(new RenameProfileScreen(null)));
        ctx.waitTicks(2);
        check(highlighted(ctx).equals("Name"), "renaming starts in the name, highlight on " + highlighted(ctx));
        tap(ctx, Button.A);
        check(TactileClient.keyboardShown(), "A in the name brings the keyboard up");
        TactileClient.simulate(IDLE);

        // Reset: the first A asks, the second resets.
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null, SettingsScreen.Section.SETUP)));
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_DOWN, Button.DPAD_DOWN, Button.DPAD_DOWN, Button.A);
        check(ctx.computeOnClient(mc -> TactileClient.config().movement.sprintMode != sprint), "one press on reset changes nothing");
        tap(ctx, Button.A);
        check(ctx.computeOnClient(mc -> TactileClient.config().movement.sprintMode
                == new io.github.aplite36.tactile.core.config.TactileConfig().movement.sprintMode), "the second press resets");
        ctx.runOnClient(mc -> {
            TactileClient.useProfile(new com.google.gson.Gson().fromJson(before, io.github.aplite36.tactile.core.config.TactileConfig.class));
            mc.gui.setScreen(null);
        });
        ctx.waitTicks(2);
        System.out.println("[tactile-gametest] ok: settings pages");
    }

    /** Help that changes with the value, so the page check doesn't see all of it. */
    private static final java.util.List<String> HELP_VALUES = java.util.List.of("tactile_controller.help.haptic_amount.off",
            "tactile_controller.help.haptic_amount.light", "tactile_controller.help.haptic_amount.full", "tactile_controller.help.haptic_amount.custom",
            "tactile_controller.help.custom_buttons", "tactile_controller.help.trackball", "tactile_controller.help.sound_cues", "tactile_controller.help.sprint", "tactile_controller.help.curve", "tactile_controller.help.light_press",
            "tactile_controller.help.release_when_down", "tactile_controller.help.hud_hints", "tactile_controller.help.pause_when_down",
            "tactile_controller.help.keyboard_trackpads", "tactile_controller.help.stick_pointer", "tactile_controller.help.connected_by", "tactile_controller.help.click_feel",
            "tactile_controller.preset.standard.about", "tactile_controller.preset.sneak_on_b.about", "tactile_controller.back_preset.none.about",
            "tactile_controller.back_preset.jump_and_sneak.about", "tactile_controller.back_preset.hotbar.about");
}
