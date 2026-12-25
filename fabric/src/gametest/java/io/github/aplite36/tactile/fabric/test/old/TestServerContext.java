//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import net.minecraft.server.MinecraftServer;
import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import java.util.concurrent.CompletableFuture;

public record TestServerContext(MinecraftServer server) {
    public void runCommand(String command) {
        runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
    }

    public <E extends Throwable> void runOnServer(FailableConsumer<MinecraftServer, E> action) throws E {
        computeOnServer(s -> {
            action.accept(s);
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    public <T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> action) throws E {
        CompletableFuture<Object> result = new CompletableFuture<>();
        server.execute(() -> {
            try {
                result.complete(action.apply(server));
            } catch (Throwable e) {
                result.complete(new Failed(e));
            }
        });
        Object r = result.join();
        if (r instanceof Failed f) throw (E) f.why;
        return (T) r;
    }

    private record Failed(Throwable why) {
    }
}
*///?}
