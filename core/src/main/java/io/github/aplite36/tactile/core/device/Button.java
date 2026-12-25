package io.github.aplite36.tactile.core.device;

/**
 * Every digital input the controller reports, with its bit in the 32-bit button field.
 * Names follow the printed labels. Verified on hardware against all 30 bits.
 */
public enum Button {
    A(0x00000001), B(0x00000002), X(0x00000004), Y(0x00000008),
    QAM(0x00000010), R3(0x00000020), MENU(0x00000040), R4(0x00000080),
    R5(0x00000100), RB(0x00000200), DPAD_DOWN(0x00000400), DPAD_RIGHT(0x00000800),
    DPAD_LEFT(0x00001000), DPAD_UP(0x00002000), VIEW(0x00004000), L3(0x00008000),
    STEAM(0x00010000), L4(0x00020000), L5(0x00040000), LB(0x00080000),
    R_STICK_TOUCH(0x00100000), R_PAD_TOUCH(0x00200000), R_PAD_CLICK(0x00400000), RT_CLICK(0x00800000),
    L_STICK_TOUCH(0x01000000), L_PAD_TOUCH(0x02000000), L_PAD_CLICK(0x04000000), LT_CLICK(0x08000000),
    R_GRIP(0x10000000), L_GRIP(0x20000000);

    private static final Button[] VALUES = values();

    public static final int DPAD_BITS = DPAD_UP.bit | DPAD_DOWN.bit | DPAD_LEFT.bit | DPAD_RIGHT.bit;
    /** Bitwise OR of every known bit. */
    public static final int KNOWN_BITS;

    static {
        int all = 0;
        for (Button b : VALUES) all |= b.bit;
        KNOWN_BITS = all;
    }

    public final int bit;

    Button(int bit) {
        this.bit = bit;
    }

    public boolean in(int buttons) {
        return (buttons & bit) != 0;
    }

    /** Touch and grip sensors, as opposed to things you press. */
    public boolean isSensor() {
        return this == R_STICK_TOUCH || this == R_PAD_TOUCH || this == L_STICK_TOUCH
                || this == L_PAD_TOUCH || this == R_GRIP || this == L_GRIP;
    }

    public static Button[] all() {
        return VALUES.clone();
    }
}
