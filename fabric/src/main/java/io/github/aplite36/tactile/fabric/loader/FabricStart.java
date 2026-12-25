package io.github.aplite36.tactile.fabric.loader;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=1.21.9
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
//? if >=1.21.9
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.CreativeModeTab;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Starts Tactile on Fabric. */
public final class FabricStart implements ClientModInitializer, Loader {
    @Override
    public void onInitializeClient() {
        TactileClient.start(this);
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public String modVersion() {
        return FabricLoader.getInstance().getModContainer("tactile_controller")
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    @Override
    public boolean hasMod(String id) {
        return FabricLoader.getInstance().isModLoaded(id);
    }

    @Override
    public void onTick(Consumer<Minecraft> action) {
        ClientTickEvents.START_CLIENT_TICK.register(action::accept);
    }

    @Override
    public void onStarted(Runnable action) {
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> action.run());
    }

    @Override
    public void onStopping(Runnable action) {
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> action.run());
    }

    @Override
    public void onPacksReload(Runnable action) {
        Identifier id = Identifier.fromNamespaceAndPath("tactile_controller", "haptic_sounds");
        ResourceManagerReloadListener listener = packs -> action.run();
        //? if >=26.1 {
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id, listener);
        //?} elif >=1.21.9 {
        /*ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloader(id, listener);
        *///?} else {
        /*record Listener(Identifier getFabricId, ResourceManagerReloadListener to)
                implements net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener, ResourceManagerReloadListener {
            @Override
            public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager packs) {
                to.onResourceManagerReload(packs);
            }
        }
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Listener(id, listener));
        *///?}
    }

    @Override
    public void onScreenOpen(Consumer<Screen> action) {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> action.accept(screen));
    }

    @Override
    public void onScreenDraw(BiConsumer<Screen, GuiGraphicsExtractor> action) {
        //? if >=26.4 {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterExtract(screen).register(action::accept));
        //?} else
        /*ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> action.accept(s, g)));*/
    }

    @Override
    public void onHudDraw(Consumer<GuiGraphicsExtractor> action) {
        //? if >=26.4 {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("tactile_controller", "button_hints"), action::accept);
        //?} elif >=1.21.9 {
        /*HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("tactile_controller", "button_hints"), (g, delta) -> action.accept(g));
        *///?} else {
        /*net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> action.accept(g));
        *///?}
    }

    @Override
    public CreativeModeTab creativeTab(CreativeModeInventoryScreen screen) {
        return ((FabricCreativeModeInventoryScreen) (Object) screen).getSelectedTab();
    }

    @Override
    public void openCreativeTab(CreativeModeInventoryScreen screen, CreativeModeTab tab) {
        ((FabricCreativeModeInventoryScreen) (Object) screen).setSelectedTab(tab);
    }
}
