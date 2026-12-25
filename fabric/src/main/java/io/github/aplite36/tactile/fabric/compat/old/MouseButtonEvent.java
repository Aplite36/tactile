//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

public record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) implements InputWithModifiers {
    static MouseButtonEvent at(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    public int button() {
        return buttonInfo.button();
    }

    @Override
    public int input() {
        return buttonInfo.button();
    }

    @Override
    public int modifiers() {
        return buttonInfo.modifiers();
    }
}
*///?}
