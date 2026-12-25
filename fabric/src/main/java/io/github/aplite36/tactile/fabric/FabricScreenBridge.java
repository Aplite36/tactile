package io.github.aplite36.tactile.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import io.github.aplite36.tactile.core.screen.ScreenBridge;
import io.github.aplite36.tactile.fabric.compat.ContainerParts;
import io.github.aplite36.tactile.fabric.compat.BookPage;
import io.github.aplite36.tactile.fabric.compat.GameInput;
import io.github.aplite36.tactile.fabric.gui.ChatKeyboard;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import io.github.aplite36.tactile.fabric.mixin.AbstractSliderButtonAccessor;
import io.github.aplite36.tactile.fabric.mixin.AdvancementsScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.TabNavigationBarAccessor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

import java.util.ArrayList;
import java.util.List;

/** Minecraft's side of {@link ScreenBridge}: drives the real cursor, mouse and keys. */
final class FabricScreenBridge implements ScreenBridge {
    private final Minecraft mc;
    private final List<Slot> slots = new ArrayList<>();
    /** The last screen where an arrow key selected nothing. */
    private Screen nothingSelected;
    /** True while Tactile itself is moving the game's mouse, so it isn't mistaken for the real one. */
    static boolean synthetic;

    FabricScreenBridge(Minecraft mc) {
        this.mc = mc;
    }

    private Window window() {
        return mc.getWindow();
    }

    @Override
    public int width() {
        return window().getGuiScaledWidth();
    }

    @Override
    public int height() {
        return window().getGuiScaledHeight();
    }

    @Override
    public double cursorX() {
        return mc.mouseHandler.getScaledXPos(window());
    }

    @Override
    public double cursorY() {
        return mc.mouseHandler.getScaledYPos(window());
    }

    @Override
    public void moveCursor(double x, double y) {
        Window w = window();
        double wx = x * w.getScreenWidth() / w.getGuiScaledWidth();
        double wy = y * w.getScreenHeight() / w.getGuiScaledHeight();
        if (!mc.getLastInputType().isMouse()) mc.setLastInputType(InputType.MOUSE);
        // Only the game's idea of the mouse moves. The system pointer stays put (and hidden),
        // so the real mouse picks up from where it was when someone touches it again.
        asSynthetic(() -> GameInput.moveMouse(wx, wy));
    }

    private static void asSynthetic(Runnable input) {
        synthetic = true;
        try {
            input.run();
        } finally {
            synthetic = false;
        }
    }

    @Override
    public boolean hasFocus() {
        Screen s = mc.gui.screen();
        return s != null && (s.getFocused() != null || BookPage.focused(s)) && !onDialogWarning(s);
    }

    /** A server's dialog starts with its warning button, which leads to Disconnect: not a place to start on. */
    private static boolean onDialogWarning(Screen s) {
        //? if >=1.21.9 {
        return s instanceof io.github.aplite36.tactile.fabric.mixin.DialogScreenAccessor dialog && s.getFocused() == dialog.tactile$getWarningButton();
        //?} else
        /*return false;*/
    }

    @Override
    public void clearHover() {
        // Out of the way isn't using the mouse: the game would stop showing what's selected.
        InputType before = mc.getLastInputType();
        moveCursor(-1000, -1000);
        if (before.isKeyboard()) mc.setLastInputType(before);
    }

    @Override
    public void controllerActive() {
        TactileClient.controllerActive();
    }

    /**
     * Inventory slots plus the other things you can click in a container screen: enchanting
     * options, trades, stonecutter and loom recipes, beacon powers, recipe book buttons and tabs.
     * Widgets scrolled out of their area are left out.
     */
    @Override
    public List<Slot> slots() {
        slots.clear();
        Screen s = mc.gui.screen();
        if (s instanceof AbstractContainerScreen<?> container) {
            for (ContainerParts.SlotBox b : ContainerParts.slots(container)) slots.add(b.box());
            ContainerParts.addDrawn(container, slots);
            ScreenRectangle all = new ScreenRectangle(0, 0, width(), height());
            for (GuiEventListener child : container.children()) collect(child, all);
        }
        return slots;
    }

    private void collect(GuiEventListener l, ScreenRectangle clip) {
        if (ContainerParts.holdsSlots(l)) return;
        if (l instanceof AbstractWidget w && !w.isVisible()) return;
        if (l instanceof ContainerEventHandler parent) {
            ScreenRectangle inner = clip;
            if (l instanceof AbstractScrollArea area) {
                ScreenRectangle r = area.getRectangle().intersection(clip);
                if (r == null) return;
                inner = r;
            }
            for (GuiEventListener child : parent.children()) collect(child, inner);
            return;
        }
        // Sliders need the mouse: leave them to the trackpad.
        if (l instanceof AbstractWidget w && w.active && !(w instanceof AbstractSliderButton)) {
            double cx = w.getX() + w.getWidth() / 2.0, cy = w.getY() + w.getHeight() / 2.0;
            if (cx >= clip.left() && cx < clip.right() && cy >= clip.top() && cy < clip.bottom()) {
                slots.add(new Slot(w.getX(), w.getY(), w.getWidth(), w.getHeight(), false));
            }
        }
    }

    @Override
    public double scrollList(Direction d) {
        Screen s = mc.gui.screen();
        AbstractScrollArea area = s == null ? null : scrollAreaAt(s, cursorX(), cursorY());
        double x = cursorX(), y = cursorY();
        if (area == null) return ContainerParts.scrollDrawnList(s, x, y, d == Direction.DOWN);
        for (Slot row : slots()) {
            if (row.item() || !row.contains(x, y)) continue;
            // Another row still in view that way: no need to scroll.
            boolean down = d == Direction.DOWN;
            double next = row.centerY() + (down ? row.height() : -row.height());
            if (down ? next < area.getBottom() : next > area.getY()) return 0;
            double before = area.scrollAmount();
            area.setScrollAmount(before + (down ? row.height() : -row.height()));
            return area.scrollAmount() - before;
        }
        return 0;
    }

    private static AbstractScrollArea biggestScrollArea(ContainerEventHandler parent) {
        AbstractScrollArea best = null;
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget w && !w.isVisible()) continue;
            AbstractScrollArea found = child instanceof AbstractScrollArea a ? a
                    : child instanceof ContainerEventHandler inner ? biggestScrollArea(inner) : null;
            if (found != null && (best == null || found.getHeight() > best.getHeight())) best = found;
        }
        return best;
    }

    private static AbstractScrollArea scrollAreaAt(ContainerEventHandler parent, double x, double y) {
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget w && (!w.isVisible() || !w.isMouseOver(x, y))) continue;
            if (child instanceof AbstractScrollArea area) return area;
            if (child instanceof ContainerEventHandler inner) {
                AbstractScrollArea found = scrollAreaAt(inner, x, y);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Whether the open screen has tabs that L1 and R1 change. */
    public boolean hasTabs() {
        Screen s = mc.gui.screen();
        if (s instanceof CreativeModeInventoryScreen || ContainerParts.hasDrawnTabs(s)) return true;
        TabNavigationBar bar = s == null ? null : tabBar(s);
        return bar != null && bar.children().stream().filter(c -> c instanceof AbstractWidget w && w.active).count() > 1;
    }

    /** A visible row of tabs on the current screen (the recipe book's, say), or null. */
    private static TabNavigationBar tabBar(GuiEventListener l) {
        if (l instanceof AbstractWidget w && !w.isVisible()) return null;
        if (l instanceof TabNavigationBar bar) return bar;
        if (l instanceof ContainerEventHandler parent) {
            for (GuiEventListener child : parent.children()) {
                TabNavigationBar bar = tabBar(child);
                if (bar != null) return bar;
            }
        }
        return null;
    }

    @Override
    public void mouseButton(int button, boolean down, boolean shift) {
        asSynthetic(() -> GameInput.mouseButton(button != 0, down, shift));
    }

    @Override
    public boolean carrying() {
        return mc.gui.screen() instanceof AbstractContainerScreen<?> c && !c.getMenu().getCarried().isEmpty();
    }

    @Override
    public void drag() {
        Screen s = mc.gui.screen();
        if (s == null) return;
        GameInput.drag(s, cursorX(), cursorY());
    }

    @Override
    public void forgetClick() {
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> c) ContainerParts.forgetClick(c);
    }

    @Override
    public void scroll(double notches) {
        Screen s = mc.gui.screen();
        if (s != null && cursorX() < 0) {
            // No pointer out, so nothing is under it to scroll: scroll the list with the selection in it.
            AbstractScrollArea area = null;
            var path = s.getCurrentFocusPath();
            for (var p = path; p != null; p = p instanceof net.minecraft.client.gui.ComponentPath.Path in ? in.childPath() : null) {
                if (p.component() instanceof AbstractScrollArea a) area = a;
            }
            if (area == null) area = biggestScrollArea(s);
            if (area != null) {
                area.mouseScrolled(area.getX() + area.getWidth() / 2.0, area.getY() + area.getHeight() / 2.0, 0, notches);
                return;
            }
        }
        if (s != null && slots().stream().anyMatch(w -> w.item() && w.contains(cursorX(), cursorY()))) {
            // Only to the screen, for bundles and creative lists: mods that move items listen to the wheel itself.
            s.mouseScrolled(cursorX(), cursorY(), 0, notches);
            return;
        }
        // The game takes any scroll as using the mouse, and would stop showing what's selected.
        InputType before = mc.getLastInputType();
        GameInput.scroll(notches);
        if (before.isKeyboard()) mc.setLastInputType(before);
    }

    @Override
    public void navigate(Direction d) {
        Screen s = mc.gui.screen();
        var focused = s == null ? null : s.getCurrentFocusPath();
        if (BookPage.keepsArrows(s)) {
            // A page of text keeps the arrow keys for its own cursor: a book's buttons couldn't be reached.
            var next = s.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(switch (d) {
                case UP -> ScreenDirection.UP;
                case DOWN -> ScreenDirection.DOWN;
                case LEFT -> ScreenDirection.LEFT;
                case RIGHT -> ScreenDirection.RIGHT;
            }));
            if (next != null) {
                s.clearFocus();
                next.applyFocus(true);
            }
            //? if <1.21.9
            /*else if (d == Direction.UP) s.clearFocus();*/
            mc.setLastInputType(InputType.KEYBOARD_ARROW);
            return;
        }
        ObjectSelectionList<?> list = null;
        for (var p = focused; p instanceof ComponentPath.Path path; p = path.childPath()) {
            if (path.component() instanceof ObjectSelectionList<?> l) list = l;
        }
        arrow(d, list);
        // The game's own screens without buttons, such as loading ones, have nothing to click either.
        if (s != null && s == mc.gui.screen() && s.getCurrentFocusPath() == null
                && !s.getClass().getName().startsWith("net.minecraft.")) nothingSelected = s;
    }

    /** The repeats it takes to move a slider from one end to the other: about 2.5 seconds with the wait before the first. */
    private static final int SLIDER_REPEATS = 16;

    /** The game's sliders move a pixel or one value at a time, up to 20 seconds end to end: go further the longer it's held. */
    @Override
    public void navigateHeld(Direction d, int repeats) {
        Screen s = mc.gui.screen();
        ComponentPath path = s == null ? null : s.getCurrentFocusPath();
        boolean sideways = d == Direction.LEFT || d == Direction.RIGHT;
        if (!sideways || path == null || !(path.leafComponent() instanceof AbstractSliderButtonAccessor slider)
                || !slider.tactile$canChangeValue()) {
            navigate(d);
            return;
        }
        double from = slider.tactile$getValue(), moved = 0, step;
        // Growing evenly, these add up to the whole slider over SLIDER_REPEATS.
        double share = 2.0 * repeats / (SLIDER_REPEATS * (SLIDER_REPEATS + 1));
        do {
            navigate(d);
            step = Math.abs(slider.tactile$getValue() - from) - moved;
            moved += step;
        } while (step > 0 && moved + step <= share);
    }

    /** Leaving a list by an arrow key drops its selection, and buttons such as Edit World with it: keep it. */
    private <E extends ObjectSelectionList.Entry<E>> void arrow(Direction d, ObjectSelectionList<E> list) {
        Screen screen = mc.gui.screen();
        ComponentPath before = screen == null ? null : screen.getCurrentFocusPath();
        E selected = list == null ? null : list.getSelected();
        switch (d) {
            case UP -> ChatKeyboard.tap(InputConstants.KEY_UP);
            case DOWN -> ChatKeyboard.tap(InputConstants.KEY_DOWN);
            case LEFT -> ChatKeyboard.tap(InputConstants.KEY_LEFT);
            case RIGHT -> ChatKeyboard.tap(InputConstants.KEY_RIGHT);
        }
        if (before == null && d == Direction.DOWN && screen != null && onDialogWarning(screen)) ChatKeyboard.tap(InputConstants.KEY_DOWN);
        if (screen != mc.gui.screen()) return;
        // Past the end of a list the game selects nothing, and A would do nothing: stay on that row.
        if (before != null && screen.getCurrentFocusPath() == null) before.applyFocus(true);
        if (selected != null && list.getSelected() == null && list.children().contains(selected)) list.setSelected(selected);
    }

    @Override
    public void activateFocused() {
        // On a text box A brings up the keyboard. Enter would add a line, or act on the whole
        // screen: joining the server that's already typed in, say.
        if (mc.gui.screen() != null && ChatKeyboard.typesOnA(mc.gui.screen())) return;
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.InBedChatScreen bed
                && bed.getFocused() instanceof net.minecraft.client.gui.components.Button) {
            bed.onClose(); // Leave Bed: before 26.1, Enter here only sends the chat line
            return;
        }
        ChatKeyboard.tap(InputConstants.KEY_RETURN);
    }

    @Override
    public void back() {
        ChatKeyboard.tap(InputConstants.KEY_ESCAPE);
    }

    @Override
    public boolean reset() {
        return mc.gui.screen() instanceof io.github.aplite36.tactile.fabric.gui.ResetAction r && r.resetSelected();
    }

    @Override
    public boolean pointerOnly() {
        Screen s = mc.gui.screen();
        return s != null && s == nothingSelected && s.getCurrentFocusPath() == null;
    }

    @Override
    public boolean hasMap() {
        return mc.gui.screen() instanceof AdvancementsScreen;
    }

    @Override
    public void moveMap(double dx, double dy) {
        if (!(mc.gui.screen() instanceof AdvancementsScreen a)) return;
        AdvancementTab tab = ((AdvancementsScreenAccessor) a).tactile$getSelectedTab();
        if (tab != null) tab.scroll(-dx, -dy);
    }

    @Override
    public boolean keepsXY() {
        return mc.gui.screen() instanceof io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
    }

    @Override
    public boolean secondary() {
        if (mc.gui.screen() instanceof io.github.aplite36.tactile.fabric.gui.SecondaryAction s) {
            s.secondaryAction();
            return true;
        }
        return false;
    }

    @Override
    public void switchTab(int direction) {
        if (mc.gui.screen() instanceof io.github.aplite36.tactile.fabric.gui.TabSwitcher tabbed) {
            tabbed.switchTab(direction);
            return;
        }
        if (mc.gui.screen() instanceof BookViewScreen || mc.gui.screen() instanceof BookEditScreen) {
            if (direction < 0) ChatKeyboard.tap(InputConstants.KEY_PAGEUP);
            else ChatKeyboard.tap(InputConstants.KEY_PAGEDOWN);
            return;
        }
        if (mc.gui.screen() instanceof AdvancementsScreen a) {
            AdvancementsScreenAccessor f = (AdvancementsScreenAccessor) a;
            List<AdvancementTab> tabs = List.copyOf(f.tactile$getTabs().values());
            if (tabs.size() < 2) return;
            AdvancementTab next = tabs.get(Math.floorMod(tabs.indexOf(f.tactile$getSelectedTab()) + direction, tabs.size()));
            f.tactile$getAdvancements().setSelectedTab(next.getRootAdvancement(), true);
            TactileClient.slotTick();
            return;
        }
        if (ContainerParts.switchDrawnTab(mc.gui.screen(), direction)) {
            TactileClient.slotTick();
            return;
        }
        TabNavigationBar bar = mc.gui.screen() == null ? null : tabBar(mc.gui.screen());
        if (bar != null && !(mc.gui.screen() instanceof CreativeModeInventoryScreen)) {
            List<net.minecraft.client.gui.components.tabs.Tab> tabs = bar.getTabs();
            int n = tabs.size();
            var current = ((TabNavigationBarAccessor) bar).tactile$currentTabButton();
            int i = tabs.indexOf(current == null ? null : current.tab());
            // Step to the next tab that can be picked; the recipe book greys out empty ones.
            for (int step = 1; step <= n && n > 0; step++) {
                int j = Math.floorMod(i + direction * step, n);
                if (bar.children().get(j) instanceof AbstractWidget b && b.active) {
                    bar.selectTab(j, true);
                    Screen on = mc.gui.screen();
                    // 1.21.1 leaves the focus on a widget that is gone.
                    if (on.getFocused() != null && !on.children().contains(on.getFocused())) on.clearFocus();
                    // What was selected went with the old tab: select something again.
                    if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>) && !hasFocus()) navigate(Direction.DOWN);
                    TactileClient.slotTick();
                    break;
                }
            }
            return;
        }
        if (mc.gui.screen() instanceof CreativeModeInventoryScreen creative) {
            List<CreativeModeTab> tabs = CreativeModeTabs.tabs();
            int i = tabs.indexOf(TactileClient.loader().creativeTab(creative));
            if (i < 0 || tabs.isEmpty()) return;
            TactileClient.loader().openCreativeTab(creative, tabs.get(Math.floorMod(i + direction, tabs.size())));
            TactileClient.slotTick();
        }
    }

    @Override
    public void slotTick() {
        TactileClient.slotTick();
    }
}
