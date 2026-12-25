package io.github.aplite36.tactile.core.device;

/**
 * Decodes input reports. All fields are little-endian. {@code data[0]} is the report ID,
 * as hidapi returns it for devices with numbered reports.
 */
public final class Report {
    public static final int ID_STATE = 0x42;       // USB and puck
    public static final int ID_BATTERY = 0x43;
    public static final int ID_STREAM_FEEDBACK = 0x44;
    public static final int ID_STATE_BLE = 0x45;   // Bluetooth
    public static final int ID_WIRELESS_ALT = 0x46;
    public static final int ID_STATE_TS = 0x47;    // with trackpad timestamp
    public static final int ID_WIRELESS = 0x79;

    /** Bytes after the report ID in a state report without quaternion. */
    public static final int STATE_BODY = 45;
    /** Bytes after the report ID in the puck's state report, which adds a quaternion. */
    public static final int STATE_BODY_QUAT = 53;

    /** What a wireless report says happened. */
    public enum Wireless { CONNECTED, DISCONNECTED, OTHER }

    private Report() {
    }

    /** True when {@code data} holds a state report that {@link #state} can decode. */
    public static boolean isState(byte[] data, int len) {
        if (len < 1 + STATE_BODY) return false;
        int id = data[0] & 0xFF;
        return id == ID_STATE || id == ID_STATE_BLE || id == ID_STATE_TS;
    }

    /** Decodes a state report, or returns null if {@code data} isn't one. */
    public static ControllerState state(byte[] data, int len) {
        if (!isState(data, len)) return null;
        int id = data[0] & 0xFF;
        int seq = u8(data, 1);
        int buttons = i32(data, 2);
        int lt = i16(data, 6), rt = i16(data, 8);
        int lx = i16(data, 10), ly = i16(data, 12), rx = i16(data, 14), ry = i16(data, 16);
        if (id == ID_STATE_TS) {
            // seq, buttons, triggers, sticks, u16 pad_ts, pads, u16 IMU timestamp (units of 32 us), IMU
            int padTs = u16(data, 18);
            return new ControllerState(seq, buttons, lt, rt, lx, ly, rx, ry,
                    i16(data, 20), i16(data, 22), u16(data, 24),
                    i16(data, 26), i16(data, 28), u16(data, 30),
                    u16(data, 32) * 32L,
                    i16(data, 34), i16(data, 36), i16(data, 38),
                    i16(data, 40), i16(data, 42), i16(data, 44),
                    false, 0, 0, 0, 0, padTs);
        }
        boolean quat = len >= 1 + STATE_BODY_QUAT;
        return new ControllerState(seq, buttons, lt, rt, lx, ly, rx, ry,
                i16(data, 18), i16(data, 20), u16(data, 22),
                i16(data, 24), i16(data, 26), u16(data, 28),
                i32(data, 30) & 0xFFFFFFFFL,
                i16(data, 34), i16(data, 36), i16(data, 38),
                i16(data, 40), i16(data, 42), i16(data, 44),
                quat,
                quat ? i16(data, 46) : 0, quat ? i16(data, 48) : 0,
                quat ? i16(data, 50) : 0, quat ? i16(data, 52) : 0,
                -1);
    }

    /** Decodes report 0x43, or returns null if {@code data} isn't one. */
    public static BatteryStatus battery(byte[] data, int len) {
        if (len < 3 || (data[0] & 0xFF) != ID_BATTERY) return null;
        return new BatteryStatus(u8(data, 1), u8(data, 2));
    }

    /** Decodes report 0x44 (grip stream feedback, flags in byte 2), or returns null. */
    public static StreamFeedback streamFeedback(byte[] data, int len) {
        if (len < 3 || (data[0] & 0xFF) != ID_STREAM_FEEDBACK) return null;
        return new StreamFeedback(u8(data, 2));
    }

    /** Decodes a wireless connect/disconnect report from the puck, or returns null. */
    public static Wireless wireless(byte[] data, int len) {
        if (len < 2) return null;
        int id = data[0] & 0xFF;
        if (id != ID_WIRELESS && id != ID_WIRELESS_ALT) return null;
        return switch (data[1]) {
            case 1 -> Wireless.DISCONNECTED;
            case 2 -> Wireless.CONNECTED;
            default -> Wireless.OTHER;
        };
    }

    static int u8(byte[] d, int o) {
        return d[o] & 0xFF;
    }

    static int u16(byte[] d, int o) {
        return (d[o] & 0xFF) | (d[o + 1] & 0xFF) << 8;
    }

    static int i16(byte[] d, int o) {
        return (short) u16(d, o);
    }

    static int i32(byte[] d, int o) {
        return u16(d, o) | u16(d, o + 2) << 16;
    }
}
