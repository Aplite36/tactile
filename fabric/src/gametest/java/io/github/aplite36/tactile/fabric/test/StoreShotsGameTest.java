package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.BatteryStatus;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ConnectionType;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import java.nio.file.Path;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.FULL;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.press;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.state;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.typeOnRightPad;

/**
 * Large, clean screenshots for the Modrinth and GitHub pages. Only runs when the environment
 * variable TACTILE_STORE_SHOTS names a folder to save them in, so the normal test run skips it.
 */
public final class StoreShotsGameTest implements FabricClientGameTest {
    private static final int W = 1920, H = 1080;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String dir = System.getenv("TACTILE_STORE_SHOTS");
        if (dir == null || dir.isBlank()) return;
        Path out = Path.of(dir);
        ctx.getInput().resizeWindow(W, H);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(4);
            mc.options.showAutosaveIndicator().set(false);
            mc.options.renderDistance().set(5);
            mc.options.simulationDistance().set(5);
            mc.resizeGui();
        });
        try (TestSingleplayerContext world = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(s -> {
                    s.setSeed("tactile");
                    s.setAllowCommands(true);
                })
                .create()) {
            var server = world.getServer();
            server.runCommand("gamerule doDaylightCycle false");
            server.runCommand("gamerule doWeatherCycle false");
            server.runCommand("time set 1000");
            server.runCommand("weather clear");
            server.runCommand("gamemode survival @a");
            for (String item : new String[]{"diamond_pickaxe", "iron_sword", "bow", "oak_log 32", "cobblestone 48",
                    "torch 24", "bread 12", "arrow 40", "crafting_table", "oak_planks 64", "glass 16", "apple 5"}) {
                server.runCommand("give @a minecraft:" + item);
            }
            settle(ctx, world);
            ctx.waitTicks(40);
            // Stand on a small stone pillar above the trees, looking out over the land.
            server.runCommand("execute as @a at @s run tp @s ~ ~22 ~");
            ctx.waitTicks(2);
            server.runCommand("execute as @a at @s run fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 minecraft:stone_bricks");
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                mc.player.setXRot(24);
                mc.player.setYRot(150);
                mc.gui.hud.getChat().clearMessages(true);
                mc.gui.toastManager().clear();
            });
            settle(ctx, world);
            ctx.waitTicks(20);

            shot(ctx, out, "01-world");
            ctx.runOnClient(mc -> mc.gui.hud.toggle());
            ctx.waitTicks(2);
            shot(ctx, out, "02-world-no-hud");
            ctx.runOnClient(mc -> mc.gui.hud.toggle());

            // In-game hints for the main buttons.
            TactileClient.simulate(IDLE);
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = true);
            ctx.waitTicks(2);
            shot(ctx, out, "03-hud-hints");
            ctx.runOnClient(mc -> TactileClient.config().menus.hudHints = false);

            // Inventory with the stick pointer over a stack.
            TactileClient.simulate(press(Button.Y));
            ctx.waitTicks(3);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> pointAt(mc, net.minecraft.world.item.Items.OAK_PLANKS, 3, 2));
            ctx.waitTicks(3);
            shot(ctx, out, "05-inventory-pointer");
            TactileClient.simulate(press(Button.A)); // pick the stack up
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            // Hold R2 and go over a few slots: the stack spreads out.
            ControllerState spread = state(0, 0, 0, 0, 0, 0, FULL);
            for (int column = 0; column < 4; column++) {
                int right = 18 * column;
                ctx.runOnClient(mc -> pointAt(mc, null, 5 + right, 4 + 18));
                ctx.waitTicks(2);
                TactileClient.simulate(spread);
                ctx.waitTicks(2);
            }
            shot(ctx, out, "06-inventory-carrying");
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(4);

            // Chat with the on-screen keyboard, part way through a message.
            TactileClient.simulate(press(Button.DPAD_DOWN));
            ctx.waitTicks(3);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> {
                if (mc.gui.screen() != null && mc.gui.screen().getFocused()
                        instanceof net.minecraft.client.gui.components.EditBox box) box.setValue("gg, meet at the cav");
            });
            typeOnRightPad(ctx, 0.6, 0.3); // leave a thumb resting on the right pad
            ctx.runOnClient(mc -> {
                if (mc.gui.screen() != null && mc.gui.screen().getFocused()
                        instanceof net.minecraft.client.gui.components.EditBox box) box.setValue("gg, meet at the cave");
            });
            TactileClient.simulate(new ControllerState(900000, Button.R_PAD_TOUCH.bit | Button.L_PAD_TOUCH.bit, 0, 0, 0, 0, 0, 0,
                    -9000, 4000, 1000, 6000, -2000, 1000, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1));
            ctx.waitTicks(3);
            shot(ctx, out, "07-chat-keyboard");
            TactileClient.simulate(IDLE);
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(4);

            // A command, with the suggestions above the keyboard.
            TactileClient.simulate(press(Button.DPAD_DOWN));
            ctx.waitTicks(3);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> {
                if (mc.gui.screen() != null && mc.gui.screen().getFocused()
                        instanceof net.minecraft.client.gui.components.EditBox box) box.setValue("/give @s cobb");
            });
            ctx.waitTicks(6);
            shot(ctx, out, "09-command-keyboard");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(4);

            // A chest with something in it.
            server.runCommand("execute as @p at @s anchored eyes run setblock ^ ^ ^2 minecraft:chest");
            for (String line : new String[]{"0 bread 14", "1 iron_ingot 23", "2 coal 41", "4 oak_sapling 6", "9 white_wool 11",
                    "10 string 9", "12 golden_carrot 7", "13 emerald 5", "20 map", "22 lapis_lazuli 17"}) {
                String[] w = line.split(" ", 2);
                server.runCommand("execute as @p at @s anchored eyes run item replace block ^ ^ ^2 container." + w[0] + " with minecraft:" + w[1]);
            }
            ctx.waitTicks(4);
            ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
            TactileClient.simulate(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0));
            ctx.waitTicks(2);
            TactileClient.simulate(IDLE);
            ctx.waitTicks(10);
            shot(ctx, out, "04-chest");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            server.runCommand("execute as @p at @s anchored eyes run setblock ^ ^ ^2 minecraft:air");
            ctx.waitTicks(10);

            showConnected();
            // Tactile's own screens, with a few inputs held so the controller picture lights up.
            ControllerState showcase = state(Button.L4.bit | Button.R5.bit, 0, 0, FULL * 2 / 3, FULL / 3, FULL / 4, 0);
            TactileClient.simulate(showcase);
            ctx.runOnClient(mc -> mc.gui.setScreen(new QuickMenuScreen(null)));
            ctx.waitTicks(3);
            shot(ctx, out, "08-quick-menu");
            for (SettingsScreen.Section section : SettingsScreen.Section.shown()) {
                ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null, section)));
                ctx.waitTicks(3);
                shot(ctx, out, "10-settings-" + section.name().toLowerCase());
            }
            ctx.runOnClient(mc -> {
                SettingsScreen effects = new SettingsScreen(null, SettingsScreen.Section.HAPTICS);
                mc.gui.setScreen(effects);
                effects.openPage(SettingsScreen.Page.EFFECTS);
            });
            ctx.waitTicks(3);
            shot(ctx, out, "10-settings-effects");
            ctx.runOnClient(mc -> mc.gui.setScreen(new TactileControlsScreen(null)));
            ctx.waitTicks(3);
            shot(ctx, out, "11-controls");
            ctx.runOnClient(mc -> ((TactileControlsScreen) mc.gui.screen()).select(
                    io.github.aplite36.tactile.core.input.Control.L4));
            ctx.waitTicks(3);
            shot(ctx, out, "12-controls-back");
            ctx.runOnClient(mc -> mc.gui.setScreen(new FirstRunScreen(null)));
            ctx.waitTicks(3);
            shot(ctx, out, "13-first-run");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            TactileClient.simulate(IDLE);
            ctx.waitTicks(2);
        }
    }

    /**
     * Puts the controller pointer a little inside a slot: the first holding this item, or the
     * first empty slot of the main inventory when item is null.
     */
    private static void pointAt(net.minecraft.client.Minecraft mc, net.minecraft.world.item.Item item, int dx, int dy) {
        for (GameParts.SlotAt at : GameParts.slots(mc.gui.screen())) {
            var slot = at.slot();
            boolean match = item == null
                    ? !slot.hasItem() && slot.container instanceof net.minecraft.world.entity.player.Inventory && slot.getContainerSlot() >= 14 && slot.getContainerSlot() < 36
                    : slot.getItem().is(item);
            if (match) {
                TactileClient.testMoveCursor(at.x() + dx + 4, at.y() + dy + 4);
                return;
            }
        }
    }

    /** The screens show a controller's connection and battery. There's none here, so fill in a typical one. */
    private static void showConnected() {
        try {
            for (var e : java.util.Map.of(
                    "connection", new ControllerService.Connection(ConnectionType.PUCK, 0, 0, ""),
                    "battery", new BatteryStatus(0, 86),
                    "rateHz", 250.0).entrySet()) {
                var field = ControllerService.class.getDeclaredField(e.getKey());
                field.setAccessible(true);
                field.set(TactileClient.service(), e.getValue());
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Software rendering is slow here: give chunks time, and carry on if some are still missing. */
    private static void settle(ClientGameTestContext ctx, TestSingleplayerContext world) {
        try {
            world.getConnection().waitForChunksRender();
        } catch (AssertionError e) {
            ctx.waitTicks(100);
        }
    }

    private static void shot(ClientGameTestContext ctx, Path dir, String name) {
        ctx.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(W, H).withDestinationDir(dir));
    }
}
