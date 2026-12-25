//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import io.github.aplite36.tactile.fabric.test.old.mixin.CreateWorldScreenInvoker;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.Properties;
import java.util.function.Consumer;

/^* Makes a flat world where nothing changes by itself, as Fabric's test API does. ^/
public final class TestWorldBuilder {
    private final ClientGameTestContext ctx;
    private boolean consistent = true;
    private Consumer<WorldCreationUiState> adjust = s -> {
    };

    TestWorldBuilder(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    public TestWorldBuilder setUseConsistentSettings(boolean on) {
        consistent = on;
        return this;
    }

    public TestWorldBuilder adjustSettings(Consumer<WorldCreationUiState> adjust) {
        this.adjust = adjust;
        return this;
    }

    public TestDedicatedServerContext createServer(Properties properties) {
        return new TestDedicatedServerContext(ctx, properties);
    }

    public TestSingleplayerContext create() {
        ctx.runOnClient(mc -> {
            CreateWorldScreen.openFresh(mc, mc.screen);
            CreateWorldScreen screen = (CreateWorldScreen) mc.screen;
            WorldCreationUiState s = screen.getUiState();
            if (consistent) {
                s.setWorldType(new WorldCreationUiState.WorldTypeEntry(s.getSettings().worldgenLoadContext()
                        .registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)));
                s.setSeed("1");
                s.setGenerateStructures(false);
                GameRules rules = s.getGameRules();
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            }
            adjust.accept(s);
            ((CreateWorldScreenInvoker) screen).tactile$create();
        });
        ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null, 1200);
        Steps.paceServer(true);
        return new TestSingleplayerContext(ctx);
    }
}
*///?}
