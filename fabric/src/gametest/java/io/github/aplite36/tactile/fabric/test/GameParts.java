package io.github.aplite36.tactile.fabric.test;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Finds slots and the recipe book's parts on a screen, for the tests to aim at. Kept apart from the
 * mod's own way of finding them, so a mistake there shows up.
 */
final class GameParts {
    record SlotAt(Slot slot, int x, int y) {
        /** Slots are 18 across, with a border of one. */
        double centreX() {
            return x + 9;
        }

        double centreY() {
            return y + 9;
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + 18 && py >= y && py < y + 18;
        }
    }

    private GameParts() {
    }

    static List<SlotAt> slots(Screen screen) {
        List<SlotAt> out = new ArrayList<>();
        if (!(screen instanceof AbstractContainerScreen<?> container)) return out;
        //? if >=26.4 {
        for (var child : container.children()) {
            if (child instanceof net.minecraft.client.gui.components.inventory.SlotGroup group) {
                for (var w : group.children()) out.add(new SlotAt(w.slot(), w.getX(), w.getY()));
            }
        }
        //?} else {
        /*var window = (io.github.aplite36.tactile.fabric.mixin.AbstractContainerScreenAccessor) container;
        for (Slot s : container.getMenu().slots) out.add(new SlotAt(s, window.tactile$getLeft() + s.x - 1, window.tactile$getTop() + s.y - 1));
        *///?}
        return out;
    }

    static RecipeBookComponent<?> recipeBook(Screen screen) {
        if (screen == null) return null;
        for (var child : screen.children()) if (child instanceof RecipeBookComponent<?> book) return book;
        return null;
    }

    /** What has been typed on the open sign or book page, line by line. */
    static String writtenText(Screen screen) {
        try {
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen) {
                var lines = net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen.class.getDeclaredField("messages");
                lines.setAccessible(true);
                return String.join("\n", (String[]) lines.get(screen)).stripTrailing();
            }
            //? if <1.21.9 {
            /*var page = screen.getClass().getDeclaredMethod("getCurrentPageText");
            page.setAccessible(true);
            return (String) page.invoke(screen);
            *///?} else
            return ((net.minecraft.client.gui.components.MultiLineEditBox) screen.getFocused()).getValue();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Puts text on the open page of a book, with the cursor at its end. */
    static void writePage(Screen book, String text) {
        //? if <1.21.9 {
        /*var page = ((io.github.aplite36.tactile.fabric.mixin.old.BookEditScreenAccessor) book).tactile$pageEdit();
        page.selectAll();
        page.insertText(text);
        *///?} else
        ((net.minecraft.client.gui.components.MultiLineEditBox) book.getFocused()).setValue(text);
    }

    /** The recipes in view in the open recipe book. */
    static Stream<RecipeButton> recipes(Screen screen) {
        //? if >=26.4 {
        return recipes((GuiEventListener) recipeBook(screen));
        //?} else {
        /*var page = ((io.github.aplite36.tactile.fabric.mixin.old.RecipeBookAccessor) recipeBook(screen)).tactile$page();
        return ((io.github.aplite36.tactile.fabric.mixin.old.RecipeBookPageAccessor) page).tactile$buttons().stream().filter(b -> b.visible);
        *///?}
    }

    //? if >=26.4 {
    private static Stream<RecipeButton> recipes(GuiEventListener in) {
        if (in instanceof RecipeButton b) return b.isVisible() ? Stream.of(b) : Stream.empty();
        return in instanceof ContainerEventHandler parent ? parent.children().stream().flatMap(GameParts::recipes) : Stream.empty();
    }
    //?}

    /** The name of the recipe book's open tab. */
    static String recipeTab(Screen screen) {
        var book = recipeBook(screen);
        if (book == null) return null;
        //? if >=26.4 {
        for (var child : book.children()) {
            if (child instanceof net.minecraft.client.gui.components.tabs.TabNavigationBar bar && bar.currentTabButton() != null) {
                return bar.currentTabButton().getMessage().getString();
            }
        }
        return null;
        //?} else
        /*return String.valueOf(((io.github.aplite36.tactile.fabric.mixin.old.RecipeBookAccessor) book).tactile$selectedTab().getCategory());*/
    }

    /** The middle of the first text box on a screen, inside the recipe book too. */
    static double[] searchBox(ContainerEventHandler in) {
        //? if <26.4 {
        /*var book = in instanceof Screen s ? recipeBook(s) : null;
        if (book != null && book.isVisible()) return centre(((io.github.aplite36.tactile.fabric.mixin.old.RecipeBookAccessor) book).tactile$searchBox());
        *///?}
        for (var c : in.children()) {
            if (c instanceof EditBox e && e.isVisible()) return centre(e);
            if (c instanceof ContainerEventHandler inner) {
                double[] found = searchBox(inner);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Where the last line of an open sign ends. Before 26.4 the text is centred on a fixed height, less what Tactile lifts it. */
    static int signTextBottom(Screen screen) {
        //? if >=26.4 {
        return screen.children().stream().filter(EditBox.class::isInstance)
                .mapToInt(b -> ((EditBox) b).getY() + ((EditBox) b).getHeight()).max().orElseThrow();
        //?} else {
        /*boolean hanging = screen instanceof net.minecraft.client.gui.screens.inventory.HangingSignEditScreen;
        //? if >=1.21.9 {
        boolean onWall = false; // drawn like a standing one
        //?} else {
        /^var mc = net.minecraft.client.Minecraft.getInstance();
        boolean onWall = mc.level.getBlockState(((net.minecraft.world.phys.BlockHitResult) mc.hitResult).getBlockPos()).getBlock()
                instanceof net.minecraft.world.level.block.WallSignBlock;
        ^///?}
        return (hanging ? 125 + 2 * 9 : onWall ? 125 + 2 * 10 : 90 + 2 * 10) - io.github.aplite36.tactile.fabric.TactileClient.signLift();
        *///?}
    }

    private static double[] centre(EditBox e) {
        return new double[]{e.getX() + e.getWidth() / 2.0, e.getY() + e.getHeight() / 2.0};
    }
}
