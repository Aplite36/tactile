package io.github.aplite36.tactile.core.device;

/**
 * One decoded state report. Raw integer units, exactly as the controller sends them.
 *
 * <ul>
 *   <li>Sticks: -32767..32767, Y is up-positive.</li>
 *   <li>Triggers: 0..32767.</li>
 *   <li>Trackpads: -32768..32767 per axis, pressure 0..32768.</li>
 *   <li>Gyro: 32768 = 2000 deg/s. Accel: 32768 = 2 g. With the controller flat, raw Z is yaw.</li>
 * </ul>
 *
 * @param imuTimestampUs IMU sample time in microseconds (wraps at 32 bits for 0x42/0x45)
 * @param padTimestamp   trackpad timestamp from report 0x47, or -1 when the report has none
 * @param hasQuaternion  true for the 53-byte variant the puck sends
 */
public record ControllerState(
        int seq,
        int buttons,
        int leftTrigger, int rightTrigger,
        int leftX, int leftY, int rightX, int rightY,
        int leftPadX, int leftPadY, int leftPadPressure,
        int rightPadX, int rightPadY, int rightPadPressure,
        long imuTimestampUs,
        int accelX, int accelY, int accelZ,
        int gyroX, int gyroY, int gyroZ,
        boolean hasQuaternion, int quatW, int quatX, int quatY, int quatZ,
        int padTimestamp
) {
    public static final float STICK_MAX = 32767f;
    public static final float TRIGGER_MAX = 32767f;
    public static final float GYRO_DPS_PER_LSB = 2000f / 32768f;
    public static final float ACCEL_G_PER_LSB = 2f / 32768f;

    /** A state with nothing pressed and everything centred. */
    public static final ControllerState NEUTRAL = new ControllerState(0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);

    public boolean pressed(Button b) {
        return (buttons & b.bit) != 0;
    }

    /** Past what an untouched stick or trigger reads: about 5% at rest. */
    private static final int AT_REST = 4096;

    /** Whether anything is pressed, touched, gripped or pushed. False for a controller nobody is holding. */
    boolean inUse() {
        return buttons != 0 || leftTrigger > AT_REST || rightTrigger > AT_REST
                || Math.max(Math.max(Math.abs(leftX), Math.abs(leftY)), Math.max(Math.abs(rightX), Math.abs(rightY))) > AT_REST;
    }

    /** The same state with these button bits off. */
    ControllerState without(int bits) {
        return new ControllerState(seq, buttons & ~bits, leftTrigger, rightTrigger, leftX, leftY, rightX, rightY,
                leftPadX, leftPadY, leftPadPressure, rightPadX, rightPadY, rightPadPressure, imuTimestampUs,
                accelX, accelY, accelZ, gyroX, gyroY, gyroZ, hasQuaternion, quatW, quatX, quatY, quatZ, padTimestamp);
    }

    public float leftStickX() { return clamp1(leftX / STICK_MAX); }
    public float leftStickY() { return clamp1(leftY / STICK_MAX); }
    public float rightStickX() { return clamp1(rightX / STICK_MAX); }
    public float rightStickY() { return clamp1(rightY / STICK_MAX); }
    public float leftTriggerValue() { return clamp01(leftTrigger / TRIGGER_MAX); }
    public float rightTriggerValue() { return clamp01(rightTrigger / TRIGGER_MAX); }

    /**
     * Where a thumb is on a trackpad, from 0 (left, top) to 1 (right, bottom). Raw pad Y grows
     * upwards like the sticks, so it's flipped here to match the screen.
     */
    public double leftPadXShare() { return (leftPadX + 32768) / 65535.0; }
    public double leftPadYShare() { return 1 - (leftPadY + 32768) / 65535.0; }
    public double rightPadXShare() { return (rightPadX + 32768) / 65535.0; }
    public double rightPadYShare() { return 1 - (rightPadY + 32768) / 65535.0; }

    public float gyroXDps() { return gyroX * GYRO_DPS_PER_LSB; }
    public float gyroYDps() { return gyroY * GYRO_DPS_PER_LSB; }
    public float gyroZDps() { return gyroZ * GYRO_DPS_PER_LSB; }

    private static float clamp1(float v) {
        return v < -1f ? -1f : Math.min(v, 1f);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }
}
