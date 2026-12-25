package io.github.aplite36.tactile.core.input;

/**
 * Everything core asks of the game. Each Minecraft version implements this once; nothing
 * else in core knows Minecraft exists.
 */
public interface GameBridge {
    /** A screen (inventory, pause menu, chat...) is open. */
    boolean screenOpen();

    /** Analog movement for this tick. Both -1..1; right and forward are positive. */
    void setMovement(float right, float forward);

    /**
     * Hold or release an action that the game reads as a held key: a held built-in (see
     * {@link Action#isHeld()}) or a {@code key:} key binding.
     */
    void setHeld(String action, boolean down);

    /** Press an action once. */
    void press(String action);

    /** Turn the camera by these many degrees. Positive pitch looks down, as in Minecraft. */
    void turn(float yawDegrees, float pitchDegrees);

    /** True in a single-player game that isn't paused yet, where pausing is allowed. */
    boolean canPause();

    /** A light tap on the controller, as the hotbar strip passes each slot. */
    default void hapticTick() {
    }

}
