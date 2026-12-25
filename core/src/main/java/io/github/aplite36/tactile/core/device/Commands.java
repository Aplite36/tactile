package io.github.aplite36.tactile.core.device;

/**
 * Builds the reports the mod sends. Every layout here is copied from SDL's driver and
 * was checked on hardware with the probe, except where marked unverified.
 */
public final class Commands {
    public static final int SIDE_BOTH = 3;

    /** The sides report 0x82 takes for every motor, as effects.json has them: both pads, then both grips. */
    static final int[] HAPTIC_SIDES = {2, 5};

    static final int FEATURE_REPORT_ID = 0x01;
    static final int SET_SETTINGS_VALUES = 0x87;
    static final int SETTING_LIZARD_MODE = 9;
    static final int SETTING_IMU_MODE = 48;
    static final int IMU_RAW_ACCEL_GYRO = 0x0008 | 0x0010;
    static final int FEATURE_REPORT_BYTES = 64;

    static final int OUT_RUMBLE = 0x80;
    static final int OUT_PULSE = 0x81;
    static final int OUT_COMMAND = 0x82;
    static final int OUT_LFO_TONE = 0x83;
    static final int OUT_LOG_SWEEP = 0x84;

    private Commands() {
    }

    /**
     * Turns lizard mode (the controller pretending to be a mouse and keyboard) off and raw IMU
     * data on. The firmware reverts after a few seconds, so this must be resent about every 2.5 s.
     */
    public static OutputReport fullReports() {
        byte[] body = new byte[FEATURE_REPORT_BYTES - 1];
        Writer w = new Writer(body);
        w.u8(SET_SETTINGS_VALUES).u8(6)
                .u8(SETTING_LIZARD_MODE).u16(0)
                .u8(SETTING_IMU_MODE).u16(IMU_RAW_ACCEL_GYRO);
        return new OutputReport(FEATURE_REPORT_ID, body, true);
    }

    /** A train of pulses on one or both motors. */
    public static OutputReport pulse(int side, int onMicros, int offMicros, int repeat) {
        byte[] body = new byte[7];
        new Writer(body).u8(side).u16(onMicros).u16(offMicros).u16(repeat);
        return new OutputReport(OUT_PULSE, body, false);
    }

    /** Turns off whatever a side's motors are playing. Unverified: from SDL's command list, not tried on hardware. */
    static OutputReport hapticsOff(int side) {
        return new OutputReport(OUT_COMMAND, new byte[]{(byte) side, 0, 0}, false);
    }

    /** A tone, which is how the haptics play notes. {@code gainDb} 0 is full strength. */
    public static OutputReport tone(int side, int gainDb, int freqHz, int durationMs, int lfoHz, int lfoDepth) {
        byte[] body = new byte[9];
        new Writer(body).u8(side).i8(gainDb).u16(freqHz).u16(durationMs).u16(lfoHz).u8(lfoDepth);
        return new OutputReport(OUT_LFO_TONE, body, false);
    }

    /** A logarithmic frequency sweep. */
    public static OutputReport sweep(int side, int gainDb, int durationMs, int startHz, int endHz) {
        byte[] body = new byte[8];
        new Writer(body).u8(side).i8(gainDb).u16(durationMs).u16(startHz).u16(endHz);
        return new OutputReport(OUT_LOG_SWEEP, body, false);
    }

    /** Classic rumble. Stops after about 50 ms unless resent. */
    public static OutputReport rumble(int leftSpeed, int rightSpeed) {
        byte[] body = new byte[9];
        new Writer(body).u8(0).u16(0).u16(leftSpeed).i8(0).u16(rightSpeed).i8(0);
        return new OutputReport(OUT_RUMBLE, body, false);
    }

    private static final class Writer {
        private final byte[] b;
        private int o;

        Writer(byte[] b) {
            this.b = b;
        }

        Writer u8(int v) {
            b[o++] = (byte) v;
            return this;
        }

        Writer i8(int v) {
            return u8(v);
        }

        Writer u16(int v) {
            b[o++] = (byte) v;
            b[o++] = (byte) (v >> 8);
            return this;
        }
    }
}
