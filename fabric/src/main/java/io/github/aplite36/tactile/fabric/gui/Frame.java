package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The one frame every Tactile screen sits in. Every screen uses the same size and position for a
 * given window, so moving between them (quick menu, settings, buttons, setup) never jumps.
 */
record Frame(int x, int y, int w, int h) {
    static final int MAX_W = 480;
    static final int MAX_H = 300;
    static final int HEADER = 24;
    static final int FOOTER = 26;

    static Frame of(int screenW, int screenH) {
        int w = Math.min(MAX_W, screenW - 12);
        int h = Math.min(MAX_H, screenH - 12);
        return new Frame((screenW - w) / 2, (screenH - h) / 2, w, h);
    }

    int right() {
        return x + w;
    }

    /** First y below the header line. */
    int top() {
        return y + HEADER + 1;
    }

    /** The footer line's y; content ends here. */
    int footer() {
        return y + h - FOOTER;
    }

    /** Where the n-th footer button from the right goes, given the widths of it and those to its right. */
    int footerButtonX(int... widthsFromRight) {
        int bx = right() - 8;
        for (int bw : widthsFromRight) bx -= bw + 4;
        return bx + 4;
    }

    int footerButtonY() {
        return footer() + 5;
    }

    /** Frame, header title(s), dividers and the footer's controller hints, which end before {@code hintsEnd}. */
    void draw(GuiGraphicsExtractor g, Font font, Component title, int hintsEnd, String[]... hints) {
        Ui.frame(g, x, y, w, h);
        g.text(font, title, x + 10, y + (HEADER - 8) / 2, Ui.TEXT, false);
        Ui.hline(g, x + 1, right() - 1, y + HEADER);
        Ui.hline(g, x + 1, right() - 1, footer());
        if (hints.length > 0) {
            Ui.hints(g, font, x + 10, footer() + 9, Ui.fitHints(font, hintsEnd - x - 16, hints));
        }
    }
}
