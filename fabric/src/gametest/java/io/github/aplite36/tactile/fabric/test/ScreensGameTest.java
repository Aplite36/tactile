package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.ButtonHints;
import io.github.aplite36.tactile.fabric.mixin.AbstractSliderButtonAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.util.Util;

import java.util.List;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** What is selected as a screen opens, long sliders, the credits and the spectator's hint. */
public final class ScreensGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(null);
        try {
            onboarding();
            try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
                world = w;
                ctx.waitTicks(20);
                credits();
                //? if >=1.21.9
                dialogSlider();
                optionSlider();
                spectatorHint();
            }
            worldList();
        } finally {
            TactileClient.simulate(null);
        }
    }

    private void hold(ControllerState s, int ticks) {
        TactileClient.simulate(s);
        ctx.waitTicks(ticks);
    }

    private void tap(Button b) {
        hold(press(b), 2);
        hold(IDLE, 3);
    }

    private void close() {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    private void pictures(String name) {
        ctx.takeScreenshot("screens-" + name + "-small");
        ctx.getInput().resizeWindow(1470, 956);
        ctx.waitTicks(3);
        ctx.takeScreenshot("screens-" + name + "-large");
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
    }

    private String selected() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            if (path == null) return "";
            if (path.leafComponent() instanceof WorldSelectionList.WorldListEntry e) {
                return "world " + mc.gui.screen().children().stream().filter(WorldSelectionList.class::isInstance)
                        .map(l -> ((WorldSelectionList) l).children().indexOf(e)).findFirst().orElseThrow();
            }
            return path.leafComponent() instanceof EditBox ? "text box" : path.leafComponent() instanceof AbstractWidget w ? w.getMessage().getString() : "";
        });
    }

    private void onboarding() {
        onboarding(true, "Narrator");
        //? if >=26.1 {
        onboarding(false, "Music & Sounds");
        //?} else
        /*onboarding(false, "Accessibility Settings");*/
        ctx.waitTicks(45);
        pictures("onboarding");
        String first = selected();
        check(selected().equals(first), "and stays selected: " + selected());
        tap(Button.DPAD_DOWN);
        check(!selected().equals(first) && !selected().isEmpty(), "the D-pad moves on from it: " + selected());
        ctx.setScreen(TitleScreen::new);
    }

    /** Without a narrator the game turns its button off and selects nothing. */
    private void onboarding(boolean narrator, String first) {
        TactileClient.simulate(null);
        ctx.runOnClient(mc -> mc.setLastInputType(InputType.MOUSE)); // as when the game starts
        ctx.runOnClient(mc -> mc.gui.setScreen(new AccessibilityOnboardingScreen(mc.options, () -> mc.gui.setScreen(new TitleScreen()))));
        ctx.waitForScreen(AccessibilityOnboardingScreen.class);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            mc.gui.screen().children().stream().filter(c -> c instanceof AbstractWidget w && w.getMessage().getString().startsWith("Narrator"))
                    .forEach(c -> ((AbstractWidget) c).active = narrator);
            if (!narrator) mc.gui.screen().clearFocus();
        });
        check(ctx.computeOnClient(mc -> !mc.getLastInputType().isKeyboard()), "with no controller nothing shows as selected");
        hold(IDLE, 2);
        check(selected().startsWith(first) && ctx.computeOnClient(mc -> mc.getLastInputType().isKeyboard()),
                "once a controller is there, the first button is selected and shows it: " + selected());
    }

    private void worldList() {
        ctx.waitForScreen(TitleScreen.class);
        hold(IDLE, 5);
        for (int i = 0; i < 4 && !selected().equals("Singleplayer"); i++) tap(Button.DPAD_DOWN);
        tap(Button.A);
        ctx.waitForScreen(SelectWorldScreen.class);
        ctx.waitTicks(20);
        String first = "world 0";
        check(selected().equals(first), "the world list opens on the first world, " + first + ": " + selected());
        check(ctx.computeOnClient(mc -> mc.gui.screen().children().stream().anyMatch(c -> c instanceof AbstractWidget w && w.active
                && w.getMessage().getString().equals("Play Selected World"))), "which can be played");
        check(ctx.computeOnClient(mc -> ButtonHints.shown(mc.gui.screen())).contains("a Select"), "and A isn't for typing");
        pictures("worlds");
        for (int i = 0; i < 30 && !selected().equals("Edit"); i++) tap(selected().startsWith("Create") ? Button.DPAD_LEFT : Button.DPAD_DOWN);
        tap(Button.A);
        ctx.waitForScreen(EditWorldScreen.class);
        tap(Button.B);
        ctx.waitForScreen(SelectWorldScreen.class);
        ctx.waitTicks(20);
        check(selected().equals("Edit") || selected().startsWith("world "), "coming back from editing a world doesn't start on the search box: " + selected());
        for (int i = 0; i < 30 && !selected().equals("text box"); i++) tap(Button.DPAD_UP);
        ctx.waitTicks(10);
        check(selected().equals("text box"), "the search box can still be reached: " + selected());
        tap(Button.B);
        ctx.waitForScreen(TitleScreen.class);

        ctx.waitTicks(5);
        for (int x = 370; x <= 430; x += 30) {
            ctx.getInput().setCursorPos(x, 200);
            ctx.waitTicks(1);
        }
        check(!TactileClient.controllerHasPointer(), "the mouse takes over");
        ctx.runOnClient(mc -> mc.gui.setScreen(new SelectWorldScreen(mc.gui.screen())));
        ctx.waitTicks(20);
        check(selected().equals("text box"), "opened with the mouse, the search box keeps the focus: " + selected());
        ctx.setScreen(TitleScreen::new);
    }

    /** How far the credits move each tick, in GUI pixels. */
    private float creditsSpeed() {
        return ctx.computeOnClient(mc -> {
            try {
                var speed = WinScreen.class.getDeclaredField("scrollSpeed");
                speed.setAccessible(true);
                return speed.getFloat(mc.gui.screen());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void credits() {
        hold(press(Button.A), 3);
        ctx.runOnClient(mc -> mc.gui.setScreen(new WinScreen(false, () -> mc.gui.setScreen(null))));
        ctx.waitTicks(3);
        float usual = creditsSpeed();
        check(usual == 0.75f, "A held from before doesn't speed the credits up: " + usual);
        hold(IDLE, 3);
        hold(press(Button.A), 40);
        check(creditsSpeed() == usual * 5, "holding A speeds the credits up as Space does: " + creditsSpeed());
        check(ctx.computeOnClient(mc -> ButtonHints.shown(mc.gui.screen())).equals(List.of("a Speed up", "b Back")), "and the hints say so");
        pictures("credits");
        check(ctx.computeOnClient(mc -> ButtonHints.rightEdge(mc.gui.screen()) <= mc.gui.screen().width / 2 - 128), "beside the credits, not over them");
        hold(press(Button.A, Button.STEAM), 2);
        hold(press(Button.A), 5);
        hold(IDLE, 2);
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof WinScreen) && creditsSpeed() == usual,
                "they are back to normal after the quick menu opened over them: " + creditsSpeed());
        hold(press(Button.A), 3);
        hold(IDLE, 3);
        check(creditsSpeed() == usual, "letting go of A slows them down: " + creditsSpeed());
        close();
    }

    private double slider() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            return ((AbstractSliderButtonAccessor) path.leafComponent()).tactile$getValue();
        });
    }

    /** Holds a direction until the selected slider is at an end. Returns the seconds it took. */
    private double secondsTo(Button direction, double end) {
        long from = Util.getMillis();
        TactileClient.simulate(press(direction));
        for (int i = 0; i < 500 && slider() != end; i++) ctx.waitTicks(1);
        double took = (Util.getMillis() - from) / 1000.0;
        check(slider() == end, "the slider reaches its end: " + slider());
        hold(IDLE, 3);
        return took;
    }

    private void slider(String name) {
        check(ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            return path != null && path.leafComponent() instanceof AbstractSliderButton;
        }), name + " is selected");
        tap(Button.A);
        secondsTo(Button.DPAD_LEFT, 0);
        tap(Button.DPAD_RIGHT);
        double step = slider();
        check(step > 0 && step < 0.02, "a tap moves " + name + " one step: " + step);
        tap(Button.DPAD_RIGHT);
        check(Math.abs(slider() - 2 * step) < step, "and another tap one more: " + slider());
        tap(Button.DPAD_LEFT);
        tap(Button.DPAD_LEFT);
        double took = secondsTo(Button.DPAD_RIGHT, 1);
        check(took > 1.8 && took < 5, "holding right takes " + name + " end to end in a few seconds: " + took);
    }

    //? if >=1.21.9 {
    private void dialogSlider() {
        tap(Button.LB);
        world.getServer().runCommand("dialog show @a {type:\"minecraft:notice\",title:\"Shop\",inputs:[{type:\"minecraft:number_range\",key:\"n\",label:\"Amount\",start:0,end:1000}]}");
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>);
        ctx.waitTicks(4);
        for (int i = 0; i < 4 && !selected().startsWith("Amount"); i++) tap(Button.DPAD_UP);
        slider("a dialog's slider");
        check(selected().contains("1000"), "at its highest number: " + selected());
        pictures("dialog");
        close();
    }
    //?}

    private void optionSlider() {
        int fov = ctx.computeOnClient(mc -> mc.options.fov().get());
        //? if >=26.3 || <26.1 {
        ctx.runOnClient(mc -> mc.gui.setScreen(new OptionsScreen(new TitleScreen(), mc.options)));
        //?} else
        /*ctx.runOnClient(mc -> mc.gui.setScreen(new OptionsScreen(new TitleScreen(), mc.options, false)));*/
        ctx.waitTicks(3);
        for (int i = 0; i < 4 && !selected().startsWith("FOV"); i++) tap(Button.DPAD_DOWN);
        slider("FOV");
        ctx.runOnClient(mc -> mc.options.fov().set(fov));
        close();
    }

    private List<String> inGameHints() {
        return ctx.computeOnClient(mc -> TactileClient.hudHintsShown(mc) ? ButtonHints.shownInGame() : List.of());
    }

    private void mode(String mode) {
        world.getServer().runCommand("gamemode " + mode + " @a");
        ctx.waitTicks(5);
    }

    private void spectatorHint() {
        List<String> hint = List.of("lb", "rb Open menu");
        ctx.runOnClient(mc -> {
            try {
                var used = TactileClient.class.getDeclaredField("spectatorMenuUsed");
                used.setAccessible(true);
                used.setBoolean(null, false); // an earlier test may have opened the menu
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        tap(Button.DPAD_LEFT);
        check(inGameHints().isEmpty(), "in-game hints are off");
        mode("spectator");
        check(inGameHints().equals(hint), "a new spectator is told how to open their menu: " + inGameHints());
        pictures("spectator");
        ctx.runOnClient(mc -> TactileClient.config().menus.buttonHints = false);
        check(inGameHints().isEmpty(), "but not with menu hints off");
        ctx.runOnClient(mc -> TactileClient.config().menus.buttonHints = true);
        ctx.waitTicks(310);
        check(inGameHints().isEmpty(), "and only at first: " + inGameHints());
        mode("creative");
        check(inGameHints().isEmpty(), "nobody else is told");
        mode("spectator");
        check(inGameHints().equals(hint), "the next time they are told again");
        tap(Button.RB);
        tap(Button.B);
        check(inGameHints().isEmpty(), "until they have opened it: " + inGameHints());
        mode("creative");
        mode("spectator");
        check(inGameHints().isEmpty(), "and not again after that");
        mode("creative");
    }
}
