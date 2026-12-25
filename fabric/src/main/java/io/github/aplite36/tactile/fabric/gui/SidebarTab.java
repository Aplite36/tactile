package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** One row of the settings sidebar: an icon and a name, with an accent bar when it's the open section. */
final class SidebarTab extends AbstractButton {
    private final Identifier icon;
    private final Runnable onPress;
    boolean current;

    SidebarTab(int x, int y, int w, int h, Component name, String icon, Runnable onPress) {
        super(x, y, w, h, name);
        this.icon = Ui.sprite("icon/" + icon);
        this.onPress = onPress;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        onPress.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        if (current) {
            Ui.rounded(g, x, y, w, h, Ui.ROW_HOT);
            g.fill(x, y + 3, x + 2, y + h - 3, Ui.ACCENT);
        } else if (isHovered() || isFocused()) {
            Ui.rounded(g, x, y, w, h, Ui.ROW);
        }
        if (Ui.showFocus(this)) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
        if (w < 40) {
            // Narrow sidebar: just the icon, centred.
            g.blitSprite(GuiPipeline.TEXTURED, icon, x + (w - 12) / 2, y + (h - 12) / 2, 12, 12);
            return;
        }
        g.blitSprite(GuiPipeline.TEXTURED, icon, x + 6, y + (h - 12) / 2, 12, 12);
        var font = Minecraft.getInstance().font;
        g.text(font, Ui.fit(font, getMessage().getString(), w - 28), x + 23, y + (h - 8) / 2,
                current ? Ui.TEXT : Ui.TEXT_DIM, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
