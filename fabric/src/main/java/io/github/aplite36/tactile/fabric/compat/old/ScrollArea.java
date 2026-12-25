//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/^* What newer versions have as AbstractScrollArea: lists and long texts, which 1.21.1 keeps apart. Added by mixins. ^/
public interface ScrollArea extends GuiEventListener {
    int getX();

    int getY();

    int getWidth();

    int getHeight();

    int getBottom();

    ScreenRectangle getRectangle();

    double tactile$scrollAmount();

    void tactile$setScrollAmount(double pixels);
}
*///?}
