//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class TestSingleplayerContext implements AutoCloseable {
    private final ClientGameTestContext ctx;
    private final TestServerContext server;

    TestSingleplayerContext(ClientGameTestContext ctx) {
        this.ctx = ctx;
        this.server = new TestServerContext(ctx.computeOnClient(Minecraft::getSingleplayerServer));
    }

    public TestServerContext getServer() {
        return server;
    }

    public ClientWorld getClientWorld() {
        return new ClientWorld();
    }

    @Override
    public void close() {
        Steps.paceServer(false);
        ctx.runOnClient(mc -> {
            if (mc.level == null) throw new IllegalStateException("Exited the world before closing singleplayer context");
            mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
            mc.setScreen(new TitleScreen());
        });
    }

    public final class ClientWorld {
        /^* Waits until every chunk in view is loaded and drawn. ^/
        public int waitForChunksRender() {
            return ctx.waitFor(mc -> {
                int view = mc.options.getEffectiveRenderDistance();
                var at = mc.player.chunkPosition();
                for (int x = at.x - view; x <= at.x + view; x++) {
                    for (int z = at.z - view; z <= at.z + view; z++) {
                        // The server leaves out the corners.
                        if (ChunkTrackingView.isInViewDistance(at.x, at.z, view, x, z)
                                && mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) return false;
                    }
                }
                return mc.levelRenderer.hasRenderedAllSections();
            }, 1200);
        }
    }
}
*///?}
