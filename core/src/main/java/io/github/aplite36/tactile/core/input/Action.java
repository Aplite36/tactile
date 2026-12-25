package io.github.aplite36.tactile.core.input;

/**
 * Tactile's own actions. A binding stores an action as a string id: one of these names, or
 * {@code key:} followed by the name of any Minecraft or mod key binding (such as
 * {@code key:key.jump}), which presses that key binding. Names are stable: they are stored in
 * config files.
 */
public enum Action {
    JUMP, SNEAK, SPRINT,
    ATTACK, USE, PICK_BLOCK, DROP, SWAP_OFFHAND,
    INVENTORY, CHAT, PLAYER_LIST, PERSPECTIVE, PAUSE,
    HOTBAR_PREVIOUS, HOTBAR_NEXT,
    QUICK_MENU,
    /** Opens the radial menu; the left trackpad (or a stick) picks a slice. */
    RADIAL_MENU,
    /** Switches gyro aiming on and off (for the "toggle" gyro mode). */
    GYRO_TOGGLE,
    /** Held: gyro aiming does the opposite of what it otherwise would. Lets you re-centre your hands, or aim only while held. */
    GYRO_HOLD,
    NONE;

    public static final String KEY_PREFIX = "key:";
    /** No real key binding's name is near this long, and the menus measure and draw every letter of it. */
    private static final int LONGEST_ID = 200;

    /** Actions the game layer sends as a held key, as opposed to a single press. */
    public boolean isHeld() {
        return switch (this) {
            case JUMP, SNEAK, SPRINT, ATTACK, USE, PLAYER_LIST, GYRO_HOLD -> true;
            default -> false;
        };
    }

    public String id() {
        return name();
    }

    /** The built-in action an id names, or null for key bindings and unknown ids. */
    public static Action builtin(String id) {
        if (id == null || id.startsWith(KEY_PREFIX)) return null;
        try {
            return valueOf(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean isKey(String id) {
        return id != null && id.startsWith(KEY_PREFIX) && id.length() > KEY_PREFIX.length();
    }

    /** The key binding name in a {@code key:} id. */
    public static String keyName(String id) {
        return id.substring(KEY_PREFIX.length());
    }

    public static String key(String keyBindingName) {
        return KEY_PREFIX + keyBindingName;
    }

    public static boolean isNone(String id) {
        return id == null || id.isEmpty() || id.equals(NONE.name());
    }

    /** Key bindings act like a held key; built-ins say for themselves. */
    public static boolean isHeld(String id) {
        if (isKey(id)) return true;
        Action a = builtin(id);
        return a != null && a.isHeld();
    }

    /** Whether an id is one Tactile can carry out: a built-in or a key binding. */
    public static boolean isValid(String id) {
        return isKey(id) ? id.length() <= LONGEST_ID : builtin(id) != null;
    }
}
