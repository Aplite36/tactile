//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

/^* A key or button press as one object, as newer versions pass it. ^/
public interface InputWithModifiers {
    int input();

    int modifiers();

    default boolean isSelection() {
        return isConfirmation() || input() == 32;
    }

    default boolean isConfirmation() {
        return input() == 257 || input() == 335;
    }

    default boolean isLeft() {
        return input() == 263;
    }

    default boolean isRight() {
        return input() == 262;
    }

    default boolean isUp() {
        return input() == 265;
    }

    default boolean isDown() {
        return input() == 264;
    }
}
*///?}
