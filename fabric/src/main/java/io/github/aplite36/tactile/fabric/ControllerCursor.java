package io.github.aplite36.tactile.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;

/** The cursor drawn while the right trackpad drives the mouse: a small pixel arrow. */
final class ControllerCursor {
    // # outline, o fill, + accent at the tip
    private static final String[] ARROW = {
            "#",
            "##",
            "#+#",
            "#++#",
            "#oo+#",
            "#oooo#",
            "#ooooo#",
            "#oooooo#",
            "#ooooooo#",
            "#ooooo####",
            "#oo#oo#",
            "#o# #oo#",
            "##  #oo#",
            "     ##",
    };
    private static final int OUTLINE = 0xFF15151A;
    private static final int FILL = 0xFFF2F2F2;
    private static final int ACCENT = 0xFF5CC8F0;

    private ControllerCursor() {
    }

    static void draw(GuiGraphicsExtractor g, Minecraft mc) {
        int x = (int) Math.round(mc.mouseHandler.getScaledXPos(mc.getWindow()));
        int y = (int) Math.round(mc.mouseHandler.getScaledYPos(mc.getWindow()));
        g.nextStratum();
        for (int row = 0; row < ARROW.length; row++) {
            String line = ARROW[row];
            for (int col = 0, end; col < line.length(); col = end) {
                end = col + 1;
                while (end < line.length() && line.charAt(end) == line.charAt(col)) end++;
                int color = switch (line.charAt(col)) {
                    case '#' -> OUTLINE;
                    case 'o' -> FILL;
                    case '+' -> ACCENT;
                    default -> 0;
                };
                if (color != 0) g.fill(x + col, y + row, x + end, y + row + 1, color);
            }
        }
    }

    /** The console-style pointer for inventories, moved by the left stick. Hotspot in the middle. */
    static void drawStickPointer(GuiGraphicsExtractor g, Minecraft mc, boolean pressed) {
        int x = (int) Math.round(mc.mouseHandler.getScaledXPos(mc.getWindow()));
        int y = (int) Math.round(mc.mouseHandler.getScaledYPos(mc.getWindow()));
        g.nextStratum();
        g.blitSprite(GuiPipeline.TEXTURED, net.minecraft.resources.Identifier.fromNamespaceAndPath("tactile_controller", pressed ? "pointer/pointer_pressed" : "pointer/pointer"), x - 4, y - 4, 9, 9);
    }
}
