package io.github.aplite36.tactile.fabric.loader;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Everything Tactile asks of the mod loader. Nothing outside this package uses the loader's own classes. */
public interface Loader {
    Path configDir();

    String modVersion();

    boolean hasMod(String id);

    void onTick(Consumer<Minecraft> action);

    void onStarted(Runnable action);

    void onStopping(Runnable action);

    /** Runs each time the resource packs have been loaded. */
    void onPacksReload(Runnable action);

    /** Runs each time a screen has been set up, or laid out again. */
    void onScreenOpen(Consumer<Screen> action);

    /** Draws over every screen. */
    void onScreenDraw(BiConsumer<Screen, GuiGraphicsExtractor> action);

    /** Draws over the game while no screen is open. */
    void onHudDraw(Consumer<GuiGraphicsExtractor> action);

    /** A controller button pressed or let go of a key binding. For loaders where mods expect more than the binding's own state. */
    default void onKey(KeyMapping key, boolean down) {
    }

    CreativeModeTab creativeTab(CreativeModeInventoryScreen screen);

    /** Opens a creative tab, and the page of tabs it's on. */
    void openCreativeTab(CreativeModeInventoryScreen screen, CreativeModeTab tab);
}
