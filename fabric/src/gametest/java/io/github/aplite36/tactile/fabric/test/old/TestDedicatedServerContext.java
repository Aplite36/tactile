//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import net.minecraft.server.Main;
import net.minecraft.server.MinecraftServer;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.function.FailableFunction;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/^* A dedicated server inside the game, on a flat world where nothing changes by itself. ^/
public final class TestDedicatedServerContext implements AutoCloseable {
    /^* Set while a server starts: it hands itself over here. ^/
    public static volatile CompletableFuture<MinecraftServer> starting;

    private final ClientGameTestContext ctx;
    private final TestServerContext server;

    TestDedicatedServerContext(ClientGameTestContext ctx, Properties custom) {
        this.ctx = ctx;
        Properties p = new Properties();
        p.setProperty("online-mode", "false");
        p.setProperty("spawn-protection", "0");
        p.setProperty("max-players", "1");
        p.setProperty("level-type", "minecraft:flat");
        p.setProperty("level-seed", "1");
        p.setProperty("generate-structures", "false");
        p.setProperty("spawn-monsters", "false");
        p.setProperty("spawn-animals", "false");
        p.putAll(custom);
        starting = new CompletableFuture<>();
        try {
            FileUtils.deleteDirectory(new File("world"));
            try (Writer out = Files.newBufferedWriter(Path.of("server.properties"))) {
                p.store(out, null);
            }
            Files.writeString(Path.of("eula.txt"), "eula=true");
            CompletableFuture<MinecraftServer> ready = starting;
            new Thread(() -> {
                try {
                    Main.main(new String[]{"nogui"});
                } catch (Exception e) {
                    ready.completeExceptionally(e);
                }
            }, "Server starter").start();
            server = new TestServerContext(starting.get(30, TimeUnit.SECONDS));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (Exception e) {
            throw new AssertionError("The dedicated server didn't start", e);
        } finally {
            starting = null;
        }
        ctx.waitFor(mc -> server.server().isReady(), 1200);
    }

    public void runCommand(String command) {
        server.runCommand(command);
    }

    public <T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> action) throws E {
        return server.computeOnServer(action);
    }

    @Override
    public void close() {
        server.server().halt(false);
        ctx.waitFor(mc -> !server.server().getRunningThread().isAlive(), 1200);
    }
}
*///?}
