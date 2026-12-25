//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import net.minecraft.network.chat.Component;

/^* A button that is told what pressed it, as in newer versions. ^/
public abstract class OldButton extends net.minecraft.client.gui.components.AbstractButton {
    protected OldButton(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public final void onPress() {
        onPress(new MouseButtonInfo(0, 0));
    }

    public abstract void onPress(InputWithModifiers input);
}
*///?}
