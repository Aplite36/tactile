package io.github.aplite36.tactile.core.device;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class ReportTest {
    static List<Fixtures.Packet> packets;

    @BeforeAll
    static void load() throws IOException {
        packets = Fixtures.bleMap();
    }

    private static List<ControllerState> states(String step) {
        return packets.stream()
                .filter(p -> step.equals(p.step()))
                .map(p -> Report.state(p.data(), p.data().length))
                .filter(s -> s != null)
                .toList();
    }

    @Test
    void everyBluetoothStatePacketDecodes() {
        long n = packets.stream().filter(p -> p.id() == Report.ID_STATE_BLE).count();
        assertEquals(2111, n);
        for (Fixtures.Packet p : packets) {
            if (p.id() != Report.ID_STATE_BLE) continue;
            assertEquals(46, p.data().length);
            ControllerState s = Report.state(p.data(), p.data().length);
            assertNotNull(s);
            assertFalse(s.hasQuaternion());
            assertEquals(-1, s.padTimestamp());
            assertEquals(0, s.buttons() & ~Button.KNOWN_BITS, "unknown button bit");
        }
    }

    /**
     * The recording keeps only part of each step, so check runs of back-to-back packets.
     * Bluetooth very occasionally loses one (3 of about 2,000 here).
     */
    @Test
    void sequenceNumbersAreConsecutive() {
        int skips = 0;
        ControllerState prev = null;
        double prevT = 0;
        int checked = 0;
        for (Fixtures.Packet p : packets) {
            ControllerState s = Report.state(p.data(), p.data().length);
            if (s == null) continue;
            if (prev != null && p.t() - prevT < 0.035) {
                if (((prev.seq() + 1) & 0xFF) != s.seq()) skips++;
                checked++;
            }
            prev = s;
            prevT = p.t();
        }
        assertTrue(checked > 1500, "checked " + checked);
        assertTrue(skips <= 5, skips + " skipped sequence numbers");
    }

    @Test
    void summaryBitsMatchEnum() throws IOException {
        String summary = Fixtures.summary();
        Matcher m = Pattern.compile("\"([A-Z_0-9]+)\": \\{\\s*\"status\": \"[A-Z]+\",\\s*\"bits\": \"0x([0-9a-f]+)\"")
                .matcher(summary);
        int n = 0;
        while (m.find()) {
            assertEquals(Integer.parseUnsignedInt(m.group(2), 16), Button.valueOf(m.group(1)).bit, m.group(1));
            n++;
        }
        // 23 pressable buttons. The probe flagged VIEW and MENU as "MISMATCH" only because SDL's
        // names for those two bits are swapped; the bits match the printed labels.
        assertEquals(23, n);
    }

    @Test
    void gripsAndTouchSensors() {
        assertTrue(states("touch:grips_on").stream().anyMatch(s -> s.pressed(Button.L_GRIP) && s.pressed(Button.R_GRIP)));
        assertTrue(states("touch:grips_off").stream().noneMatch(s -> s.pressed(Button.L_GRIP) || s.pressed(Button.R_GRIP)));
        assertTrue(states("touch:left_grip_only").stream().allMatch(s -> !s.pressed(Button.R_GRIP)));
        assertTrue(states("touch:l_stick_touch").stream().anyMatch(s -> s.pressed(Button.L_STICK_TOUCH)));
        assertTrue(states("touch:r_pad_touch").stream().anyMatch(s -> s.pressed(Button.R_PAD_TOUCH)));
    }

    @Test
    void analogRangesFromWalkthrough() throws IOException {
        String summary = Fixtures.summary().replaceAll("\\s", "");
        for (String axis : new String[]{"lx", "ly", "rx", "ry"}) {
            assertTrue(summary.contains("\"" + axis + "\":[-32767,32767]"), axis);
        }
        assertTrue(summary.contains("\"rt\":[0,32767]"));
        assertEquals(1f, new ControllerState(0, 0, 32767, 0, 32767, -32767, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1).leftTriggerValue());
    }

    /** At rest this controller's sticks read up to about 5% off centre, so a dead zone is required. */
    @Test
    void restingSticksAreNearCentre() {
        for (ControllerState s : states("btn:A")) {
            assertEquals(0, s.leftStickX(), 0.08);
            assertEquals(0, s.leftStickY(), 0.08);
            assertEquals(0, s.rightStickX(), 0.08);
            assertEquals(0, s.rightStickY(), 0.08);
            assertEquals(0, s.leftTrigger());
        }
    }

    /** Integrating raw gyro Z over IMU timestamps during the 90-degree turn gives ~89 degrees. */
    @Test
    void gyroYawIntegratesToNinetyDegrees() {
        List<ControllerState> ss = states("imu:yaw90");
        double deg = 0;
        for (int i = 1; i < ss.size(); i++) {
            long dtUs = (ss.get(i).imuTimestampUs() - ss.get(i - 1).imuTimestampUs()) & 0xFFFFFFFFL;
            deg += ss.get(i).gyroZDps() * dtUs / 1e6;
        }
        assertEquals(89, Math.abs(deg), 2);
    }

    @Test
    void gyroIsQuietAtRest() {
        List<ControllerState> ss = states("imu:still");
        double mean = ss.stream().mapToDouble(ControllerState::gyroZDps).average().orElseThrow();
        assertEquals(0, mean, 0.1);
        double gravity = ss.stream().mapToDouble(s -> s.accelZ() * ControllerState.ACCEL_G_PER_LSB).average().orElseThrow();
        assertEquals(1, gravity, 0.05);
    }

    @Test
    void batteryReports() {
        long n = 0;
        for (Fixtures.Packet p : packets) {
            BatteryStatus b = Report.battery(p.data(), p.data().length);
            if (b == null) continue;
            assertTrue(b.percent() >= 0 && b.percent() <= 100);
            n++;
        }
        assertEquals(39, n);
    }

    @Test
    void lizardModeReportsAreNotState() {
        for (Fixtures.Packet p : packets) {
            if (p.id() == 0x40 || p.id() == 0x41) assertNull(Report.state(p.data(), p.data().length));
        }
    }

    /** The puck sends 0x42 with a quaternion after the IMU fields (54 bytes). */
    @Test
    void puckReportWithQuaternion() {
        byte[] ble = packets.stream().filter(p -> p.id() == Report.ID_STATE_BLE).findFirst().orElseThrow().data();
        byte[] puck = new byte[54];
        System.arraycopy(ble, 0, puck, 0, ble.length);
        puck[0] = (byte) Report.ID_STATE;
        int[] q = {32767, -1, 256, -32768};
        for (int i = 0; i < 4; i++) {
            puck[46 + i * 2] = (byte) q[i];
            puck[47 + i * 2] = (byte) (q[i] >> 8);
        }
        ControllerState a = Report.state(ble, ble.length), b = Report.state(puck, puck.length);
        assertTrue(b.hasQuaternion());
        assertEquals(32767, b.quatW());
        assertEquals(-1, b.quatX());
        assertEquals(256, b.quatY());
        assertEquals(-32768, b.quatZ());
        assertEquals(a.gyroZ(), b.gyroZ());
        assertEquals(a.imuTimestampUs(), b.imuTimestampUs());
    }

    @Test
    void timestampedReportLayout() {
        byte[] d = new byte[46];
        d[0] = (byte) Report.ID_STATE_TS;
        d[1] = 7;
        d[2] = 0x01;                     // A
        d[18] = 0x34; d[19] = 0x12;      // pad timestamp
        d[20] = (byte) 0xFF; d[21] = 0x7F; // left pad X = 32767
        d[32] = 10;                      // IMU timestamp 10 * 32 us
        d[44] = 0x00; d[45] = 0x40;      // gyro Z = 16384
        ControllerState s = Report.state(d, d.length);
        assertEquals(7, s.seq());
        assertTrue(s.pressed(Button.A));
        assertEquals(0x1234, s.padTimestamp());
        assertEquals(32767, s.leftPadX());
        assertEquals(320, s.imuTimestampUs());
        assertEquals(1000f, s.gyroZDps(), 0.01);
    }

    @Test
    void wirelessReports() {
        assertEquals(Report.Wireless.DISCONNECTED, Report.wireless(new byte[]{0x79, 1}, 2));
        assertEquals(Report.Wireless.CONNECTED, Report.wireless(new byte[]{0x46, 2}, 2));
        assertNull(Report.wireless(new byte[]{0x45, 1}, 2));
    }

    @Test
    void shortPacketsAreRejected() {
        assertNull(Report.state(new byte[]{0x45, 1, 2}, 3));
        assertNull(Report.battery(new byte[]{0x43}, 1));
    }

    @Test
    void restingSticksAreNotUse() {
        assertFalse(sticksAndTriggers(1700, -1200, 1000).inUse()); // about 5% off centre, as recorded
        assertTrue(sticksAndTriggers(0, -8000, 0).inUse());
        assertTrue(sticksAndTriggers(0, 0, 8000).inUse());
        assertTrue(sticksAndTriggers(0, Short.MIN_VALUE, 0).inUse());
        byte[] grip = new byte[46];
        grip[0] = Report.ID_STATE_BLE;
        grip[5] = 0x10; // only held by one grip
        assertTrue(Report.state(grip, 46).inUse());
    }

    private static ControllerState sticksAndTriggers(int leftX, int rightY, int rightTrigger) {
        byte[] d = new byte[46];
        d[0] = Report.ID_STATE_BLE;
        int[][] at = {{8, rightTrigger}, {10, leftX}, {16, rightY}};
        for (int[] v : at) {
            d[v[0]] = (byte) v[1];
            d[v[0] + 1] = (byte) (v[1] >> 8);
        }
        return Report.state(d, 46);
    }
}
