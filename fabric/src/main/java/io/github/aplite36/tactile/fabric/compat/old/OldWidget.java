//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import net.minecraft.network.chat.Component;

/^* A widget that takes keys and clicks as events, as newer versions pass them. ^/
public abstract class OldWidget extends net.minecraft.client.gui.components.AbstractWidget {
    protected OldWidget(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(MouseButtonEvent.at(x, y, button), false);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public final void onClick(double x, double y) {
        onClick(MouseButtonEvent.at(x, y, 0), false);
    }

    public void onClick(MouseButtonEvent event, boolean doubleClick) {
    }

    @Override
    protected final void onDrag(double x, double y, double dx, double dy) {
        onDrag(MouseButtonEvent.at(x, y, 0), dx, dy);
    }

    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    public boolean keyPressed(KeyEvent event) {
        return false;
    }
}
*///?}
