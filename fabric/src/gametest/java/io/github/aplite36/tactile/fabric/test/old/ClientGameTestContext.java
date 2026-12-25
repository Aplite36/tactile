//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import io.github.aplite36.tactile.fabric.mixin.KeyboardHandlerAccessor;
import io.github.aplite36.tactile.fabric.mixin.MouseHandlerAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ClientGameTestContext {
    private static int screenshots;

    final Path options = computeOnClient(mc -> mc.gameDirectory.toPath().resolve("options.txt"));
    private final byte[] defaults;

    ClientGameTestContext() throws IOException {
        defaults = Files.readAllBytes(options);
    }

    public void restoreDefaultGameOptions() {
        try {
            runOnClient(mc -> {
                Files.write(options, defaults);
                mc.options.load();
                mc.resizeDisplay();
            });
        } catch (IOException e) {
            throw new AssertionError("Failed to restore the options", e);
        }
    }

    public void waitTicks(int ticks) {
        for (int i = 0; i < ticks; i++) Steps.tick();
    }

    public int waitFor(Predicate<Minecraft> done) {
        return waitFor(done, 200);
    }

    public int waitFor(Predicate<Minecraft> done, int timeout) {
        for (int i = 0; i <= timeout; i++) {
            if (computeOnClient(done::test)) return i;
            Steps.tick();
        }
        throw new AssertionError("Timed out waiting for predicate");
    }

    public int waitForScreen(Class<? extends Screen> type) {
        return waitFor(mc -> type == null ? mc.screen == null : type.isInstance(mc.screen));
    }

    public void setScreen(Supplier<Screen> screen) {
        runOnClient(mc -> mc.setScreen(screen.get()));
    }

    public <E extends Throwable> void runOnClient(FailableConsumer<Minecraft, E> action) throws E {
        Steps.<E>onClient(() -> action.accept(Minecraft.getInstance()));
    }

    @SuppressWarnings("unchecked")
    public <T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> action) throws E {
        Object[] result = new Object[1];
        Steps.<E>onClient(() -> result[0] = action.apply(Minecraft.getInstance()));
        return (T) result[0];
    }

    public Path takeScreenshot(String name) {
        return takeScreenshot(TestScreenshotOptions.of(name));
    }

    public Path takeScreenshot(TestScreenshotOptions options) {
        return computeOnClient(mc -> {
            var window = mc.getWindow();
            var target = mc.getMainRenderTarget();
            int width = window.getWidth(), height = window.getHeight();
            if (options.width > 0) resize(mc, options.width, options.height);
            try {
                target.bindWrite(true);
                mc.gameRenderer.render(DeltaTracker.ONE, true);
                Path dir = options.dir != null ? options.dir : mc.gameDirectory.toPath().resolve("screenshots");
                Files.createDirectories(dir);
                Path file = dir.resolve((options.counter ? String.format("%04d_", screenshots++) : "") + options.name + ".png");
                try (var image = Screenshot.takeScreenshot(target)) {
                    image.writeToFile(file);
                }
                return file;
            } catch (IOException e) {
                throw new AssertionError("Failed to write a screenshot", e);
            } finally {
                target.unbindWrite();
                if (options.width > 0) resize(mc, width, height);
            }
        });
    }

    private static void resize(Minecraft mc, int width, int height) {
        mc.getWindow().setWidth(width);
        mc.getWindow().setHeight(height);
        mc.getMainRenderTarget().resize(width, height, Minecraft.ON_OSX);
    }

    public TestInput getInput() {
        return new TestInput();
    }

    public TestWorldBuilder worldBuilder() {
        return new TestWorldBuilder(this);
    }

    public final class TestInput {
        /^* Presses and releases a key the way the keyboard would. ^/
        public void pressKey(Function<Options, KeyMapping> which) {
            int key = computeOnClient(mc -> InputConstants.getKey(which.apply(mc.options).saveString()).getValue());
            pressKey(key);
        }

        public void pressKey(int key) {
            runOnClient(mc -> {
                long window = mc.getWindow().getWindow();
                mc.keyboardHandler.keyPress(window, key, 0, 1, 0);
                mc.keyboardHandler.keyPress(window, key, 0, 0, 0);
            });
            Steps.tick();
        }

        public void typeChars(String text) {
            runOnClient(mc -> text.chars().forEach(c -> ((KeyboardHandlerAccessor) mc.keyboardHandler)
                    .tactile$charTyped(mc.getWindow().getWindow(), c, 0)));
        }

        public void pressMouse(int button) {
            runOnClient(mc -> {
                long window = mc.getWindow().getWindow();
                ((MouseHandlerAccessor) mc.mouseHandler).tactile$onPress(window, button, 1, 0);
                ((MouseHandlerAccessor) mc.mouseHandler).tactile$onPress(window, button, 0, 0);
            });
            Steps.tick();
        }

        public void setCursorPos(double x, double y) {
            runOnClient(mc -> ((MouseHandlerAccessor) mc.mouseHandler).tactile$onMove(mc.getWindow().getWindow(), x, y));
        }

        public void moveCursor(double dx, double dy) {
            runOnClient(mc -> ((MouseHandlerAccessor) mc.mouseHandler).tactile$onMove(mc.getWindow().getWindow(),
                    mc.mouseHandler.xpos() + dx, mc.mouseHandler.ypos() + dy));
        }

        public void resizeWindow(int width, int height) {
            runOnClient(mc -> org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height));
            // The window system answers a little later.
            waitFor(mc -> mc.getWindow().getWidth() == width && mc.getWindow().getHeight() == height);
        }
    }
}
*///?}
