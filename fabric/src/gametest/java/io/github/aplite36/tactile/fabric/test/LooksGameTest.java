package io.github.aplite36.tactile.fabric.test;

import com.mojang.authlib.GameProfile;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.compat.BookPage;
import io.github.aplite36.tactile.fabric.gui.ButtonHints;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.fabric.mixin.SpectatorGuiAccessor;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
//? if !neoforge
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.CrafterSlot;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.spectator.SpectatorMenu;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.narration.ScreenNarrationCollector;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.telemetry.TelemetryEventWidget;
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** What every menu shows while the controller is in use: hints, the pointer, and nothing covered up. */
public final class LooksGameTest implements FabricClientGameTest {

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
            spectator();
            book();
            search();
            longNames();
            offhand();
            textBox();
            resize();
            keyBinds();
            tabs();
            telemetry();
            recipeTooltip();
            narrator();
            carrying();
            bundleTip();
            creative();
            crafter();
            chatWithoutKeyboard();
            chatTop();
            hintsBesideChat();
            signs();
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
        hold(IDLE, 1);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    private void size(int width, int height) {
        ctx.getInput().resizeWindow(width, height);
        ctx.waitTicks(4);
    }

    private static Stream<GameParts.SlotAt> slots(Minecraft mc) {
        return GameParts.slots(mc.gui.screen()).stream();
    }

    private static GameParts.SlotAt slotWith(Minecraft mc, String item) {
        return slots(mc)
                .filter(w -> BuiltInRegistries.ITEM.getKey(w.slot().getItem().getItem()).getPath().equals(item))
                .findFirst().orElseThrow();
    }

    private void pointAt(String item) {
        ctx.runOnClient(mc -> {
            GameParts.SlotAt w = slotWith(mc, item);
            TactileClient.testMoveCursor(w.centreX(), w.centreY());
        });
        hold(IDLE, 2);
    }

    private boolean pointerOn(String item) {
        return ctx.computeOnClient(mc -> slotWith(mc, item).contains(
                mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())));
    }

    private void resize() {
        int w = ctx.computeOnClient(mc -> mc.getWindow().getWidth()), h = ctx.computeOnClient(mc -> mc.getWindow().getHeight());
        command("give @a cobblestone 64");
        ctx.waitTicks(3);
        tap(Button.Y);
        pointAt("cobblestone");
        size(w + 140, h + 60);
        check(pointerOn("cobblestone"), "the pointer stays on its slot when the window is resized");
        size(w, h);
        check(pointerOn("cobblestone"), "and when it's put back");
        for (int corner = 0; corner < 2; corner++) {
            boolean far = corner == 1;
            ctx.runOnClient(mc -> TactileClient.testMoveCursor(far ? mc.getWindow().getGuiScaledWidth() - 2 : 2, 2));
            hold(IDLE, 2);
            size(w - 140, h);
            check(ctx.computeOnClient(mc -> {
                double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
                return x >= 0 && y >= 0 && x < mc.getWindow().getGuiScaledWidth() && y < mc.getWindow().getGuiScaledHeight();
            }), "a pointer in the top " + (far ? "right" : "left") + " corner stays on screen when the window shrinks");
            size(w, h);
        }
        close();
        open(mc -> new ChatScreen("", false));
        check(TactileClient.keyboardShown(), "chat brings up the keyboard");
        size(w - 140, h);
        check(ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) < -500,
                "with the keyboard up, the pointer stays out of the way when the window is resized");
        size(w, h);
        close();
    }

    private List<String> hints() {
        return ctx.computeOnClient(mc -> ButtonHints.shown(mc.gui.screen()));
    }

    private void open(Function<Minecraft, Screen> screen) {
        tap(Button.R4);
        ctx.runOnClient(mc -> mc.gui.setScreen(screen.apply(mc)));
        hold(IDLE, 4);
    }

    private void keyBinds() {
        open(mc -> new KeyBindsScreen(null, mc.options));
        check(hints().equals(List.of("a Select", "b Back")), "Key Binds says what A and B do " + hints());
        ctx.runOnClient(mc -> ((KeyBindsScreen) mc.gui.screen()).selectedKey = mc.options.keyShift);
        check(hints().equals(List.of("b Cancel")), "waiting for a key, it only says B cancels " + hints());
        close();
    }

    private void tabs() {
        open(mc -> new StatsScreen(null, mc.player.getStats()));
        //? if >=1.21.9 {
        setOtherTabs(true);
        check(hints().equals(List.of("a Select", "lb", "rb Tabs", "b Back")), "a page with tabs says L1 and R1 change them " + hints());
        setOtherTabs(false);
        check(hints().equals(List.of("a Select", "b Back")), "but not while the others are greyed out " + hints());
        //?} else
        /*check(hints().equals(List.of("a Select", "b Back")), "statistics have buttons here instead of tabs " + hints());*/
        close();
    }

    //? if >=1.21.9 {
    private void setOtherTabs(boolean active) {
        ctx.runOnClient(mc -> {
            TabNavigationBar bar = (TabNavigationBar) mc.gui.screen().children().stream().filter(TabNavigationBar.class::isInstance).findFirst().orElseThrow();
            for (int i = 1; i < bar.getTabs().size(); i++) bar.setTabActiveState(i, active);
        });
    }
    //?}

    private void recipeTooltip() {
        Component vanilla = Component.translatable("gui.recipebook.moreRecipes");
        tap(Button.R4);
        check(ctx.computeOnClient(mc -> TactileClient.mouseText(vanilla).getString()).equals("Press X for more"), "the recipe book names X");
        ctx.getInput().pressKey(options -> options.keyChat);
        ctx.waitTicks(3);
        close();
        check(ctx.computeOnClient(mc -> TactileClient.mouseText(vanilla)) == vanilla, "and the mouse again once the keyboard is in use");
    }

    private void telemetry() {
        open(mc -> new TelemetryInfoScreen(null, mc.options));
        int list = ctx.computeOnClient(mc -> mc.gui.screen().children().stream().filter(TelemetryEventWidget.class::isInstance)
                .mapToInt(c -> ((TelemetryEventWidget) c).getY() + ((TelemetryEventWidget) c).getHeight()).findFirst().orElseThrow());
        int hints = ctx.computeOnClient(mc -> ButtonHints.topEdge(mc.gui.screen()));
        check(hints >= list, "the hints start below the telemetry list: " + hints + ", " + list);
        close();
    }

    private void death() {
        command("kill @a");
        ctx.waitFor(mc -> mc.gui.screen() instanceof DeathScreen);
        check(hints().isEmpty(), "nothing to press while the death screen's buttons are grey " + hints());
        ctx.waitFor(mc -> mc.gui.screen().children().stream().allMatch(c -> ((AbstractWidget) c).active));
        check(hints().equals(List.of("a Select")), "and A once they aren't " + hints());
        tap(Button.A);
        ctx.waitFor(mc -> mc.gui.screen() == null && mc.player.isAlive());
    }

    private void narrator() {
        command("clear @a");
        command("recipe give @a *");
        tap(Button.Y);
        ctx.runOnClient(mc -> GameParts.recipeBook(mc.gui.screen()).toggleVisibility());
        ctx.waitTicks(5);
        String read = ctx.computeOnClient(mc -> GameParts.recipes(mc.gui.screen()).map(b -> {
            ScreenNarrationCollector voice = new ScreenNarrationCollector();
            voice.update(b::updateWidgetNarration, net.minecraft.client.gui.narration.NarrationTrigger.MOUSE);
            return voice.collectNarrationText(true);
        }).collect(Collectors.joining(" ")));
        check(read.contains("Press X for more") && !read.contains("Right"), "the narrator names X for more recipes too: " + read);
        ctx.runOnClient(mc -> GameParts.recipeBook(mc.gui.screen()).toggleVisibility());
        close();
    }

    private void hintsBesideChat() {
        var menus = TactileClient.config().menus;
        menus.hudHints = true;
        menus.hudHintsSide = TactileConfig.HintSide.RIGHT;
        tap(Button.R4);
        double chatWidth = ctx.computeOnClient(mc -> mc.options.chatWidth().get());
        check(ctx.computeOnClient(mc -> TactileClient.chatLift()) > 0, "chat moves up over hints on the right that it would run into");
        ctx.runOnClient(mc -> mc.options.chatWidth().set(0.0));
        check(ctx.computeOnClient(mc -> TactileClient.chatLift()) == 0, "and stays put when it's narrow enough");
        ctx.runOnClient(mc -> mc.options.chatWidth().set(chatWidth));
        menus.hudHints = false;
    }

    private void chatTop() {
        for (int i = 0; i < 25; i++) command("say line " + i);
        tap(Button.DPAD_DOWN);
        check(TactileClient.keyboardShown(), "chat opens with the keyboard");
        ctx.runOnClient(mc -> ((EditBox) mc.gui.screen().getFocused()).setValue("/")); // the command row makes the keyboard taller
        ctx.waitTicks(4);
        double cut = ctx.computeOnClient(mc -> TactileClient.chatTop(mc) - TactileClient.chatLift());
        double lines = ctx.computeOnClient(mc -> (mc.getWindow().getGuiScaledHeight() - 40 - TactileClient.chatTop(mc)) / 9.0);
        check(cut >= 0 && cut < 9 && lines == Math.rint(lines), "chat starts with a whole line: " + cut + ", " + lines);
        ctx.takeScreenshot("looks-chat-top");
        tap(Button.B);
        close();
    }

    private void carrying() {
        command("clear @a");
        for (String item : new String[]{"cobblestone 64", "dirt 5", "bundle[bundle_contents=[{id:stone,count:3}]]"}) command("give @a " + item);
        ctx.waitTicks(4);
        tap(Button.Y);
        pointAt("cobblestone");
        tap(Button.A);
        pointAt("dirt");
        check(hints().equals(List.of("a Swap", "b Exit")), "over a different item, only a swap is offered " + hints());
        tap(Button.X);
        check(carried().equals("dirt") && ctx.computeOnClient(mc -> slotWith(mc, "cobblestone").slot().getItem().getCount()) == 64,
                "which is what X does there too");
        pointAt("bundle");
        //? if >=1.21.9 {
        check(hints().equals(List.of("a Add to bundle", "b Exit")), "over a bundle, A adds to it " + hints());
        tap(Button.A);
        //?} else {
        /*check(hints().equals(List.of("a Swap", "x Add to bundle", "b Exit")), "over a bundle, X adds to it " + hints());
        tap(Button.X);
        *///?}
        check(carried().equals("air"), "and it does");
        tap(Button.A);
        ctx.runOnClient(mc -> {
            GameParts.SlotAt w = slots(mc).filter(s -> !s.slot().hasItem() && s.slot().container instanceof Inventory).findFirst().orElseThrow();
            TactileClient.testMoveCursor(w.centreX(), w.centreY());
        });
        hold(IDLE, 2);
        check(hints().equals(List.of("a Place", "x Take one out", "b Exit")), "a full bundle over an empty slot takes one out with X " + hints());
        close();
    }

    private String carried() {
        return ctx.computeOnClient(mc -> BuiltInRegistries.ITEM.getKey(((AbstractContainerScreen<?>) mc.gui.screen())
                .getMenu().getCarried().getItem()).getPath());
    }

    private void bundleTip() {
        tap(Button.R4);
        check(ctx.computeOnClient(mc -> TactileClient.mouseText(Component.translatable("tutorial.bundleInsert.description")).getString())
                .equals("Press " + TactileClient.BUNDLE_BUTTON.toUpperCase(java.util.Locale.ROOT) + " to add items"), "the bundle tip names the button that adds items");
        check(ctx.computeOnClient(mc -> TactileClient.tutorialPicture(TutorialToast.Icons.RIGHT_CLICK).getPath()).endsWith(TactileClient.BUNDLE_BUTTON),
                "the picture beside the bundle tip is the same button");
    }

    private void creative() {
        command("gamemode creative @a");
        command("clear @a");
        command("item replace entity @a hotbar.0 with diamond_sword");
        ctx.waitTicks(5);
        tap(Button.Y);
        for (int i = 0; i < 16 && !ctx.computeOnClient(mc -> slots(mc).anyMatch(w -> w.slot().hasItem()
                && w.slot().getItem().is(Items.STONE))); i++) tap(Button.RB);
        pointAt("diamond_sword");
        check(hints().equals(List.of("a Take", "y Delete", "lb", "rb Tabs", "b Exit")), "Y deletes hotbar items while a list is open " + hints());
        tap(Button.Y);
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(0).isEmpty()), "and it does");
        pointAt("stone");
        check(hints().equals(List.of("a Take", "y Take a stack", "lb", "rb Tabs", "b Exit")), "Y takes a whole stack from a list " + hints());
        tap(Button.Y);
        check(ctx.computeOnClient(mc -> ((AbstractContainerScreen<?>) mc.gui.screen()).getMenu().getCarried().getCount()) == 64, "and it does");
        pointAt("granite");
        check(hints().equals(List.of("a Delete", "x Delete one", "lb", "rb Tabs", "b Exit")), "putting a stack back into a list deletes it " + hints());
        tap(Button.A);
        check(carried().equals("air"), "and it does");
        close();
        command("gamemode survival @a");
        ctx.waitTicks(3);
    }

    private void crafter() {
        command("clear @a");
        openBlock("crafter[orientation=up_north]");
        ctx.runOnClient(mc -> {
            GameParts.SlotAt w = slots(mc).filter(s -> s.slot() instanceof CrafterSlot).findFirst().orElseThrow();
            TactileClient.testMoveCursor(w.centreX(), w.centreY());
        });
        hold(IDLE, 2);
        check(hints().equals(List.of("a Turn slot off", "b Exit")), "A turns an empty crafter slot off " + hints());
        tap(Button.A);
        check(hints().equals(List.of("a Turn slot on", "b Exit")), "and on again " + hints());
        close();
    }

    private void chatWithoutKeyboard() {
        TactileClient.config().menus.onScreenKeyboard = false;
        tap(Button.DPAD_DOWN);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ChatScreen && !TactileClient.hintsShown(mc.gui.screen())), "no hints over chat's text box");
        close();
        TactileClient.config().menus.onScreenKeyboard = true;
    }

    private void offhand() {
        var menus = TactileClient.config().menus;
        var side = menus.hudHintsSide;
        menus.hudHints = true;
        menus.hudHintsSide = TactileConfig.HintSide.LEFT;
        command("clear @a");
        ctx.waitFor(mc -> mc.player.getInventory().isEmpty());
        int before = ctx.computeOnClient(mc -> ButtonHints.hudHeight(427));
        command("item replace entity @a weapon.offhand with shield");
        ctx.waitFor(mc -> !mc.player.getOffhandItem().isEmpty());
        int after = ctx.computeOnClient(mc -> ButtonHints.hudHeight(427));
        check(after == before + 22, "in a small window the hints move above the off-hand slot: " + before + ", " + after);
        check(ctx.computeOnClient(mc -> ButtonHints.hudHeight(854)) < before + 22, "in a big one they fit beside it");
        menus.hudHintsSide = TactileConfig.HintSide.RIGHT;
        check(ctx.computeOnClient(mc -> ButtonHints.hudHeight(427)) == before, "on the other side they stay put");
        menus.hudHints = false;
        menus.hudHintsSide = side;
    }

    private void openBlock(String block) {
        command("execute as @p at @s run fill ~-1 ~ ~1 ~1 ~2 ~3 air");
        boolean onWall = block.contains("wall_sign");
        // In the middle of a block: near its edge the player would look past a narrow one.
        command("execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 " + (onWall ? 21 : 33));
        if (onWall) command("execute as @p at @s run setblock ~ ~ ~3 stone");
        command("execute as @p at @s run setblock ~ ~ ~2 " + block);
        ctx.waitTicks(6);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 8);
    }

    private void signs() {
        for (String sign : new String[]{"oak_sign[rotation=8]", "oak_hanging_sign[rotation=8]", "oak_wall_sign[facing=north]"}) {
            openBlock(sign);
            check(TactileClient.keyboardShown(), "the keyboard comes up on " + sign);
            int text = ctx.computeOnClient(mc -> GameParts.signTextBottom(mc.gui.screen()));
            ctx.takeScreenshot("looks-" + sign.substring(0, sign.indexOf('[')));
            check(text <= TactileClient.keyboardRows()[0], "all four lines show above it: " + text + ", " + TactileClient.keyboardRows()[0]);
            close();
        }
    }

    private void book() {
        command("item replace entity @a weapon.mainhand with writable_book");
        command("execute as @p at @s run fill ~-1 ~ ~1 ~1 ~2 ~3 air");
        command("execute as @p at @s run tp @s ~ ~ ~ 0 -60");
        ctx.waitTicks(4);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 6);
        tap(Button.A);
        check(TactileClient.keyboardShown(), "A types in a book");
        for (int line = 0; line < 14; line++) {
            int row = line;
            ctx.runOnClient(mc -> GameParts.writePage(mc.gui.screen(), "a\n".repeat(row) + "a"));
            ctx.waitTicks(2);
            int top = ctx.computeOnClient(mc -> BookPage.top(mc.gui.screen())) + 4 + line * 9;
            int[] keyboard = TactileClient.keyboardRows();
            check(top + 9 <= keyboard[0] || top >= keyboard[1], "line " + (line + 1) + " shows while typing on it: " + top + ", "
                    + keyboard[0] + " to " + keyboard[1]);
        }
        tap(Button.B);
        for (int i = 0; i < 4 && !selected().equals("Sign"); i++) tap(Button.DPAD_DOWN);
        // The way down leads to Done before 26.4.
        //? if <26.4
        /*tap(Button.DPAD_LEFT);*/
        check(selected().equals("Sign"), "the D-pad goes down from a book's page to Sign, now " + selected());
        tap(Button.DPAD_RIGHT);
        check(selected().equals("Done"), "and right to Done, now " + selected());
        close();
    }

    private String selected() {
        return ctx.computeOnClient(mc -> {
            var path = mc.gui.screen().getCurrentFocusPath();
            return path != null && path.leafComponent() instanceof AbstractWidget w ? w.getMessage().getString() : "";
        });
    }

    private String spectatorItem() {
        return ctx.computeOnClient(mc -> {
            SpectatorMenu menu = ((SpectatorGuiAccessor) mc.gui.hud.getSpectatorGui()).tactile$getMenu();
            return menu == null ? "closed" : menu.getSelectedItem().getName().getString();
        });
    }

    private void spectator() {
        int slot = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
        command("gamemode spectator @a");
        hold(IDLE, 5);
        check(spectatorItem().equals("closed"), "the spectator menu starts closed");
        tap(Button.RB);
        check(spectatorItem().equals("Close Menu"), "alone, closing is all there is: " + spectatorItem());
        tap(Button.RB);
        check(spectatorItem().equals("Close Menu"), "and moving on from it doesn't choose it: " + spectatorItem());
        tap(Button.B);
        world.getServer().runOnServer(server -> {
            ServerPlayer me = server.getPlayerList().getPlayers().getFirst();
            GameProfile profile = new GameProfile(UUID.randomUUID(), "Other");
            //? if neoforge {
            /*ServerPlayer other = net.neoforged.neoforge.common.util.FakePlayerFactory.get(server.overworld(), profile);
            *///?} else
            ServerPlayer other = FakePlayer.get(server.overworld(), profile);
            me.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(other)));
        });
        ctx.waitTicks(5);
        tap(Button.RB);
        check(spectatorItem().equals("Teleport to Player"), "R1 opens it on the first item: " + spectatorItem());
        tap(Button.DPAD_UP);
        check(spectatorItem().equals("Other"), "D-pad up opens the list on the first player: " + spectatorItem());
        tap(Button.B);
        tap(Button.RB);
        check(ctx.computeOnClient(mc -> ButtonHints.shownInGame()).equals(List.of("lb", "rb Move", "dpad_up Select", "b Close")),
                "and the hints say how to use it " + ctx.computeOnClient(mc -> ButtonHints.shownInGame()));
        tap(Button.LB);
        check(spectatorItem().equals("Close Menu"), "L1 goes round to the last item: " + spectatorItem());
        tap(Button.DPAD_UP);
        check(spectatorItem().equals("closed"), "D-pad up chooses it");
        tap(Button.DPAD_UP);
        check(!spectatorItem().equals("closed"), "D-pad up opens the menu too");
        tap(Button.B);
        check(spectatorItem().equals("closed"), "and B closes it");
        check(slot == ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()), "the hotbar slot didn't change meanwhile");
        command("gamemode survival @a");
        hold(IDLE, 5);
        tap(Button.RB);
        check(slot != ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()), "R1 changes slot again afterwards");
        tap(Button.LB);
    }

    private void textBox() {
        open(mc -> new DirectJoinServerScreen(null, joined -> { }, new ServerData("", "", ServerData.Type.OTHER)));
        check(hints().equals(List.of("a Type", "b Back")), "on a text box, A types " + hints());
        open(mc -> new WinScreen(false, () -> { }));
        check(hints().equals(List.of("a Speed up", "b Back")), "the credits can be sped up or left " + hints());
        close();
    }

    /** Long names and choices show in full at the scale of a 1260x819 window, 420 wide. */
    private void longNames() {
        ctx.getInput().resizeWindow(840, 480);
        ctx.waitTicks(3);
        for (SettingsScreen.Page page : List.of(SettingsScreen.Page.MAIN, SettingsScreen.Page.ADVANCED)) {
            open(mc -> new SettingsScreen(null, SettingsScreen.Section.STICKS));
            ctx.runOnClient(mc -> ((SettingsScreen) mc.gui.screen()).openPage(page));
            ctx.waitTicks(3);
            List<String> cut = ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).cutOffNames());
            check(cut.isEmpty(), "names cut off on " + page + ": " + cut);
        }
        close();
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
    }

    private void search() {
        command("gamemode creative @a");
        ctx.waitFor(mc -> mc.player.isCreative());
        tap(Button.Y);
        for (int i = 0; i < 16 && ctx.computeOnClient(mc -> searchBox(mc).isEmpty()); i++) tap(Button.RB);
        int bottom = ctx.computeOnClient(mc -> {
            EditBox box = searchBox(mc).orElseThrow();
            TactileClient.testMoveCursor(box.getX() + 5, box.getY() + 5);
            return box.getY() + box.getHeight();
        });
        tap(Button.A);
        ctx.waitTicks(3);
        check(TactileClient.keyboardShown(), "A on the search box brings up the keyboard");
        check(TactileClient.keyboardRows()[0] >= bottom + 36, "the first two rows found stay in view: " + bottom + ", " + TactileClient.keyboardRows()[0]);
        close();
        command("gamemode survival @a");
        ctx.waitFor(mc -> !mc.player.isCreative());
    }

    private static Optional<EditBox> searchBox(Minecraft mc) {
        return mc.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).filter(EditBox::isVisible).findFirst();
    }
}
