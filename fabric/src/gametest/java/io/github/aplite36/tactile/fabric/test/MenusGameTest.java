package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.mixin.AdvancementsScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.ChatScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.CommandSuggestionsAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** Minecraft's own menus with only the controller: what's selected, scrolling, tabs, typing and backing out. */
public final class MenusGameTest implements FabricClientGameTest {
    private static final int FULL = 32767;

    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world = w;
            ctx.waitTicks(40);
            command("gamemode survival @a");
            selection();
            keyBinds();
            suggestions();
            serverAddress();
            recipeSearch();
            book();
            advancements();
            buttonNames();
            death();
        } finally {
            TactileClient.simulate(null);
        }
    }

    private void command(String c) {
        world.getServer().runCommand(c);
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

    /** What's selected, or an empty string. */
    private String selected() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen() == null ? null : mc.gui.screen().getCurrentFocusPath();
            return path != null && path.leafComponent() instanceof AbstractWidget w ? w.getMessage().getString() : "";
        });
    }

    private void select(String name) {
        for (int i = 0; i < 40 && !selected().startsWith(name); i++) {
            tap(Button.DPAD_RIGHT);
            if (selected().startsWith(name)) return;
            tap(Button.DPAD_LEFT);
            if (selected().startsWith(name)) return;
            tap(i < 16 ? Button.DPAD_DOWN : Button.DPAD_UP);
        }
        check(selected().startsWith(name), "the D-pad reaches " + name);
    }

    private boolean highlightShown() {
        return ctx.computeOnClient(mc -> mc.getLastInputType().isKeyboard() && mc.gui.screen().getFocused() != null);
    }

    private boolean on(Class<? extends Screen> type) {
        return ctx.computeOnClient(mc -> type.isInstance(mc.gui.screen()));
    }

    private void selection() {
        tap(Button.MENU);
        select("Options");
        tap(Button.A);
        check(on(OptionsScreen.class) && highlightShown(), "a page opened with A shows what's selected");
        select("Video");
        tap(Button.A);
        ctx.waitTicks(3);
        check(on(VideoSettingsScreen.class), "video settings open");
        double before = scrolled();
        hold(state(0, 0, 0, 0, -FULL, 0, 0), 10);
        hold(IDLE, 3);
        check(scrolled() > before, "the right stick scrolls a menu's list");
        tap(Button.B);
        check(on(OptionsScreen.class) && highlightShown(), "going back still shows what's selected");
        close();
    }

    private double scrolled() {
        return ctx.computeOnClient(mc -> mc.gui.screen().children().stream()
                .filter(AbstractScrollArea.class::isInstance).mapToDouble(a -> ((AbstractScrollArea) a).scrollAmount()).max().orElse(0));
    }

    private void keyBinds() {
        for (Button out : new Button[]{Button.B, Button.A, Button.DPAD_DOWN}) {
            ctx.runOnClient(mc -> mc.gui.setScreen(new KeyBindsScreen(null, mc.options)));
            hold(IDLE, 3);
            String key = ctx.computeOnClient(mc -> mc.options.keyShift.saveString());
            ctx.runOnClient(mc -> ((KeyBindsScreen) mc.gui.screen()).selectedKey = mc.options.keyShift);
            tap(out);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof KeyBindsScreen k && k.selectedKey == null)
                    && key.equals(ctx.computeOnClient(mc -> mc.options.keyShift.saveString())), out + " calls off changing a key and keeps it");
            close();
        }
    }

    private void suggestions() {
        tap(Button.DPAD_DOWN);
        ctx.runOnClient(mc -> ((EditBox) mc.gui.screen().getFocused()).setValue("/give @s cobb"));
        ctx.waitTicks(5);
        int room = ctx.computeOnClient(mc -> mc.gui.screen().height - 15 - (int) Math.ceil(TactileClient.chatLift()));
        int lines = ctx.computeOnClient(mc -> ((CommandSuggestionsAccessor) ((ChatScreenAccessor) mc.gui.screen())
                .tactile$getCommandSuggestions()).tactile$getLineLimit());
        check(TactileClient.keyboardShown() && lines >= 1 && lines * 12 <= room, "suggestions fit above the keyboard (" + lines + " lines)");
        close();
    }

    private void serverAddress() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new DirectJoinServerScreen(null, joined -> { throw new AssertionError("A joined the server"); },
                new net.minecraft.client.multiplayer.ServerData("", "localhost", net.minecraft.client.multiplayer.ServerData.Type.OTHER))));
        hold(IDLE, 3);
        ctx.runOnClient(mc -> mc.gui.screen().children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(b -> mc.gui.screen().setFocused(b)));
        tap(Button.A);
        check(on(DirectJoinServerScreen.class) && TactileClient.keyboardShown(), "A on a filled-in text box types in it");
        tap(Button.B);
        check(!TactileClient.keyboardShown() && ctx.computeOnClient(mc -> mc.gui.screen().getFocused() instanceof EditBox),
                "closing the keyboard leaves the text box selected");
        for (int i = 0; i < 5; i++) {
            hold(press(Button.A), 1);
            hold(IDLE, 1);
            hold(press(Button.B), 1);
            hold(IDLE, 3);
            check(!TactileClient.keyboardShown() && on(DirectJoinServerScreen.class), "B straight after A keeps the keyboard closed");
        }
        close();
    }

    private void open(String block) {
        command("execute as @p at @s run fill ~-1 ~ ~1 ~1 ~2 ~3 air");
        command("execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 33");
        command("execute as @p at @s run setblock ~ ~ ~2 " + block);
        ctx.waitTicks(6);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 8);
    }

    private void recipeSearch() {
        command("recipe give @a *");
        ctx.waitTicks(10);
        open("crafting_table");
        check(on(CraftingScreen.class), "L2 opens the crafting table");
        check(ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) > 0, "the pointer starts on a slot though L2 is up again");
        if (ctx.computeOnClient(mc -> GameParts.searchBox(mc.gui.screen())) == null) {
            var buttons = TactileClient.testWidgets();
            double[] book = buttons.get(buttons.size() - 1);
            ctx.runOnClient(mc -> TactileClient.testMoveCursor(book[0], book[1]));
            tap(Button.A);
        }
        double[] box = ctx.computeOnClient(mc -> GameParts.searchBox(mc.gui.screen()));
        check(box != null, "the recipe book opens");
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(box[0], box[1]));
        tap(Button.A);
        check(TactileClient.keyboardShown(), "the recipe book's search box brings up the keyboard");
        tap(Button.MENU);
        check(!TactileClient.keyboardShown() && Math.abs(ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) - box[0]) < 2,
                "the pointer stays by the search box afterwards");
        double[] slot = ControlsGameTest.slotCentre(ctx, 10);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(slot[0], slot[1]));
        tap(Button.A);
        check(!TactileClient.keyboardShown(), "and picking a slot next doesn't bring the keyboard back");
        close();
    }

    private void book() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new BookViewScreen(new BookViewScreen.BookAccess(
                java.util.List.of(Component.literal("one"), Component.literal("two"))))));
        hold(IDLE, 3);
        tap(Button.RB);
        // On the last page: its "next" button has gone.
        check(ctx.computeOnClient(mc -> mc.gui.screen().children().stream().filter(net.minecraft.client.gui.screens.inventory.PageButton.class::isInstance)
                .filter(b -> ((AbstractWidget) b).isVisible()).count()) == 1, "R1 turns a book's page");
        close();
    }

    private void advancements() {
        command("advancement grant @p everything");
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.gui.setScreen(new AdvancementsScreen(mc.player.connection.getAdvancements())));
        hold(IDLE, 5);
        Object first = ctx.computeOnClient(mc -> ((AdvancementsScreenAccessor) mc.gui.screen()).tactile$getSelectedTab());
        tap(Button.RB);
        check(first != ctx.computeOnClient(mc -> (Object) ((AdvancementsScreenAccessor) mc.gui.screen()).tactile$getSelectedTab()),
                "R1 changes tab on the advancements page");
        close();
    }

    /** What a message calls the inventory key. */
    private String inventoryKey() {
        return ctx.computeOnClient(mc -> Component.keybind("key.inventory").getString());
    }

    private void buttonNames() {
        tap(Button.LB);
        check(inventoryKey().equals("Y"), "messages name the button while the controller is in use");
        ctx.getInput().pressKey(options -> options.keyChat);
        ctx.waitTicks(3);
        close();
        check(!inventoryKey().equals("Y"), "and the key once the keyboard is");
    }

    private void death() {
        tap(Button.LB);
        command("kill @a");
        hold(IDLE, 35);
        check(on(DeathScreen.class) && highlightShown(), "Respawn is selected once it can be pressed");
        tap(Button.A);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null && mc.player.isAlive()), "A respawns");
    }
}
