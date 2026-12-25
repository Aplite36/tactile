package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.ActionPickerScreen;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.PermissionScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.RenameProfileScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;
import static io.github.aplite36.tactile.fabric.test.SettingsGameTest.tap;

/** How Tactile's own pages look and what they say, on the title screen. */
public final class SettingsLooksGameTest implements FabricClientGameTest {
    private static final int ACCENT = 0xFF4FC3F7;

    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try {
            for (int[] size : new int[][]{{1470, 956}, {854, 480}}) {
                ctx.getInput().resizeWindow(size[0], size[1]);
                ctx.waitTicks(3);
                selectedRow();
                choosingAnAction();
                wayOut();
                steadyAim();
            }
            renameBox();
            renaming();
            highContrast();
        } finally {
            ctx.setScreen(() -> null);
            TactileClient.simulate(null);
        }
        System.out.println("[tactile-gametest] ok: how the settings look");
    }

    private void open(Supplier<Screen> screen) {
        ctx.setScreen(screen);
        ctx.waitTicks(3);
    }

    private BufferedImage picture(String name) {
        try {
            return ImageIO.read(ctx.takeScreenshot(name).toFile());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** The highlighted widget's left, top, right and bottom, in screen pixels. */
    private int[] focused() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            var w = (AbstractWidget) path.leafComponent();
            int s = (int) mc.getWindow().getGuiScale();
            return new int[]{w.getX() * s, w.getY() * s, w.getRight() * s - 1, w.getBottom() * s - 1};
        });
    }

    /** The selected row is outlined on all four sides. */
    private void selectedRow() {
        open(() -> new SettingsScreen(null));
        tap(ctx, Button.DPAD_DOWN);
        BufferedImage p = picture("look-selected-row");
        int[] r = focused();
        int cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
        for (int[] at : new int[][]{{r[0], cy}, {r[2], cy}, {cx, r[1]}, {cx, r[3]}}) {
            check(p.getRGB(at[0], at[1]) == ACCENT, "the selected row's outline is at " + at[0] + ", " + at[1]
                    + ", found " + Integer.toHexString(p.getRGB(at[0], at[1])));
        }
    }

    /** Both lists of actions say the same, and tick the action the button has now. */
    private void choosingAnAction() {
        String jump = Action.JUMP.id();
        open(() -> new ActionPickerScreen(new SettingsScreen(null), Component.literal("Top"), jump, a -> { }));
        check(buttons().equals(List.of("Back")), "the list of actions has one way out " + buttons());
        picture("look-choose-list");
        ctx.runOnClient(mc -> TactileClient.config().bindings.put(Control.L4, Action.key("key.screenshot")));
        open(() -> new TactileControlsScreen(null));
        ctx.runOnClient(mc -> ((TactileControlsScreen) mc.gui.screen()).select(Control.L4));
        ctx.waitTicks(2);
        tap(ctx, Button.A);
        check(buttons().equals(List.of("Choose", "Back")), "so does the box over Controls " + buttons());
        picture("look-choose-box");
        for (int i = 0; i < 12 && !SettingsGameTest.highlighted(ctx).startsWith("More actions"); i++) tap(ctx, i < 10 ? Button.DPAD_DOWN : Button.DPAD_RIGHT);
        tap(ctx, Button.A);
        check(buttons().equals(List.of("Category", "Choose", "Back")), "and its long list " + buttons());
        picture("look-choose-more");
        ctx.runOnClient(mc -> TactileClient.config().bindings.remove(Control.L4));
    }

    /** What the buttons along the bottom are called, from left to right. */
    private List<String> buttons() {
        return ctx.computeOnClient(mc -> mc.gui.screen().children().stream()
                .filter(c -> c instanceof AbstractButton b && b.active && b.getY() > mc.gui.screen().height * 4 / 5)
                .filter(c -> List.of("FlatButton", "FooterButton").contains(c.getClass().getSimpleName()))
                .map(AbstractButton.class::cast).sorted(Comparator.comparingInt(AbstractButton::getX))
                .map(b -> b.getMessage().getString()).toList());
    }

    /** Close leaves Tactile's pages and Back goes up one, on every page. */
    private void wayOut() {
        Map<String, Function<Screen, Screen>> pages = new LinkedHashMap<>();
        pages.put("settings", SettingsScreen::new);
        pages.put("controls", TactileControlsScreen::new);
        pages.put("quick-menu", QuickMenuScreen::new);
        pages.put("permission", PermissionScreen::new);
        pages.forEach((name, page) -> {
            open(() -> page.apply(null));
            picture("look-way-out-" + name);
            check(buttons().getLast().equals("Close"), name + " on its own says Close " + buttons());
            open(() -> page.apply(new SettingsScreen(null)));
            check(buttons().getLast().equals("Back"), name + " over another page says Back " + buttons());
        });
        // Setup is finished rather than left.
        open(() -> new FirstRunScreen(null));
        picture("look-way-out-setup");
        check(buttons().getLast().equals("Done"), "first-time setup says Done " + buttons());
        ctx.setScreen(() -> null);
        ctx.waitTicks(2);
    }

    /** The curve shows as a share of the usual one, and is stored as before. */
    private void steadyAim() {
        open(() -> new SettingsScreen(null));
        ctx.runOnClient(mc -> ((SettingsScreen) mc.gui.screen()).openPage(SettingsScreen.Page.ADVANCED));
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_DOWN);
        check(SettingsGameTest.highlighted(ctx).equals("Steady aim"), "steady aim is second, highlight on " + SettingsGameTest.highlighted(ctx));
        tap(ctx, Button.DPAD_RIGHT);
        picture("look-steady-aim");
        check(Math.abs(TactileClient.config().camera.curve - 1.88) < 0.001, "110% bends the curve more: " + TactileClient.config().camera.curve);
        for (int i = 0; i < 11; i++) tap(ctx, Button.DPAD_LEFT);
        check(TactileClient.config().camera.curve == 1, "off is a straight line: " + TactileClient.config().camera.curve);
        tap(ctx, Button.X);
        check(Math.abs(TactileClient.config().camera.curve - 1.8) < 0.001, "X puts the usual one back: " + TactileClient.config().camera.curve);
    }

    /** Renaming is a small box in the middle, and the on-screen keyboard leaves the name in view. */
    private void renameBox() {
        for (int[] size : new int[][]{{854, 480}, {1470, 956}}) {
            ctx.getInput().resizeWindow(size[0], size[1]);
            ctx.waitTicks(3);
            open(() -> new RenameProfileScreen(new SettingsScreen(null)));
            picture("look-rename-" + size[0]);
            int[] text = focused();
            check(text[0] > size[0] / 6 && Math.abs(text[0] + text[2] - size[0]) < 8, "the name is centred, not in a corner: " + text[0] + " to " + text[2]);
            tap(ctx, Button.A);
            picture("look-rename-keyboard-" + size[0]);
            int bottom = ctx.computeOnClient(mc -> ((EditBox) mc.gui.screen().getFocused()).getBottom());
            check(TactileClient.keyboardShown() && TactileClient.keyboardRows()[0] >= bottom, "the keyboard is under the name: "
                    + TactileClient.keyboardRows()[0] + ", " + bottom);
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
    }

    /** Done on the on-screen keyboard saves the name, or says why it can't. */
    private void renaming() {
        String was = TactileClient.config().profile;
        ctx.runOnClient(mc -> TactileClient.useProfile(TactileClient.profiles().create(TactileClient.config())));
        String mine = TactileClient.config().profile;
        open(() -> new RenameProfileScreen(new SettingsScreen(null)));
        tap(ctx, Button.A);
        check(TactileClient.keyboardShown(), "A in the name brings the keyboard up");
        for (String[] bad : new String[][]{{"  ", "Type a name first."}, {was.toUpperCase(), "You already have a profile with this name."},
                {was + "!", "Too close to another profile's name."}}) {
            typeName(bad[0]);
            tap(ctx, Button.MENU);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof RenameProfileScreen r ? r.problem() : "").equals(bad[1]),
                    "'" + bad[0] + "' is turned down with: " + bad[1]);
            check(TactileClient.keyboardShown() && TactileClient.config().profile.equals(mine), "and the keyboard stays for another go");
        }
        picture("look-rename-refused");
        typeName("Bridging");
        check(ctx.computeOnClient(mc -> ((RenameProfileScreen) mc.gui.screen()).problem()).isEmpty(), "typing clears the reason");
        tap(ctx, Button.MENU);
        check(TactileClient.config().profile.equals("Bridging") && ctx.computeOnClient(mc -> mc.gui.screen() instanceof SettingsScreen),
                "Done on the keyboard saves the name and goes back: " + TactileClient.config().profile);
        ctx.runOnClient(mc -> {
            TactileClient.useProfile(TactileClient.profiles().load(TactileClient.config(), was));
            TactileClient.profiles().delete(TactileClient.config(), "Bridging");
        });
    }

    private void typeName(String name) {
        ctx.runOnClient(mc -> ((EditBox) mc.gui.screen().getFocused()).setValue(name));
        ctx.waitTicks(1);
    }

    /** With Minecraft's High Contrast option on, all text is at least 7 to 1 against what it can be on. */
    private void highContrast() {
        contrast(true);
        for (int[] size : new int[][]{{854, 480}, {1470, 956}}) {
            ctx.getInput().resizeWindow(size[0], size[1]);
            ctx.waitTicks(3);
            open(() -> new SettingsScreen(null));
            tap(ctx, Button.DPAD_DOWN);
            picture("look-contrast-settings-" + size[0]);
            open(() -> new TactileControlsScreen(null));
            picture("look-contrast-controls-" + size[0]);
            tap(ctx, Button.A);
            picture("look-contrast-choose-" + size[0]);
            open(() -> new QuickMenuScreen(null));
            picture("look-contrast-quick-menu-" + size[0]);
            open(() -> new RenameProfileScreen(new SettingsScreen(null)));
            tap(ctx, Button.A);
            picture("look-contrast-keyboard-" + size[0]);
        }
        for (String text : List.of("TEXT", "TEXT_DIM", "TEXT_FAINT", "LABEL_NAME", "SELECTED", "WARNING", "ERROR", "OFF")) {
            for (String on : List.of("BACKDROP", "FRAME", "PANEL", "BOX", "ROW", "ROW_HOT", "CONTROL", "CONTROL_OFF")) {
                double ratio = ratio(colour(text), colour(on));
                check(ratio >= 7 || text.equals("OFF") && ratio >= 4.5, text + " on " + on + " is " + ratio + " to 1");
            }
        }
        for (String solid : List.of("BACKDROP", "PANEL", "FRAME", "ROW")) check(colour(solid) >>> 24 == 0xFF, solid + " is solid");
        contrast(false);
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
        open(() -> new SettingsScreen(null));
        check(colour("ACCENT") == ACCENT, "switching it off brings the usual colours back");
    }

    private void contrast(boolean on) {
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> mc.options.highContrast().set(on));
        ctx.waitTicks(5);
        ctx.waitFor(mc -> mc.gui.overlay() == null);
    }

    private static int colour(String name) {
        try {
            var f = Class.forName("io.github.aplite36.tactile.fabric.gui.Ui").getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /** How far apart two colours are, as the WCAG counts it. */
    private static double ratio(int a, int b) {
        double x = brightness(a) + 0.05, y = brightness(b) + 0.05;
        return Math.max(x, y) / Math.min(x, y);
    }

    private static double brightness(int colour) {
        double sum = 0, weight[] = {0.0722, 0.7152, 0.2126};
        for (int i = 0; i < 3; i++) {
            double c = (colour >> 8 * i & 0xFF) / 255.0;
            sum += weight[i] * (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
        }
        return sum;
    }
}
