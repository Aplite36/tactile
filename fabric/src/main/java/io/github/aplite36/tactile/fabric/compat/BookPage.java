package io.github.aplite36.tactile.fabric.compat;

import io.github.aplite36.tactile.fabric.mixin.MultiLineEditBoxAccessor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;

/** Pages of text to type in. On 1.21.1 a book's page is no widget: it has the keys when nothing is focused. */
public final class BookPage {
    private BookPage() {
    }

    /** Whether typing goes to a page of text right now. */
    public static boolean focused(Screen s) {
        if (s == null) return false;
        //? if <1.21.9
        /*if (s instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen) return s.getFocused() == null;*/
        var path = s.getCurrentFocusPath();
        return path != null && path.leafComponent() instanceof MultiLineEditBox;
    }

    /** Whether the arrow keys move a text cursor there, also when a button is selected. */
    public static boolean keepsArrows(Screen s) {
        //? if <1.21.9
        /*if (s instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen) return true;*/
        return focused(s);
    }

    /** Whether Enter makes a new line. A book's title is one line, and Enter would sign it. */
    public static boolean multiLine(Screen s) {
        //? if <1.21.9
        /*if (s instanceof io.github.aplite36.tactile.fabric.mixin.old.BookEditScreenAccessor b && b.tactile$signing()) return false;*/
        return focused(s);
    }

    public static final int TEXT_LINE = 9;

    public static int top(Screen s) {
        //? if <1.21.9
        /*if (s instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen) return 28;*/
        return page(s).getY();
    }

    public static int bottom(Screen s) {
        //? if <1.21.9
        /*if (s instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen) return 162;*/
        return page(s).getY() + page(s).getHeight();
    }

    /** Where the line being typed ends. */
    public static int typingLineBottom(Screen s) {
        //? if <1.21.9
        /*if (s instanceof io.github.aplite36.tactile.fabric.mixin.old.BookEditScreenAccessor b) return top(s) + 4 + (lineAtCursor(b) + 1) * TEXT_LINE;*/
        int line = ((MultiLineEditBoxAccessor) page(s)).tactile$getTextField().getLineAtCursor();
        return page(s).getY() + 4 + (line + 1) * TEXT_LINE - (int) ((AbstractScrollArea) page(s)).scrollAmount();
    }

    private static MultiLineEditBox page(Screen s) {
        var path = s.getCurrentFocusPath();
        return (MultiLineEditBox) path.leafComponent();
    }

    //? if <1.21.9 {
    /*private static int lineAtCursor(io.github.aplite36.tactile.fabric.mixin.old.BookEditScreenAccessor book) {
        if (book.tactile$signing()) return 2; // the title, a little lower than a page's first line
        String text = book.tactile$pageText();
        int cursor = book.tactile$pageEdit().getCursorPos();
        int[] line = {-1};
        net.minecraft.client.Minecraft.getInstance().font.getSplitter().splitLines(text, 114, net.minecraft.network.chat.Style.EMPTY, true,
                (style, start, end) -> {
                    if (start <= cursor) line[0]++;
                });
        // A line break at the very end starts a line that has no text yet.
        return Math.max(0, cursor == text.length() && text.endsWith("\n") ? line[0] + 1 : line[0]);
    }
    *///?}
}
