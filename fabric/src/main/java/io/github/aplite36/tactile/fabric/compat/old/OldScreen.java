//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;

/^* A screen that takes keys and clicks as events, as newer versions pass them. ^/
public abstract class OldScreen extends net.minecraft.client.gui.screens.Screen {
    protected OldScreen(Component title) {
        super(title);
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        if (focused != getFocused()) super.setFocused(focused);
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(MouseButtonEvent.at(x, y, button), false);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(MouseButtonEvent.at(x, y, button));
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean charTyped(char typed, int modifiers) {
        return charTyped(new CharacterEvent(typed, modifiers));
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped((char) event.codepoint(), event.modifiers());
    }
}
*///?}
