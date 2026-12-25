//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import com.mojang.blaze3d.platform.InputConstants;

public record KeyEvent(int key, int scancode, int modifiers) implements InputWithModifiers {
    @Override
    public int input() {
        return key;
    }

    public boolean isEscape() {
        return key == InputConstants.KEY_ESCAPE;
    }
}
*///?}
