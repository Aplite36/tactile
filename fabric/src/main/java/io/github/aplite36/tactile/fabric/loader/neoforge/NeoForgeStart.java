package io.github.aplite36.tactile.fabric.loader.neoforge;

import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.loader.Loader;
import io.github.aplite36.tactile.fabric.mixin.neoforge.CreativeTabsAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Starts Tactile on NeoForge. A dedicated server never loads this class. */
@Mod(value = "tactile_controller", dist = Dist.CLIENT)
public final class NeoForgeStart implements Loader {
    private final ModContainer mod;
    private final IEventBus bus;

    public NeoForgeStart(ModContainer mod, IEventBus bus) {
        this.mod = mod;
        this.bus = bus;
        TactileClient.start(this);
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public String modVersion() {
        return mod.getModInfo().getVersion().toString();
    }

    @Override
    public boolean hasMod(String id) {
        return ModList.get().isLoaded(id);
    }

    @Override
    public void onTick(Consumer<Minecraft> action) {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> action.accept(Minecraft.getInstance()));
    }

    /** NeoForge has no event for this, so it's the first tick. */
    @Override
    public void onStarted(Runnable action) {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, new Consumer<>() {
            private boolean done;

            @Override
            public void accept(ClientTickEvent.Pre e) {
                if (done) return;
                done = true;
                action.run();
            }
        });
    }

    @Override
    public void onStopping(Runnable action) {
        NeoForge.EVENT_BUS.addListener(GameShuttingDownEvent.class, e -> action.run());
    }

    @Override
    public void onPacksReload(Runnable action) {
        ResourceManagerReloadListener listener = packs -> action.run();
        //? if >=1.21.9 {
        bus.addListener(net.neoforged.neoforge.client.event.AddClientReloadListenersEvent.class,
                e -> e.addListener(Identifier.fromNamespaceAndPath("tactile_controller", "haptic_sounds"), listener));
        //?} else
        /*bus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(listener));*/
    }

    @Override
    public void onScreenOpen(Consumer<Screen> action) {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> action.accept(e.getScreen()));
    }

    @Override
    public void onScreenDraw(BiConsumer<Screen, GuiGraphicsExtractor> action) {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> action.accept(e.getScreen(), e.getGuiGraphics()));
    }

    @Override
    public void onHudDraw(Consumer<GuiGraphicsExtractor> action) {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, e -> action.accept(e.getGuiGraphics()));
    }

    @Override
    public void onKey(KeyMapping key, boolean down) {
        HeldKeys.set(key, down);
    }

    @Override
    public CreativeModeTab creativeTab(CreativeModeInventoryScreen screen) {
        return CreativeTabsAccessor.tactile$selectedTab();
    }

    /** NeoForge shows 10 tabs to a page, plus the search, saved hotbars and inventory tabs on every page. */
    @Override
    public void openCreativeTab(CreativeModeInventoryScreen screen, CreativeModeTab tab) {
        CreativeTabsAccessor tabs = (CreativeTabsAccessor) screen;
        if (!screen.getCurrentPage().getVisibleTabs().contains(tab)) {
            tabs.tactile$pages().stream().filter(p -> p.getVisibleTabs().contains(tab)).findFirst().ifPresent(screen::setCurrentPage);
        }
        tabs.tactile$selectTab(tab);
    }
}
