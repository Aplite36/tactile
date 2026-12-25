package io.github.aplite36.tactile.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.ButtonHints;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.toasts.TutorialToast.Icons;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.CreateFlatWorldScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** What a new player meets, and changing between the controller and a mouse and keyboard. */
public final class PlayerGameTest implements FabricClientGameTest {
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
            tutorial();
            spyglass();
            keyboardInMenus();
            mouseWhileTyping();
            menuSendsRealTyping();
            namesFollowTheMouse();
            bumpedMouse();
            inBed();
            credits();
            stickInMenus();
            craftingResult();
            bookButtons();
            bookTyping();
            //? if >=1.21.5 {
            hintsBesideButtons();
            //?} else
            /*System.out.println("[tactile-gametest] skipped: the hints beside a test block, which came in 1.21.5");*/
        }
        try {
            createWorldTabs();
            listSelection();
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

    private void tutorial() {
        tap(Button.LB);
        check(ctx.computeOnClient(mc -> TactileClient.tutorialPicture(Icons.MOVEMENT_KEYS).getPath().endsWith("lstick")
                && TactileClient.tutorialPicture(Icons.MOUSE).getPath().endsWith("rstick")
                && TactileClient.tutorialPicture(Icons.TREE) == null), "the tutorial pictures the sticks, not WASD and a mouse");
        ctx.runOnClient(mc -> mc.getTutorial().setStep(TutorialSteps.MOVEMENT));
        ctx.waitTicks(105);
        ctx.takeScreenshot("player-tutorial-move");
        hold(state(0, 0, FULL, 0, 0, 0, 0), 50);
        hold(IDLE, 40);
        ctx.takeScreenshot("player-tutorial-look");
        hold(state(0, 0, 0, FULL, 0, 0, 0), 50);
        hold(IDLE, 5);
        check(ctx.computeOnClient(mc -> mc.options.tutorialStep) == TutorialSteps.FIND_TREE,
                "walking and looking with the sticks finishes the tutorial's first step");
        ctx.runOnClient(mc -> mc.getTutorial().setStep(TutorialSteps.NONE));
    }

    private float turned(ControllerState s) {
        hold(s, 5);
        float before = ctx.computeOnClient(mc -> mc.player.getYRot());
        hold(s, 10);
        float after = ctx.computeOnClient(mc -> mc.player.getYRot());
        hold(IDLE, 5);
        return Math.abs(after - before);
    }

    private void spyglass() {
        command("item replace entity @a weapon.mainhand with spyglass");
        ctx.waitTicks(5);
        float normal = turned(state(0, 0, 0, FULL / 2, 0, 0, 0));
        float scoped = turned(state(Button.LT_CLICK.bit, 0, 0, FULL / 2, 0, FULL, 0));
        check(scoped > 0 && scoped < normal / 4, "a spyglass slows the stick as it slows the mouse");
        command("clear @a");
        ctx.waitTicks(3);
    }

    private void close() {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    private boolean hints() {
        return ctx.computeOnClient(mc -> mc.gui.screen() != null && TactileClient.hintsShown(mc.gui.screen()));
    }

    private void keyboardInMenus() {
        tap(Button.MENU);
        check(hints(), "a menu opened with the controller shows its button hints");
        ctx.getInput().pressKey(InputConstants.KEY_DOWN);
        ctx.waitTicks(2);
        check(!hints(), "an arrow key on a real keyboard puts the hints away");
        tap(Button.DPAD_DOWN);
        check(hints(), "the D-pad brings them back");
        close();
        tap(Button.LB);
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitTicks(3);
        check(!hints(), "an inventory opened with E has no button hints");
        close();
        ctx.runOnClient(mc -> TactileClient.config().menus.onScreenKeyboard = false);
        tap(Button.DPAD_DOWN);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ChatScreen) && !hints(), "no hints over the text being typed in chat");
        ctx.runOnClient(mc -> TactileClient.config().menus.onScreenKeyboard = true);
        close();
    }

    /** Moves the real mouse in a menu, in window pixels. */
    private void moveMouse(double x, double y) {
        ctx.getInput().setCursorPos(x - 30, y);
        ctx.waitTicks(1);
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTicks(1);
    }

    private void mouseWhileTyping() {
        tap(Button.DPAD_DOWN);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> TactileClient.keyboardShown()), "chat opened with the controller brings the keyboard up");
        moveMouse(400, 200);
        check(!ctx.computeOnClient(mc -> TactileClient.controllerHasPointer()), "the mouse gets its pointer over the on-screen keyboard");
        tap(Button.A);
        check(ctx.computeOnClient(mc -> TactileClient.controllerHasPointer()), "typing on with the controller puts it away again");
        close();
    }

    private String attackName() {
        return ctx.computeOnClient(mc -> Component.keybind("key.attack").getString());
    }

    private boolean hudHints() {
        return ctx.computeOnClient(TactileClient::hudHintsShown);
    }

    private void menuSendsRealTyping() {
        tap(Button.DPAD_DOWN);
        ctx.waitTicks(5);
        ctx.getInput().typeChars("hello");
        ctx.getInput().pressKey(InputConstants.KEY_LEFT);
        ctx.waitTicks(2);
        check(!ctx.computeOnClient(mc -> TactileClient.keyboardShown()), "typing on a real keyboard puts the on-screen one away");
        tap(Button.MENU);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null && mc.gui.hud.getChat().getRecentChat().stream().anyMatch(m -> m.endsWith("hello"))),
                "Menu then sends what was typed, and doesn't pause: " + ctx.computeOnClient(mc -> mc.gui.screen() + " " + mc.gui.hud.getChat().getRecentChat()));
        close();
    }

    private void namesFollowTheMouse() {
        ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = true);
        ctx.waitTicks(5);
        tap(Button.LB);
        check(attackName().equals("R2") && hudHints(), "messages and the in-game hints name the controller's buttons");
        ctx.getInput().moveCursor(40, 0);
        ctx.waitTicks(2);
        check(!attackName().equals("R2") && !hudHints(), "looking around with the mouse switches them to the mouse");
        hold(state(0, 0, FULL, 0, 0, 0, 0), 3);
        hold(IDLE, 2);
        check(attackName().equals("R2") && hudHints(), "walking with the stick switches them back");
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
        check(!attackName().equals("R2"), "so does a mouse click, the other way");
        hold(state(0, 0, 0, 0, 0, 0, FULL), 2);
        hold(IDLE, 2);
        check(attackName().equals("R2"), "and R2 back again");
        ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = false);

        // In the middle of a block: near its edge the player would look past the chest, which is narrower than a block.
        command("execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 33");
        command("execute as @p at @s run setblock ~ ~ ~2 chest");
        ctx.waitTicks(8);
        tap(Button.LB);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>) && !hints(),
                "a chest opened with the mouse just after a button press belongs to the mouse");
        close();
        command("execute as @p at @s run setblock ~ ~ ~2 air");
    }

    /** A knocked desk moves the mouse a few pixels: the controller keeps the pointer. A real move takes over. */
    private void bumpedMouse() {
        hold(IDLE, 10);
        tap(Button.Y);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>), "Y opens the inventory after a chest");
        moveMouse(300, 200);
        tap(Button.DPAD_DOWN);
        check(TactileClient.controllerHasPointer(), "the controller has the pointer in an inventory");
        double at = ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow()));
        for (int i = 1; i <= 3; i++) {
            ctx.getInput().setCursorPos(300 + i * 2, 200);
            ctx.waitTicks(1);
        }
        check(TactileClient.controllerHasPointer() && ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) == at, "a bumped mouse doesn't take it (" + TactileClient.controllerHasPointer() + ", " + at + " to " + ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) + ")");
        for (int i = 1; i <= 8; i++) {
            ctx.getInput().setCursorPos(306 + i * 3, 200);
            ctx.waitTicks(1);
        }
        check(!TactileClient.controllerHasPointer() && !hints(), "a slow but real move does");
        close();
        tap(Button.LB);
        ctx.waitTicks(10);
        ctx.getInput().moveCursor(4, 0);
        ctx.waitTicks(2);
        check(attackName().equals("R2"), "nor does a bump while playing");
    }

    private void inBed() {
        command("time set 14000");
        command("gamerule spawn_mobs false");
        command("execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 40");
        command("execute as @p at @s run setblock ~ ~ ~2 white_bed[facing=south,part=foot]");
        command("execute as @p at @s run setblock ~ ~ ~3 white_bed[facing=south,part=head]");
        ctx.waitTicks(8);
        hold(state(0, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 10);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.InBedChatScreen), "L2 gets in bed");
        check(!ctx.computeOnClient(mc -> TactileClient.keyboardShown()), "the keyboard stays away in bed");
        check(selected().equals("Leave Bed"), "and Leave Bed is selected (" + selected() + ")");
        check(ctx.computeOnClient(mc -> mc.getLastInputType().isKeyboard()), "with its outline showing");
        ctx.takeScreenshot("player-in-bed");
        tap(Button.A);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> !mc.player.isSleeping() && mc.gui.screen() == null), "so A gets up");
        command("time set day");
        command("fill ~-5 ~ ~-5 ~5 ~1 ~5 air replace white_bed");
        command("execute as @p at @s run fill ~-1 ~ ~-1 ~1 ~ ~4 air replace white_bed");
        command("kill @e[type=item]");
    }

    private void credits() {
        tap(Button.LB);
        ctx.runOnClient(mc -> mc.gui.setScreen(new WinScreen(false, () -> mc.gui.setScreen(null))));
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ButtonHints.buttons(mc.gui.screen())).equals(java.util.List.of("a", "b")), "the credits offer A and B");
        tap(Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "and B leaves them");
    }

    private void stickInMenus() {
        tap(Button.MENU);
        hold(state(0, 0, 0, 0, FULL, 0, 0), 10);
        hold(IDLE, 2);
        check(ctx.computeOnClient(mc -> mc.getLastInputType().isKeyboard()) && !selected().isEmpty(),
                "the right stick leaves the selection showing in a menu with nothing to scroll");
        close();
    }

    private java.util.List<String> hintsAtSlot(int slot) {
        double[] at = slotCentre(ctx, slot);
        return ctx.computeOnClient(mc -> ButtonHints.buttons(mc.gui.screen(), at[0], at[1]));
    }

    private void craftingResult() {
        command("clear @a");
        command("give @a oak_planks 8");
        tap(Button.Y);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int from = menu.slots.stream().filter(s -> s.getItem().getCount() == 8).findFirst().orElseThrow().index;
            mc.gameMode.handleContainerInput(menu.containerId, from, 0, ContainerInput.PICKUP, mc.player);
            mc.gameMode.handleContainerInput(menu.containerId, 1, 1, ContainerInput.PICKUP, mc.player);
            mc.gameMode.handleContainerInput(menu.containerId, 3, 1, ContainerInput.PICKUP, mc.player);
            mc.gameMode.handleContainerInput(menu.containerId, from, 0, ContainerInput.PICKUP, mc.player);
        });
        ctx.waitTicks(5);
        check(hintsAtSlot(0).contains("a") && !hintsAtSlot(0).contains("x"), "X isn't offered on a crafting result, where it does nothing");
        close();
        command("clear @a");
    }

    private void bookButtons() {
        command("item replace entity @a weapon.mainhand with writable_book");
        command("execute as @p at @s run tp @s ~ ~ ~ 0 -30");
        ctx.waitTicks(5);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 5);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof BookEditScreen), "L2 opens a book to write in");
        tap(Button.DPAD_DOWN);
        check(!selected().isEmpty() && !ctx.computeOnClient(mc -> mc.gui.screen().getFocused() instanceof MultiLineEditBox),
                "the D-pad leaves a book's page for its buttons: " + selected());
        for (int i = 0; i < 4 && !selected().equals("Sign"); i++) tap(i % 2 == 0 ? Button.DPAD_LEFT : Button.DPAD_DOWN);
        check(selected().equals("Sign"), "the D-pad reaches Sign");
        close();
        command("clear @a");
    }

    private void bookTyping() {
        command("item replace entity @a weapon.mainhand with writable_book");
        ctx.waitTicks(5);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 5);
        tap(Button.A);
        check(ctx.computeOnClient(mc -> TactileClient.keyboardShown()), "A on a book's page brings the keyboard up");
        tap(Button.A);
        ctx.takeScreenshot("player-book-keyboard");
        tap(Button.B);
        check(!ctx.computeOnClient(mc -> TactileClient.keyboardShown()) && ctx.computeOnClient(mc -> mc.gui.screen() instanceof BookEditScreen),
                "B puts it away and stays in the book");
        for (int i = 0; i < 8 && !selected().equals("Done"); i++) tap(i % 2 == 0 ? Button.DPAD_DOWN : Button.DPAD_RIGHT);
        check(selected().equals("Done"), "the D-pad reaches Done");
        ctx.takeScreenshot("player-book-done");
        tap(Button.A);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null && mc.player.getMainHandItem()
                .get(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT).pages().getFirst().raw().length() == 1),
                "and A there saves what was typed");
        close();
        command("clear @a");
    }

    //? if >=1.21.5 {
    private void hintsBesideButtons() {
        command("gamemode creative @a");
        command("execute as @p at @s run tp @s ~ ~ ~ 0 60");
        command("execute at @p run setblock ~ ~ ~1 minecraft:test_instance_block");
        ctx.waitTicks(5);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.TestInstanceBlockEditScreen.class);
        hold(IDLE, 5);
        ctx.takeScreenshot("player-test-instance-hints");
        int[] edges = ctx.computeOnClient(mc -> new int[]{ButtonHints.rightEdge(mc.gui.screen()), mc.gui.screen().children().stream()
                .filter(AbstractWidget.class::isInstance).mapToInt(c -> ((AbstractWidget) c).getX()).min().orElse(0)});
        check(edges[0] <= edges[1], "the hints stay beside a test block's buttons: " + edges[0] + " of " + edges[1]);
        close();
        command("execute at @p run setblock ~ ~ ~1 minecraft:air");
        // The world closes next. A reply still on its way then makes Fabric's test tool wait forever.
        ctx.waitTicks(5);
    }
    //?}

    /** Leaving a list keeps its selection, for the buttons that act on it. */
    private void listSelection() {
        ctx.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen())));
        ctx.waitForScreen(CreateWorldScreen.class);
        hold(IDLE, 5);
        tap(Button.RB);
        reach("World Type: Default", Button.DPAD_DOWN);
        tap(Button.A);
        reach("Customize", Button.DPAD_RIGHT);
        tap(Button.A);
        ctx.waitForScreen(CreateFlatWorldScreen.class);
        hold(IDLE, 5);
        //? if >=1.21.9 {
        reach("Presets", Button.DPAD_DOWN);
        reach("Remove Layer", Button.DPAD_LEFT);
        //?} else
        /*reach("Remove Layer", Button.DPAD_DOWN);*/
        ctx.runOnClient(mc -> mc.gui.setScreen(new SelectWorldScreen(new TitleScreen())));
        ctx.waitFor(mc -> mc.gui.screen() instanceof SelectWorldScreen);
        ctx.waitTicks(20);
        tap(Button.DPAD_DOWN);
        ctx.takeScreenshot("player-world-list");
        tap(Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> mc.gui.screen().getCurrentFocusPath() != null), "Right in the world list keeps the world selected");
        // The older game never drops a list's selection, so Down finds the buttons for it switched on.
        //? if <1.21.9
        /*reach("Play Selected World", Button.DPAD_DOWN);*/
        reach("Create New World", /*? if >=1.21.9 {*/Button.DPAD_DOWN/*?} else {*//*Button.DPAD_RIGHT*//*?}*/);
        reach("Play Selected World", Button.DPAD_LEFT);
        reach("Edit", Button.DPAD_DOWN);
        reach("Delete", Button.DPAD_RIGHT);
        reach("Re-Create", Button.DPAD_RIGHT);
        ctx.setScreen(TitleScreen::new);
    }

    private void reach(String name, Button direction) {
        for (int i = 0; i < 8 && !selected().equals(name); i++) tap(direction);
        check(selected().equals(name), "the D-pad reaches " + name + ": " + selected());
    }

    private String selected() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            if (path == null || !(path.leafComponent() instanceof AbstractWidget w)) return "";
            String name = w.getMessage().getString();
            return name.isEmpty() ? w.getClass().getSimpleName() : name; // 1.21.1 doesn't name a book's arrows
        });
    }

    private void createWorldTabs() {
        ctx.waitForScreen(TitleScreen.class);
        tap(Button.LB);
        tap(Button.DPAD_DOWN);
        ctx.takeScreenshot("player-title-hints");
        check(hints() && ctx.computeOnClient(mc -> ButtonHints.screenBottom(mc.gui.screen()) <= mc.gui.screen().height - mc.font.lineHeight),
                "the title screen's hints sit above the version number");
        ctx.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen())));
        ctx.waitForScreen(CreateWorldScreen.class);
        hold(IDLE, 5);
        ctx.takeScreenshot("player-create-world-hints");
        check(ctx.computeOnClient(mc -> ButtonHints.buttons(mc.gui.screen())).containsAll(java.util.List.of("lb", "rb")),
                "creating a world hints that L1 and R1 change tabs");
        for (int i = 0; i < 3; i++) {
            tap(Button.RB);
            check(!selected().isEmpty(), "R1 leaves something selected: " + selected());
        }
        tap(Button.B);
        ctx.waitForScreen(TitleScreen.class);
    }
}
