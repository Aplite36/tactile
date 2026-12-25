package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.ButtonHints;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
//? if !neoforge
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.FULL;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.press;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.slotCentre;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.state;

/** Things other mods add or listen to, played out without those mods. */
public final class CompatGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            ctx.waitTicks(40);
            world.getServer().runCommand("gamemode survival @a");
            ctx.waitTicks(5);
            scrollOverASlot();
            //? if >=1.21.9 {
            world.getServer().runCommand("item replace entity @p container.9 with minecraft:bundle[bundle_contents=[{id:'minecraft:stone'},{id:'minecraft:dirt'},{id:'minecraft:apple'}]]");
            ctx.waitTicks(10);
            scrollABundle();
            //?} else
            /*System.out.println("[tactile-gametest] skipped: picking an item in a bundle, which came in 1.21.2");*/
            world.getServer().runCommand("gamemode creative @p");
            ctx.waitTicks(10);
            scrollTheCreativeList();
            world.getServer().runCommand("gamemode survival @p");
            ctx.waitTicks(10);
            modTextBox();
            slowPressOnATextBox();
            nothingToSelect();
            hintsAboveTheItemList();
        } finally {
            TactileClient.simulate(null);
        }
    }

    private void hold(ControllerState s, int ticks) {
        TactileClient.simulate(s);
        ctx.waitTicks(ticks);
    }

    /** Mouse Tweaks and others move items when the wheel turns over a slot. */
    private void scrollOverASlot() {
        int[] wheel = {0};
        ctx.runOnClient(mc -> {
            mc.gui.setScreen(new InventoryScreen(mc.player));
            //? if neoforge {
            /*Screen inventory = mc.gui.screen();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Pre.class, e -> {
                if (e.getScreen() == inventory) wheel[0]++;
            });
            *///?} else {
            ScreenMouseEvents.allowMouseScroll(mc.gui.screen()).register((s, x, y, dx, dy) -> {
                wheel[0]++;
                return true;
            });
            //?}
        });
        ctx.waitTicks(3);
        double[] slot = slotCentre(ctx, 9);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(slot[0], slot[1]));
        hold(state(0, 0, 0, 0, -FULL, 0, 0), 15);
        hold(IDLE, 2);
        check(wheel[0] == 0, "the right stick over a slot doesn't turn the wheel for other mods (" + wheel[0] + ")");
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(5, 60));
        hold(state(0, 0, 0, 0, -FULL, 0, 0), 15);
        hold(IDLE, 2);
        check(wheel[0] > 0, "beside the inventory it still does, for lists other mods put there (" + wheel[0] + ")");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    //? if >=1.21.9 {
    private void scrollABundle() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        ctx.waitTicks(3);
        double[] slot = slotCentre(ctx, 9);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(slot[0], slot[1]));
        ctx.waitTicks(3);
        hold(state(0, 0, 0, 0, -FULL, 0, 0), 5);
        hold(IDLE, 2);
        int picked = ctx.computeOnClient(mc -> net.minecraft.world.item.BundleItem.getSelectedItemIndex(mc.player.inventoryMenu.getSlot(9).getItem()));
        check(picked >= 0, "the right stick over a bundle still picks an item in it (" + picked + ")");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }
    //?}

    private void scrollTheCreativeList() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false)));
        ctx.waitTicks(5);
        double[] slot = slotCentre(ctx, 0);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(slot[0], slot[1]));
        String before = firstCreativeItem();
        hold(state(0, 0, 0, 0, -FULL, 0, 0), 15);
        hold(IDLE, 2);
        check(!before.equals(firstCreativeItem()), "the right stick over a slot still scrolls the creative list (" + before + " to " + firstCreativeItem() + ")");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    private String firstCreativeItem() {
        return ctx.computeOnClient(mc -> ((CreativeModeInventoryScreen) mc.gui.screen()).getMenu().getSlot(0).getItem().toString());
    }

    /** A mod's screen that draws everything itself: the game knows of no widget in it. */
    private static final class ModScreen extends Screen {
        final StringBuilder typed = new StringBuilder();
        boolean focusOnPress = true;
        double clickedX = -1, clickedY = -1;
        final GuiEventListener box = new GuiEventListener() {
            private boolean focused;

            @Override
            public void setFocused(boolean on) {
                focused = on;
                Minecraft.getInstance().onTextInputFocusChange(this, on);
            }

            @Override
            public boolean isFocused() {
                return focused;
            }
        };

        ModScreen() {
            super(Component.literal("A mod's screen"));
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            clickedX = event.x();
            clickedY = event.y();
            if (focusOnPress) box.setFocused(event.y() > height - 40);
            return true;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            if (!focusOnPress) box.setFocused(event.y() > height - 40);
            return true;
        }

        @Override
        public boolean charTyped(CharacterEvent event) {
            if (box.isFocused()) typed.appendCodePoint(event.codepoint());
            return box.isFocused();
        }
    }

    private ModScreen openModScreen() {
        ModScreen s = ctx.computeOnClient(mc -> {
            ModScreen m = new ModScreen();
            mc.gui.setScreen(m);
            return m;
        });
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(s.width / 2.0, s.height - 15));
        return s;
    }

    /** REI's search box isn't one of the game's text boxes, and isn't in the screen's list of widgets. */
    private void modTextBox() {
        ModScreen s = openModScreen();
        hold(press(Button.R_PAD_CLICK), 2);
        hold(IDLE, 4);
        check(TactileClient.keyboardShown(), "pressing a mod's own text box opens the on-screen keyboard");
        ctx.takeScreenshot("compat-mod-text-box");
        hold(press(Button.A), 2);
        hold(IDLE, 2);
        check(s.typed.length() == 1, "A types a letter in it (" + s.typed + ")");
        hold(press(Button.B), 2);
        hold(IDLE, 3);
        check(!TactileClient.keyboardShown() && !s.box.isFocused() && ctx.computeOnClient(mc -> mc.gui.screen()) == s,
                "B closes the keyboard and leaves the box, not the screen");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    /** JEI's search box is picked as the button comes up, not as it goes down. */
    private void slowPressOnATextBox() {
        ModScreen s = openModScreen();
        s.focusOnPress = false;
        hold(press(Button.R_PAD_CLICK), 20);
        hold(IDLE, 4);
        check(TactileClient.keyboardShown(), "a slow press on a box that waits for the button to come up opens the keyboard");
        hold(press(Button.B), 2);
        hold(IDLE, 3);
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    /** Recipe windows of REI and JEI only take clicks: there's no widget for the D-pad to go to. */
    private void nothingToSelect() {
        ModScreen s = openModScreen();
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(-1000, -1000));
        hold(press(Button.DPAD_LEFT), 2);
        hold(IDLE, 3);
        hold(press(Button.A), 2);
        hold(IDLE, 2);
        check(Math.abs(s.clickedX - (s.width / 2.0 - 9)) < 1.5 && Math.abs(s.clickedY - s.height / 2.0) < 1.5,
                "on a screen with nothing to select the D-pad moves the pointer and A clicks (" + s.clickedX + ", " + s.clickedY + ")");
        hold(state(0, 0, FULL, 0, 0, 0, 0), 5);
        hold(press(Button.A), 2);
        hold(IDLE, 2);
        check(s.clickedY < s.height / 2.0 - 20, "so does the left stick (" + s.clickedY + ")");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }

    /** REI and JEI keep their own buttons in the corner where the hints go. */
    private void hintsAboveTheItemList() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        hold(press(Button.DPAD_DOWN), 2);
        hold(IDLE, 3);
        ctx.runOnClient(mc -> {
            Screen s = mc.gui.screen();
            check(ButtonHints.screenBottom(s) == s.height, "without an item list mod the hints sit in the corner");
            ButtonHints.itemList = true;
            check(ButtonHints.screenBottom(s) <= s.height - 20, "with one they leave its row of buttons free");
        });
        ctx.waitTicks(2);
        ctx.takeScreenshot("compat-hints-above-item-list");
        ctx.runOnClient(mc -> ButtonHints.itemList = false);
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
    }
}
