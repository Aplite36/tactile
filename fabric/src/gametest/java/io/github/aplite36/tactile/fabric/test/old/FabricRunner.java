//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

/^* Starts the tests that fabric.mod.json lists. ^/
public final class FabricRunner implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> TestRunner.tick(mc,
                () -> FabricLoader.getInstance().getEntrypoints("fabric-client-gametest", FabricClientGameTest.class)));
    }
}
*///?}
