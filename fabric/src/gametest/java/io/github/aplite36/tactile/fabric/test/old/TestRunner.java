//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import io.github.aplite36.tactile.fabric.test.ControlsGameTest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/^* Runs the test classes once the title screen is up, then closes the game. ^/
public final class TestRunner {
    private static boolean started;

    private TestRunner() {
    }

    /^* The mod loader calls this after every tick. ^/
    public static void tick(Minecraft mc, Supplier<List<FabricClientGameTest>> tests) {
        if (started || mc.getOverlay() != null || !(mc.screen instanceof TitleScreen)) return;
        started = true;
        mc.setWindowActive(true);
        mc.options.save();
        Steps.begin(() -> run(tests));
    }

    private static void run(Supplier<List<FabricClientGameTest>> tests) {
        Steps.awaitGame();
        try {
            ClientGameTestContext ctx = new ClientGameTestContext();
            int width = ctx.computeOnClient(mc -> mc.getWindow().getWidth()), height = ctx.computeOnClient(mc -> mc.getWindow().getHeight());
            for (FabricClientGameTest test : tests.get()) {
                ctx.restoreDefaultGameOptions();
                test.runTest(ctx);
                if (ctx.computeOnClient(mc -> mc.getWindow().getWidth() != width)) ctx.getInput().resizeWindow(width, height);
                boolean left = ctx.computeOnClient(mc -> mc.level == null && mc.screen instanceof TitleScreen);
                if (!left) throw new AssertionError(test.getClass().getName() + " did not finish on the title screen");
            }
            Files.writeString(ctx.options.resolveSibling("checks-passed.txt"), String.valueOf(ControlsGameTest.passed));
            ctx.runOnClient(Minecraft::stop);
            Steps.end();
        } catch (Throwable e) {
            org.slf4j.LoggerFactory.getLogger("tactile-gametest").error("Client gametests failed with an exception", e);
            Runtime.getRuntime().halt(1);
        }
    }
}
*///?}
