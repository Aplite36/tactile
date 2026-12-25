package io.github.aplite36.tactile.fabric.compat;

import io.github.aplite36.tactile.core.screen.ScreenBridge;
import io.github.aplite36.tactile.fabric.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
//? if >=26.4 {
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
//?}

/**
 * What can be pointed at in a container screen. From 26.4 slots, recipes and enchanting options are
 * widgets like any other. Before that the screens draw them by hand, and {@link DrawnParts} knows where.
 */
public final class ContainerParts {
    private ContainerParts() {
    }

    /** A slot and the 18 by 18 square it takes up on screen. */
    public record SlotBox(Slot slot, ScreenBridge.Slot box) {
    }

    /** The slots in use, in the order the screen has them. */
    public static List<SlotBox> slots(AbstractContainerScreen<?> screen) {
        List<SlotBox> out = new ArrayList<>();
        //? if >=26.4 {
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof SlotGroup group)) continue;
            for (SlotWidget w : group.children()) {
                if (w.slot().isActive()) {
                    out.add(new SlotBox(w.slot(), new ScreenBridge.Slot(w.getX(), w.getY(), w.getRight() - w.getX(), w.getBottom() - w.getY())));
                }
            }
        }
        //?} else {
        /*AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive()) {
                out.add(new SlotBox(slot, new ScreenBridge.Slot(window.tactile$getLeft() + slot.x - 1, window.tactile$getTop() + slot.y - 1, 18, 18)));
            }
        }
        *///?}
        return out;
    }

    /** Whether a widget holds the slots, which {@link #slots} has already. */
    public static boolean holdsSlots(GuiEventListener widget) {
        //? if >=26.4 {
        return widget instanceof SlotGroup;
        //?} else
        /*return false;*/
    }

    /** Adds the things to press that aren't widgets: recipes, patterns, enchantments and the recipe book. */
    public static void addDrawn(AbstractContainerScreen<?> screen, List<ScreenBridge.Slot> out) {
        //? if <26.4
        /*DrawnParts.add(screen, out);*/
    }

    /** Scrolls a hand-drawn list by one row when the next row is out of view. Returns how far its rows moved. */
    public static double scrollDrawnList(Screen screen, double x, double y, boolean down) {
        //? if >=26.4 {
        return 0;
        //?} else
        /*return DrawnParts.scroll(screen, x, y, down);*/
    }

    /** Whether the recipe book is open with tabs that aren't in a TabNavigationBar. */
    public static boolean hasDrawnTabs(Screen screen) {
        //? if >=26.4 {
        return false;
        //?} else
        /*return DrawnParts.openBook(screen) != null;*/
    }

    /** Steps through the tabs of {@link #hasDrawnTabs}. Returns whether the tab changed. */
    public static boolean switchDrawnTab(Screen screen, int direction) {
        //? if >=26.4 {
        return false;
        //?} else
        /*return DrawnParts.switchTab(screen, direction);*/
    }

    /** The recipe book's search box while it's being typed in, when the screen itself doesn't say so. */
    public static @Nullable EditBox focusedDrawnBox(Screen screen) {
        //? if >=26.4 {
        return null;
        //?} else
        /*return DrawnParts.focusedSearchBox(screen);*/
    }

    /** Stops typing in the box from {@link #focusedDrawnBox}. */
    public static void leaveDrawnBox(Screen screen) {
        EditBox box = focusedDrawnBox(screen);
        if (box != null) box.setFocused(false);
    }

    /** Makes the next click a first click, never the second half of a double-click. */
    public static void forgetClick(AbstractContainerScreen<?> screen) {
        ((AbstractContainerScreenAccessor) screen).tactile$setLastClickSlot(null);
    }

    /** Whether a click here is outside the window, and so drops what's in hand. */
    public static boolean isOutside(AbstractContainerScreen<?> screen, double x, double y) {
        AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        //? if >=26.4 {
        return window.tactile$isOutside(x, y);
        //?} elif >=1.21.9 {
        /*return window.tactile$isOutside(x, y, window.tactile$getLeft(), window.tactile$getTop());
        *///?} else
        /*return window.tactile$isOutside(x, y, window.tactile$getLeft(), window.tactile$getTop(), 0);*/
    }
}
