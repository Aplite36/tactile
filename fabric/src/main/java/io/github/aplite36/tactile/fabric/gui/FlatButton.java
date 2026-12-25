package io.github.aplite36.tactile.fabric.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Tactile's button: flat and dark to match its panels, with a cyan edge when selected. */
final class FlatButton extends AbstractButton {
    private final Runnable action;
    private final boolean primary;

    FlatButton(Component label, Runnable action) {
        this(label, false, action);
    }

    /** A primary button is the main way forward on a screen, like Done. */
    FlatButton(Component label, boolean primary, Runnable action) {
        super(0, 0, 80, 18, label);
        this.action = action;
        this.primary = primary;
    }

    FlatButton at(int x, int y, int w, int h) {
        setRectangle(w, h, x, y);
        return this;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && (isHovered() || isFocused());
        int fill = !active ? Ui.CONTROL_OFF : primary ? (hot ? Ui.PRIMARY_HOT : Ui.PRIMARY) : (hot ? Ui.CONTROL_HOT : Ui.CONTROL);
        Ui.control(g, x, y, w, h, fill);
        if (Ui.showFocus(this) && active) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
        var font = Minecraft.getInstance().font;
        String text = Ui.fit(font, getMessage().getString(), w - 8);
        g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2 + 1, active ? Ui.TEXT : Ui.TEXT_FAINT, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
