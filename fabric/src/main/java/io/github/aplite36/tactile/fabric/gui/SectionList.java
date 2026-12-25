package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The scrolling column of one settings section. Unlike vanilla's options list, rows follow the list's own
 * position and width, so it can sit beside the sidebar. Rows: a pair of widgets, one wide widget, a section
 * header with a rule, a wrapped note, or a card.
 */
final class SectionList extends ContainerObjectSelectionList<SectionList.Row> {
    static final int ROW_H = 22;
    static final int GAP = 6;
    private static final int PAD = 8;
    private final int rowWidth;

    SectionList(Minecraft mc, int width) {
        super(mc, width, 0, 0, ROW_H);
        this.centerListVertically = false;
        this.rowWidth = width - 2 * PAD - 4; // room for the scroll bar
    }

    int rowWidth() {
        return rowWidth;
    }

    @Override
    public int getRowWidth() {
        return rowWidth;
    }

    @Override
    public int getRowLeft() {
        return getX() + PAD;
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 6;
    }

    /** A settings row (name on the left, control on the right) across the full width. */
    void row(AbstractWidget row) {
        row.setWidth(rowWidth);
        addEntry(new Widgets(List.of(row), 0), Rows.HEIGHT + 2);
    }

    /** Moves focus to a widget in the list and scrolls it into view. */
    void focus(AbstractWidget w) {
        for (Row r : children()) {
            if (r.children().contains(w)) {
                r.setFocused(w);
                setFocused(r);
                scrollToEntry(r);
                return;
            }
        }
    }

    /** The same, with the header above it at the top of the view. */
    void focusBelowHeader(AbstractWidget w) {
        focus(w);
        int i = children().indexOf(getFocused());
        if (i > 0) setScrollAmount(scrollAmount() + children().get(i - 1).getY() - getY());
    }

    /** The focused widget inside the list, if any. */
    @Nullable GuiEventListener focusedWidget() {
        Row r = getFocused();
        return r == null ? null : r.getFocused();
    }

    /** A thin rounded thumb instead of vanilla's bevelled one. */
    @Override
    protected void extractScrollbar(GuiGraphicsExtractor g) {
        if (!scrollable()) return;
        int x = scrollBarX() + 2;
        g.fill(x, getY() + 2, x + 2, getBottom() - 2, Ui.DIVIDER);
        int top = scrollBarY(), h = scrollerHeight();
        Ui.rounded(g, x - 1, top + 2, 4, Math.max(8, h - 4), Ui.CONTROL_HOT);
    }

    @Override
    protected void extractListBackground(GuiGraphicsExtractor g) {
        // The screen's frame is the background.
    }

    @Override
    protected void extractListSeparators(GuiGraphicsExtractor g) {
    }

    void header(Component text) {
        int top = children().isEmpty() ? 4 : 10;
        addEntry(new Header(text, top), top + 13);
    }

    /** A little space between groups of rows. */
    void gap() {
        addEntry(new Note(List.of()), GAP);
    }

    /** The widgets that can be selected, in order. */
    List<AbstractWidget> widgets() {
        List<AbstractWidget> all = new ArrayList<>();
        for (Row r : children()) for (GuiEventListener e : r.children()) if (e instanceof AbstractWidget w) all.add(w);
        return all;
    }

    /** Room for so many lines of help under the list, with the rule above them. */
    static int helpHeight(int lines) {
        return lines == 0 ? 0 : lines * 10 + 9;
    }

    /** Lines the longest explanation here takes, and at least {@code atLeast}, so a long translation has room. 0 stays 0. */
    int helpLines(int atLeast) {
        if (atLeast == 0) return 0;
        int lines = atLeast;
        for (AbstractWidget w : widgets()) {
            if (w instanceof Rows.Row r && r.help() != null) lines = Math.max(lines, wrap(r.help()).size());
        }
        return lines;
    }

    private List<FormattedCharSequence> wrap(Component help) {
        return minecraft.font.split(help, rowWidth - 4);
    }

    /** The highlighted row's explanation, under a thin rule, in the room left below the list. */
    void drawHelp(GuiGraphicsExtractor g) {
        Rows.Row row = null;
        for (AbstractWidget w : widgets()) {
            if (!(w instanceof Rows.Row r) || !r.hot() || r.getBottom() <= getY() || r.getY() >= getBottom()) continue;
            if (row == null || Ui.showFocus(r)) row = r;
        }
        Component help = row == null ? null : row.help();
        if (help == null) return;
        int x = getRowLeft() + 2, y = getBottom(); // in line with the rows
        g.fill(x, y + 1, x + rowWidth, y + 2, Ui.DIVIDER);
        for (FormattedCharSequence line : wrap(help)) {
            g.text(minecraft.font, line, x, y + 6, Ui.TEXT_DIM, false);
            y += 10;
        }
    }

    /** Whether there's more than fits. */
    boolean scrolls() {
        return scrollable();
    }

    void note(Component text) {
        List<FormattedCharSequence> lines = minecraft.font.split(text, rowWidth);
        addEntry(new Note(lines), lines.size() * 10 + 6);
    }

    /** Faint centred text with space around it, for the mod's name and maker. */
    void credit(Component... lines) {
        addEntry(new Credit(List.of(lines)), lines.length * 11 + 12);
    }

    private static final class Credit extends Row {
        private final List<Component> lines;

        Credit(List<Component> lines) {
            this.lines = lines;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            var font = Minecraft.getInstance().font;
            int y = getContentY() + 7;
            int cx = (getContentX() + getContentRight()) / 2;
            for (int i = 0; i < lines.size(); i++) {
                g.centeredText(font, Ui.fit(font, lines.get(i).getString(), getContentWidth()), cx, y, i == 0 ? Ui.TEXT_DIM : Ui.TEXT_FAINT);
                y += 11;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends net.minecraft.client.gui.narration.NarratableEntry> narratables() {
            return List.of();
        }
    }

    /** A note in amber with a mark in front, for things worth a second thought. */
    void warning(Component text) {
        List<FormattedCharSequence> lines = minecraft.font.split(text, rowWidth - 26);
        addEntry(new Warning(lines), lines.size() * 10 + 10);
    }

    void card(AbstractWidget card) {
        card.setWidth(rowWidth);
        addEntry(new Widgets(List.of(card), 0), card.getHeight() + GAP);
    }

    abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
    }

    /** One or two widgets laid out from the row's left edge. */
    private static final class Widgets extends Row {
        private final List<AbstractWidget> widgets;
        private final int step;

        Widgets(List<AbstractWidget> widgets, int step) {
            // step is the x distance between widgets in a row, for rows of more than one.
            this.widgets = widgets;
            this.step = step;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            int x = getContentX();
            for (AbstractWidget w : widgets) {
                w.setPosition(x, getContentY());
                w.extractRenderState(g);
                x += step;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    /** A grey section name with a thin rule running to the right edge. */
    private static final class Header extends Row {
        private final Component text;
        private final int top;

        Header(Component text, int top) {
            this.text = text;
            this.top = top;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            var font = Minecraft.getInstance().font;
            int x = getContentX(), y = getContentY() + top;
            g.text(font, text, x, y, Ui.LABEL_NAME, false);
            int lineX = x + font.width(text) + 6;
            g.fill(lineX, y + 4, getContentRight(), y + 5, Ui.PANEL_EDGE);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    private static final class Warning extends Row {
        private final List<FormattedCharSequence> lines;

        Warning(List<FormattedCharSequence> lines) {
            this.lines = new ArrayList<>(lines);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            var font = Minecraft.getInstance().font;
            int x = getContentX(), y = getContentY() + 3;
            int h = lines.size() * 10 + 4;
            g.fill(x, y - 2, getContentRight(), y - 2 + h, 0x30FFB300);
            g.fill(x, y - 2, x + 2, y - 2 + h, Ui.WARNING);
            g.text(font, "!", x + 6, y, Ui.WARNING, false);
            for (FormattedCharSequence line : lines) {
                g.text(font, line, x + 14, y, Ui.WARNING, false);
                y += 10;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    /** Explanatory text, wrapped to the row width. */
    private static final class Note extends Row {
        private final List<FormattedCharSequence> lines;

        Note(List<FormattedCharSequence> lines) {
            this.lines = new ArrayList<>(lines);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
            var font = Minecraft.getInstance().font;
            int y = getContentY() + 2;
            for (FormattedCharSequence line : lines) {
                g.text(font, line, getContentX(), y, Ui.TEXT_DIM, false);
                y += 10;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }
}
