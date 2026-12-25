package io.github.aplite36.tactile.fabric;

import net.minecraft.util.Util;

/**
 * What the controller wants from the player's movement input this tick. Written on the
 * client thread by {@link FabricGameBridge}, read by the KeyboardInput mixin on the same thread.
 */
public final class TactileInput {
    public static float right;
    public static float forward;
    public static boolean jump;
    public static boolean sneak;
    public static boolean sprint;
    /** When the stick last moved the player. */
    private static long movedAtMs;

    private TactileInput() {
    }

    static void setMovement(float r, float f) {
        right = r;
        forward = f;
        if (r != 0 || f != 0) movedAtMs = Util.getMillis();
    }

    /** True while the stick is moving the player, and for a second after. */
    public static boolean recentlyMoved() {
        return Util.getMillis() - movedAtMs < 1000;
    }

    public static boolean moving() {
        return right != 0 || forward != 0;
    }

    public static void clear() {
        right = forward = 0;
        jump = sneak = sprint = false;
    }
}
