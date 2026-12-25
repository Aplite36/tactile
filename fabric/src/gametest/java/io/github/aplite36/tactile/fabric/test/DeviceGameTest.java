package io.github.aplite36.tactile.fabric.test;

//? if >=26.4 {
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
//?}
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
//? if !neoforge
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;
import static io.github.aplite36.tactile.fabric.test.SettingsGameTest.tap;

/** What goes on around the controller: other mods that matter to it, and Steam. */
public final class DeviceGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        ctx.waitFor(mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null, 1200);
        try {
            steamNotice();
            controlifyNotice();
            //? if !neoforge
            modMenu();
        } finally {
            TactileClient.testControlify(false);
            TactileClient.simulate(null);
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
            ctx.getInput().resizeWindow(854, 480);
            ctx.waitTicks(3);
        }
    }

    private void pictures(String name) {
        for (int[] size : new int[][]{{854, 480}, {1470, 956}}) {
            ctx.getInput().resizeWindow(size[0], size[1]);
            ctx.waitTicks(5);
            ctx.takeScreenshot(name + "-" + size[0]);
        }
    }

    private void steamNotice() {
        boolean early = false;
        for (int i = 0; i < 20; i++) {
            early |= ctx.computeOnClient(mc -> TactileClient.testSteam(false));
            ctx.waitTicks(1);
        }
        check(!early, "no notice while Steam isn't running");
        for (int i = 0; i < 100 && !ctx.computeOnClient(mc -> TactileClient.testSteam(true)); i++) ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> TactileClient.testSteam(true)), "a notice says that Steam is running");
        ctx.waitTicks(15);
        pictures("steam-notice");
        check(noticeUp(), "and stays up long enough to read");
        ctx.runOnClient(mc -> mc.gui.toastManager().clear());
        for (int i = 0; i < 40; i++) {
            ctx.runOnClient(mc -> TactileClient.testSteam(true));
            ctx.waitTicks(1);
        }
        check(!noticeUp(), "it doesn't come back until the next start");
    }

    private boolean noticeUp() {
        return ctx.computeOnClient(mc -> mc.gui.toastManager().getToast(SystemToast.class, TactileClient.STEAM_TOAST) != null);
    }

    private void controlifyNotice() {
        ctx.runOnClient(mc -> TactileClient.config().controlifyNoticeShown = false);
        TactileClient.simulate(IDLE);
        ctx.waitTicks(3);
        check(on(TitleScreen.class), "no notice without Controlify");
        TactileClient.testControlify(true);
        ctx.waitTicks(3);
        check(on(AlertScreen.class), "with Controlify, the title screen says two controller mods are installed");
        pictures("controlify-notice");
        tap(ctx, Button.DPAD_DOWN, Button.A);
        check(on(TitleScreen.class), "the controller closes it");
        ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
        ctx.waitTicks(5);
        check(on(TitleScreen.class), "it's only shown once");
        ctx.runOnClient(mc -> TactileClient.useProfile(TactileClient.profiles().create(TactileClient.config())));
        ctx.waitTicks(5);
        check(on(TitleScreen.class), "nor with another profile");
        TactileClient.testControlify(false);
    }

    private boolean on(Class<? extends Screen> type) {
        return ctx.computeOnClient(mc -> type.isInstance(mc.gui.screen()));
    }

    //? if !neoforge {
    /** Mod Menu is only here with -Pmodmenu. Without it, this run shows that the game starts and plays without it. */
    private void modMenu() {
        boolean there = FabricLoader.getInstance().isModLoaded("modmenu");
        if (!there) {
            check(FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class).stream()
                    .anyMatch(e -> e.getProvider().getMetadata().getId().equals("tactile_controller")), "Tactile has a button for Mod Menu, which isn't installed");
            return;
        }
        //? if >=26.4 {
        ctx.runOnClient(mc -> mc.gui.setScreen(ModMenuApi.createModsScreen(mc.gui.screen())));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> {
            for (var w : mc.gui.screen().children()) {
                if (w instanceof ModListWidget list) {
                    list.children().stream().filter(e -> e.getMod().getId().equals("tactile_controller")).findFirst().ifPresent(list::setSelected);
                }
            }
        });
        pictures("modmenu");
        ctx.clickScreenButton("modmenu.configure");
        ctx.waitTicks(5);
        check(on(SettingsScreen.class), "Mod Menu's settings button opens Tactile's settings");
        pictures("modmenu-settings");
        ctx.runOnClient(mc -> mc.gui.screen().onClose());
        ctx.waitTicks(3);
        check(!on(SettingsScreen.class) && !on(TitleScreen.class), "closing them goes back to Mod Menu");
        //?}
    }
    //?}
}
