package io.github.aplite36.tactile.core.screen;

import java.util.List;

/**
 * What the screen controls need from the game while a screen (inventory, chest, menu) is open.
 * Coordinates are Minecraft's GUI-scaled pixels.
 */
public interface ScreenBridge {
    enum Direction { UP, DOWN, LEFT, RIGHT }

    /**
     * Something to select in a container screen: an inventory slot, or another widget such as
     * an enchanting option, a trade or a recipe book button ({@code item} false).
     */
    record Slot(int x, int y, int width, int height, boolean item) {
        public Slot(int x, int y, int width, int height) {
            this(x, y, width, height, true);
        }

        public double centerX() { return x + width / 2.0; }
        public double centerY() { return y + height / 2.0; }
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    int width();

    int height();

    /** Where the game thinks the mouse is. */
    double cursorX();

    double cursorY();

    /** Moves the game's idea of the mouse; the system pointer is left alone. */
    void moveCursor(double x, double y);

    /** Inventory slots on screen; empty for screens without any. */
    List<Slot> slots();

    /** @param button 0 left, 1 right */
    void mouseButton(int button, boolean down, boolean shift);

    /** True while the pointer has an item stack in hand. */
    default boolean carrying() {
        return false;
    }

    /** Tells the screen the held mouse button was dragged to where the cursor is now. */
    default void drag() {
    }

    /** The next click counts as a first click, not the second half of a double-click. */
    default void forgetClick() {
    }

    /**
     * If the cursor is on the last visible row of a scrolling list (trades, patterns), scrolls it one
     * row up or down. Returns how far the contents moved up the screen, 0 if there's nothing more.
     */
    default double scrollList(Direction direction) {
        return 0;
    }

    /** Positive scrolls up, as a mouse wheel does. */
    void scroll(double notches);

    /** True if a button or other widget has keyboard focus. */
    boolean hasFocus();

    /** Moves keyboard focus, as the arrow keys do. */
    void navigate(Direction direction);

    /** Activates the focused widget, as Enter does. */
    void activateFocused();

    /** Closes the screen or goes back, as Escape does. */
    void back();

    /** Switches tabs (creative inventory). */
    void switchTab(int direction);

    /** Whether the screen has nothing to select, only things to click: some mods' screens. */
    default boolean pointerOnly() {
        return false;
    }

    /** Whether the screen is a map to move around with the sticks (advancements). */
    default boolean hasMap() {
        return false;
    }

    /** Moves the view across the map, in GUI pixels: positive looks right and down. */
    default void moveMap(double dx, double dy) {
    }

    /** A held direction repeats: moves the selection again, or a slider further the longer it's held. */
    default void navigateHeld(Direction d, int repeats) {
        navigate(d);
    }

    /** X in a menu: resets the selected setting where the screen supports it. True if used. */
    default boolean reset() {
        return false;
    }

    /**
     * Y in a menu with no slots: the screen's extra action, if it has one (such as more options
     * for the selected row). Returns false if the screen has none.
     */
    default boolean secondary() {
        return false;
    }

    /** A light tick when the selection reaches a new slot or button. */
    void slotTick();

    /** Whether X and Y belong to the open screen even while the trackpad cursor is out, instead of clicking. */
    default boolean keepsXY() {
        return false;
    }

    /** Moves the game's mouse somewhere it hovers nothing, so only the keyboard focus shows. */
    void clearHover();

    /** The controller was just used: it owns the cursor until the real mouse moves. */
    void controllerActive();
}
