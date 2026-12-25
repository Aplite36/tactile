//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.compat;

import io.github.aplite36.tactile.core.screen.ScreenBridge;
import io.github.aplite36.tactile.fabric.mixin.AbstractContainerScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.LoomScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.MerchantScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.OverlayRecipeAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.RecipeBookAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.RecipeBookPageAccessor;
import io.github.aplite36.tactile.fabric.mixin.old.StonecutterScreenAccessor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;

import java.util.List;

/^* The parts of container screens that Minecraft draws by hand before 26.4. The sizes are the ones in each screen's mouseClicked. ^/
final class DrawnParts {
    /^* A grid of things to press, scrolled a row at a time. Positions are inside the window. ^/
    private record Grid(int x, int y, int columns, int visibleRows, int cellWidth, int cellHeight, int firstRow, int count) {
        int rows() {
            return (count + columns - 1) / columns;
        }
    }

    private DrawnParts() {
    }

    static void add(AbstractContainerScreen<?> screen, List<ScreenBridge.Slot> out) {
        addBook(screen, out);
        if (screen instanceof EnchantmentScreen e) {
            for (int i = 0; i < e.getMenu().costs.length; i++) {
                if (e.getMenu().costs[i] > 0) add(screen, out, 60, 14 + 19 * i, 108, 19);
            }
        }
        // Trades are real buttons already: only their scrolling is needed.
        Grid grid = screen instanceof MerchantScreen ? null : grid(screen);
        if (grid == null) return;
        int first = grid.firstRow * grid.columns;
        for (int i = first; i < Math.min(grid.count, first + grid.visibleRows * grid.columns); i++) {
            int cell = i - first;
            add(screen, out, grid.x + cell % grid.columns * grid.cellWidth, grid.y + cell / grid.columns * grid.cellHeight,
                    grid.cellWidth, grid.cellHeight);
        }
    }

    private static void add(AbstractContainerScreen<?> screen, List<ScreenBridge.Slot> out, int x, int y, int width, int height) {
        AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        out.add(new ScreenBridge.Slot(window.tactile$getLeft() + x, window.tactile$getTop() + y, width, height, false));
    }

    private static Grid grid(Screen screen) {
        if (screen instanceof StonecutterScreen s) {
            StonecutterScreenAccessor a = (StonecutterScreenAccessor) s;
            return a.tactile$displayRecipes()
                    ? new Grid(52, 14, 4, 3, 16, 18, a.tactile$startIndex() / 4, s.getMenu().getNumberOfVisibleRecipes()) : null;
        }
        if (screen instanceof LoomScreen l) {
            LoomScreenAccessor a = (LoomScreenAccessor) l;
            return a.tactile$displayPatterns()
                    ? new Grid(60, 13, 4, 4, 14, 14, a.tactile$startRow(), l.getMenu().getSelectablePatterns().size()) : null;
        }
        if (screen instanceof MerchantScreen m) {
            return new Grid(5, 18, 1, 7, 88, 20, ((MerchantScreenAccessor) m).tactile$scrollOff(), m.getMenu().getOffers().size());
        }
        return null;
    }

    static double scroll(Screen screen, double x, double y, boolean down) {
        Grid grid = grid(screen);
        if (grid == null) return 0;
        AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        double inX = x - window.tactile$getLeft() - grid.x, inY = y - window.tactile$getTop() - grid.y;
        if (inX < 0 || inX >= grid.columns * grid.cellWidth || inY < 0 || inY >= grid.visibleRows * grid.cellHeight) return 0;
        int row = (int) (inY / grid.cellHeight);
        if (down ? row < grid.visibleRows - 1 : row > 0) return 0;
        if (down ? grid.firstRow + grid.visibleRows >= grid.rows() : grid.firstRow == 0) return 0;
        screen.mouseScrolled(x, y, 0, down ? -1 : 1);
        Grid after = grid(screen);
        return after == null ? 0 : (after.firstRow - grid.firstRow) * grid.cellHeight;
    }

    // ---- the recipe book

    static RecipeBookComponent<?> openBook(Screen screen) {
        if (screen == null) return null;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof RecipeBookComponent<?> book && book.isVisible()) return book;
        }
        return null;
    }

    private static void addBook(Screen screen, List<ScreenBridge.Slot> out) {
        RecipeBookAccessor book = (RecipeBookAccessor) openBook(screen);
        if (book == null) return;
        add(book.tactile$searchBox(), out);
        add(book.tactile$filterButton(), out);
        for (RecipeBookTabButton tab : book.tactile$tabButtons()) add(tab, out);
        RecipeBookPageAccessor page = (RecipeBookPageAccessor) book.tactile$page();
        add(page.tactile$backButton(), out);
        add(page.tactile$forwardButton(), out);
        // The variants of a recipe cover the grid, and a click anywhere else closes them.
        boolean variants = page.tactile$overlay().isVisible();
        for (AbstractWidget w : variants ? ((OverlayRecipeAccessor) page.tactile$overlay()).tactile$buttons() : page.tactile$buttons()) add(w, out);
    }

    private static void add(AbstractWidget w, List<ScreenBridge.Slot> out) {
        if (w != null && w.visible && w.active) out.add(new ScreenBridge.Slot(w.getX(), w.getY(), w.getWidth(), w.getHeight(), false));
    }

    static EditBox focusedSearchBox(Screen screen) {
        RecipeBookAccessor book = (RecipeBookAccessor) openBook(screen);
        EditBox box = book == null ? null : book.tactile$searchBox();
        return box != null && box.isFocused() ? box : null;
    }

    static boolean switchTab(Screen screen, int direction) {
        RecipeBookAccessor book = (RecipeBookAccessor) openBook(screen);
        if (book == null) return false;
        List<RecipeBookTabButton> tabs = book.tactile$tabButtons().stream().filter(t -> t.visible).toList();
        int i = tabs.indexOf(book.tactile$selectedTab());
        if (tabs.size() < 2) return false;
        RecipeBookTabButton tab = tabs.get(Math.floorMod(i + direction, tabs.size()));
        //? if >=1.21.9 {
        book.tactile$onTabButtonPress(tab);
        //?} else
        //screen.mouseClicked(tab.getX() + tab.getWidth() / 2.0, tab.getY() + tab.getHeight() / 2.0, 0);
        return true;
    }
}
*///?}
