package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.screen.OnScreenKeyboard;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** A dedicated server with only the controller: adding it, joining, and the screens it can open by itself. */
public final class ServerGameTest implements FabricClientGameTest {
    /** Longer than a screen counts as opened by the last button press. */
    private static final long IDLE_MS = 1700;

    private ClientGameTestContext ctx;
    private TestDedicatedServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (System.getenv("TACTILE_STORE_SHOTS") != null) return;
        ctx = context;
        TactileClient.simulate(IDLE);
        Properties p = new Properties();
        p.setProperty("server-ip", "127.0.0.1");
        p.setProperty("server-port", String.valueOf(freePort()));
        p.setProperty("online-mode", "false");
        p.setProperty("white-list", "false");
        p.setProperty("bug-report-link", "http://localhost/bugs");
        try (TestDedicatedServerContext s = ctx.worldBuilder().createServer(p)) {
            server = s;
            addAndJoin();
            chest();
            death();
            //? if >=1.21.9 {
            dialog();
            serverLinks();
            //?} else
            /*System.out.println("[tactile-gametest] skipped: a server's dialogs and Server Links, which came in 1.21.6");*/
            kicked();
        } finally {
            TactileClient.simulate(null);
        }
    }

    /** Two test runs at once on one machine would both want the default port. */
    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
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

    private boolean on(Class<? extends Screen> type) {
        return ctx.computeOnClient(mc -> type.isInstance(mc.gui.screen()));
    }

    /** What's selected, or an empty string. */
    private String selected() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen() == null ? null : mc.gui.screen().getCurrentFocusPath();
            if (path == null) return "";
            return path.leafComponent() instanceof AbstractWidget w ? w.getMessage().getString() : path.leafComponent().getClass().getSimpleName();
        });
    }

    private void select(String name) {
        for (int i = 0; i < 30 && !selected().startsWith(name); i++) {
            tap(i < 14 ? Button.DPAD_DOWN : Button.DPAD_UP);
            if (!selected().startsWith(name)) tap(i < 14 ? Button.DPAD_RIGHT : Button.DPAD_LEFT);
        }
        check(selected().startsWith(name), "the D-pad reaches " + name);
    }

    private void idle() {
        try {
            Thread.sleep(IDLE_MS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        ctx.waitTicks(2);
    }

    private void pressKey(OnScreenKeyboard.Key k) {
        var keys = TactileClient.keyboardKeys();
        boolean right = k.centre() >= 5;
        int x = (int) (((k.centre() - (right ? 5 : 0)) / 5 - 0.5) * 65000), y = (int) ((0.5 - (k.row() + 0.5) / keys.rows()) * 65000);
        for (int click : new int[]{0, right ? Button.R_PAD_CLICK.bit : Button.L_PAD_CLICK.bit, 0}) {
            hold(right ? rightPad(click, x, y) : leftPad(click, x, y), 1);
        }
        hold(IDLE, 1);
    }

    private static ControllerState rightPad(int extra, int x, int y) {
        return new ControllerState(++seq, Button.R_PAD_TOUCH.bit | extra, 0, 0, 0, 0, 0, 0, 0, 0, 0, x, y, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    /** Types with whichever thumb covers each key, changing to the symbols and back when needed. */
    private void type(String text) {
        for (char c : text.toCharArray()) {
            if (key(c) == null) pressKey(layerKey());
            pressKey(key(c));
        }
    }

    private static OnScreenKeyboard.Key key(char c) {
        return TactileClient.keyboardKeys().keys().stream()
                .filter(k -> k.kind() == OnScreenKeyboard.Kind.CHAR && k.text().equals(String.valueOf(c))).findFirst().orElse(null);
    }

    private static OnScreenKeyboard.Key layerKey() {
        return TactileClient.keyboardKeys().keys().stream().filter(k -> k.kind() == OnScreenKeyboard.Kind.LAYER).findFirst().orElseThrow();
    }

    private void addAndJoin() {
        String address = "localhost:" + server.computeOnServer(s -> s.getPort());
        ctx.setScreen(TitleScreen::new);
        ctx.waitTicks(5);
        // Straight down first: Right from Singleplayer leaves the column on some versions.
        for (int i = 0; i < 3 && !selected().equals("Multiplayer"); i++) tap(Button.DPAD_DOWN);
        select("Multiplayer");
        tap(Button.A);
        ctx.waitTicks(5);
        if (on(SafetyScreen.class)) {
            select("Proceed");
            tap(Button.A);
            ctx.waitTicks(5);
        }
        check(on(JoinMultiplayerScreen.class), "A opens the server list");
        select("Add Server");
        tap(Button.A);
        check(on(ManageServerScreen.class), "A opens Add Server");
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        check(TactileClient.keyboardShown(), "A on the name box opens the keyboard");
        hold(press(Button.B), 1);
        hold(IDLE, 2);
        check(!TactileClient.keyboardShown() && on(ManageServerScreen.class), "B straight after closes it and it stays closed");
        tap(Button.A);
        type("home");
        tap(Button.MENU);
        tap(Button.DPAD_DOWN);
        tap(Button.A);
        type(address);
        check(chatText(ctx).equals(address), "a text box reached with the D-pad can be typed in (" + chatText(ctx) + ")");
        tap(Button.MENU);
        select("Done");
        tap(Button.A);
        ctx.waitTicks(5);
        check(on(JoinMultiplayerScreen.class), "Done saves the server");
        for (int i = 0; i < 10 && !selected().equals("OnlineServerEntry"); i++) tap(Button.DPAD_UP);
        tap(Button.DPAD_UP);
        // A LAN world that turns up just then rebuilds the list: go up again.
        for (int i = 0; i < 5 && !selected().equals("OnlineServerEntry"); i++) tap(Button.DPAD_UP);
        check(selected().equals("OnlineServerEntry"), "D-pad up on the first server keeps it selected (" + selected() + ")");
        tap(Button.A);
        ctx.waitFor(mc -> mc.player != null && mc.gui.screen() == null, 1200);
        check(server.computeOnServer(s -> s.getPlayerList().getPlayerCount()) == 1, "A joins the server");
        ctx.waitTicks(20);
    }

    private void chest() {
        server.runCommand("gamemode survival @a");
        server.runCommand("give @a minecraft:cobblestone 15");
        server.runCommand("execute as @a at @s align xz run tp @s ~0.5 ~ ~0.5 0 0");
        server.runCommand("execute at @p run setblock ~ ~1 ~2 minecraft:chest");
        ctx.waitTicks(10);
        hold(state(0, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 1);
        ctx.waitForScreen(ContainerScreen.class);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(ControlsGameTest::cursorOnSlot), "a chest on a server opens with a slot selected");
        point(54);
        tap(Button.A);
        point(0);
        hold(state(0, 0, 0, 0, 0, 0, FULL), 1);
        for (int i = 0; i < 2; i++) {
            hold(state(Button.DPAD_RIGHT.bit, 0, 0, 0, 0, 0, FULL), 1);
            hold(state(0, 0, 0, 0, 0, 0, FULL), 1);
        }
        hold(IDLE, 10);
        String counts = server.computeOnServer(s -> {
            var menu = s.getPlayerList().getPlayers().getFirst().containerMenu;
            return IntStream.range(0, 4).mapToObj(i -> String.valueOf(menu.getSlot(i).getItem().getCount())).collect(Collectors.joining(" "))
                    + " hand " + menu.getCarried().getCount();
        });
        check(counts.equals("5 5 5 0 hand 0"), "the server has the same spread (" + counts + ")");
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "B closes the chest");
    }

    private void point(int slot) {
        double[] at = slotCentre(ctx, slot);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(at[0], at[1]));
        ctx.waitTicks(1);
    }

    private void death() {
        idle();
        server.runCommand("kill @a");
        ctx.waitForScreen(DeathScreen.class);
        ctx.waitTicks(30);
        check(selected().equals("Respawn"), "Respawn is selected once it wakes up (" + selected() + ")");
        tap(Button.A);
        ctx.waitFor(mc -> mc.gui.screen() == null && mc.player != null && mc.player.isAlive(), 200);
        check(server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isAlive()), "A respawns");
        ctx.waitTicks(10);
    }

    //? if >=1.21.9 {
    private void dialog() {
        idle();
        server.runCommand("dialog show @a {type:\"minecraft:notice\",title:\"Welcome\",body:[{type:\"minecraft:plain_message\",contents:\"Hello\"}]}");
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>);
        ctx.waitTicks(4);
        String first = selected();
        check(!first.isEmpty(), "a dialog the server opens has something selected");
        check(!first.startsWith("This is a custom screen"), "and it isn't the warning that leads to Disconnect (" + first + ")");
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "B closes the dialog");
        dialogAfter("the mouse", false);
        dialogAfter("the right trackpad", true);
    }

    /** A dialog the server opens after the mouse was used, then maybe the right trackpad: only the controller gets a selection. */
    private void dialogAfter(String last, boolean pad) {
        ctx.getInput().moveCursor(20, 0);
        ctx.waitTicks(2);
        if (pad) {
            hold(rightPad(0, 0, 0), 2);
            hold(IDLE, 1);
        }
        idle();
        server.runCommand("dialog show @a {type:\"minecraft:notice\",title:\"Welcome\",body:[{type:\"minecraft:plain_message\",contents:\"Hello\"}]}");
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>);
        ctx.waitTicks(4);
        check(selected().isEmpty() != pad, "a dialog opened after using " + last + (pad ? " has" : " has nothing") + " selected (" + selected() + ")");
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "and B closes it");
    }
    //?}

    private void serverLinks() {
        tap(Button.MENU);
        select("Server Links");
        tap(Button.A);
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>);
        ctx.waitTicks(4);
        check(selected().equals("Report Server Bug"), "Server Links starts on a link (" + selected() + ")");
        tap(Button.B);
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "B twice goes back to the game");
    }

    private void kicked() {
        // A nudged mouse, then walking on with only the stick.
        ctx.getInput().moveCursor(20, 0);
        ctx.waitTicks(2);
        hold(state(0, 0, 30000, 0, 0, 0, 0), 5);
        hold(IDLE, 1);
        idle();
        server.runCommand("kick @a Bye");
        ctx.waitForScreen(DisconnectedScreen.class);
        ctx.waitTicks(4);
        check(!selected().isEmpty(), "after a kick the way back is selected");
        tap(Button.A);
        ctx.waitTicks(5);
        check(on(JoinMultiplayerScreen.class), "A goes back to the server list");
        tap(Button.B);
        check(on(TitleScreen.class), "B goes back to the title screen");
    }
}
