package io.github.aplite36.tactile.fabric.test.neoforge;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.fabric.test.old.FabricClientGameTest;
import io.github.aplite36.tactile.fabric.test.old.TestRunner;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts the tests on NeoForge, and stands in for another mod: with keys of its own, and with enough
 * creative tabs for a second page while {@link #extraTabs} is on.
 */
@Mod(value = "tactile_gametest", dist = Dist.CLIENT)
public final class NeoForgeTests {
    private static final String CATEGORY = "key.category.examplemod.main";
    static final KeyMapping WITH_CTRL = new KeyMapping("key.examplemod.other_ctrl", KeyConflictContext.IN_GAME, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, InputConstants.KEY_M, CATEGORY);
    static final KeyMapping IN_MENUS = new KeyMapping("key.examplemod.other_menus", KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM, InputConstants.KEY_N, CATEGORY);
    static boolean extraTabs;

    public NeoForgeTests(IEventBus bus) {
        bus.addListener(RegisterKeyMappingsEvent.class, e -> {
            e.register(new KeyMapping("key.examplemod.map", InputConstants.KEY_M, CATEGORY));
            e.register(WITH_CTRL);
            e.register(IN_MENUS);
        });
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "tactile_gametest");
        for (int i = 1; i <= 3; i++) {
            int number = i;
            tabs.register("tab" + number, () -> CreativeModeTab.builder().title(Component.literal("Example " + number))
                    .icon(() -> new ItemStack(Items.APPLE, number))
                    .displayItems((where, out) -> {
                        if (extraTabs) out.accept(Items.APPLE);
                    }).build());
        }
        tabs.register(bus);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> TestRunner.tick(Minecraft.getInstance(), NeoForgeTests::listed));
    }

    /** The test classes in fabric.mod.json, the list that Fabric runs too. */
    private static List<FabricClientGameTest> listed() {
        List<FabricClientGameTest> tests = new ArrayList<>();
        try (var in = new InputStreamReader(NeoForgeTests.class.getResourceAsStream("/fabric.mod.json"), StandardCharsets.UTF_8)) {
            for (JsonElement name : JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("entrypoints").getAsJsonArray("fabric-client-gametest")) {
                tests.add((FabricClientGameTest) Class.forName(name.getAsString()).getConstructor().newInstance());
            }
        } catch (ReflectiveOperationException | java.io.IOException e) {
            throw new IllegalStateException("Can't load the in-game tests", e);
        }
        return tests;
    }
}
