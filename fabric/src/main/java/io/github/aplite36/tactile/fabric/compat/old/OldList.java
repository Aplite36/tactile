//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;

/^* A scrolling list whose rows can each have their own height, as in newer versions. ^/
public abstract class OldList<E extends OldList.Entry<E>> extends net.minecraft.client.gui.components.ContainerObjectSelectionList<E> {
    protected OldList(Minecraft mc, int width, int height, int y, int rowHeight) {
        super(mc, width, height, y, rowHeight);
    }

    protected abstract void renderScrollbar(GuiGraphics g, int mouseX, int mouseY);

    // The old list gives every row the same height, so the layout, hit testing and scrolling are done here.
    private E hovered;

    protected int addEntry(E entry, int height) {
        entry.height = height;
        int index = addEntry(entry);
        place();
        return index;
    }

    private void place() {
        int y = getY() + 2 - (int) getScrollAmount();
        for (E e : children()) {
            e.x = getRowLeft();
            e.y = y;
            e.width = getRowWidth();
            e.list = this;
            y += e.height;
        }
    }

    public void updateSizeAndPosition(int width, int height, int x, int y) {
        setSize(width, height);
        setPosition(x, y);
        setScrollAmount(getScrollAmount());
    }

    @Override
    protected int getMaxPosition() {
        int total = 0;
        for (E e : children()) total += e.height;
        return total;
    }

    public double scrollAmount() {
        return getScrollAmount();
    }

    @Override
    public void setClampedScrollAmount(double amount) {
        super.setClampedScrollAmount(amount);
        place();
    }

    protected int scrollBarX() {
        return getDefaultScrollbarPosition();
    }

    @Override
    protected final int getScrollbarPosition() {
        return scrollBarX();
    }

    protected int scrollerHeight() {
        return Math.clamp(height * height / Math.max(1, getMaxPosition() + 4), 32, Math.max(32, height - 8));
    }

    protected int scrollBarY() {
        return getMaxScroll() == 0 ? getY()
                : Math.max(getY(), (int) getScrollAmount() * (height - scrollerHeight()) / getMaxScroll() + getY());
    }

    protected void scrollToEntry(E entry) {
        int above = entry.y - getY() - 2;
        if (above < 0) setScrollAmount(getScrollAmount() + above);
        int below = getBottom() - entry.y - entry.height - 2;
        if (below < 0) setScrollAmount(getScrollAmount() - below);
    }

    @Override
    protected void ensureVisible(E entry) {
        scrollToEntry(entry);
    }

    @Override
    protected int getRowTop(int index) {
        return children().get(index).y;
    }

    @Override
    protected int getRowBottom(int index) {
        return getRowTop(index) + children().get(index).height;
    }

    // As in newer versions: a list or row that loses the focus also forgets what was focused inside it.
    @Override
    public void setFocused(boolean focused) {
        if (!focused) setFocused((GuiEventListener) null);
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        E before = getFocused();
        if (before != null && before != focused) before.setFocused(null);
        super.setFocused(focused);
    }

    @Override
    protected E getHovered() {
        return hovered;
    }

    private E entryAt(double x, double y) {
        for (E e : children()) if (e.isMouseOver(x, y)) return e;
        return null;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        place();
        hovered = isMouseOver(mouseX, mouseY) ? entryAt(mouseX, mouseY) : null;
        renderListBackground(g);
        enableScissor(g);
        for (E e : children()) {
            if (e.y + e.height >= getY() && e.y <= getBottom()) e.renderContent(g, mouseX, mouseY, e == hovered, partial);
        }
        g.disableScissor();
        renderListSeparators(g);
        renderScrollbar(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!isValidMouseClick(button)) return false;
        updateScrollingState(x, y, button);
        if (!isMouseOver(x, y)) return false;
        E entry = entryAt(x, y);
        if (entry != null && entry.mouseClicked(x, y, button)) {
            setFocused(entry);
            setDragging(true);
            return true;
        }
        return scrollbarVisible() && x >= scrollBarX() && x < scrollBarX() + 6;
    }

    public abstract static class Entry<E extends Entry<E>> extends net.minecraft.client.gui.components.ContainerObjectSelectionList.Entry<E> {
        int x, y, width, height;
        OldList<E> list;

        public abstract void renderContent(GuiGraphics g, int mouseX, int mouseY, boolean hovered, float partial);

        public int getY() {
            return y;
        }

        public int getContentX() {
            return x + 2;
        }

        public int getContentY() {
            return y + 2;
        }

        public int getContentWidth() {
            return width - 4;
        }

        public int getContentRight() {
            return x + width - 2;
        }

        @Override
        public boolean isMouseOver(double mx, double my) {
            return list != null && list.isMouseOver(mx, my) && mx >= x && mx < x + width && my >= y && my < y + height;
        }

        @Override
        public final void render(GuiGraphics g, int index, int top, int left, int width, int height,
                                 int mouseX, int mouseY, boolean hovered, float partial) {
            renderContent(g, mouseX, mouseY, hovered, partial);
        }
    }
}
*///?}
