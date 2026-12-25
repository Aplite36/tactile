package io.github.aplite36.tactile.core.device;

import org.junit.jupiter.api.Test;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

/** Byte-for-byte the same reports the Python probe sent during the hardware tests. */
class CommandsTest {
    private static String hex(OutputReport r) {
        return String.format("%02x", r.id()) + HexFormat.of().formatHex(r.body());
    }

    @Test
    void fullReportsMatchesProbe() {
        OutputReport r = Commands.fullReports();
        assertTrue(r.feature());
        assertEquals(64, 1 + r.body().length);
        assertEquals("018706090000301800" + "00".repeat(55), hex(r));
    }

    @Test
    void haptics() {
        // struct.pack("<BBHHH", 0x81, 3, 500, 1500, 4)
        assertEquals("8103f401dc050400", hex(Commands.pulse(3, 500, 1500, 4)));
        // struct.pack("<BBbHHHB", 0x83, 1, -6, 440, 200, 0, 0)
        assertEquals("8301fab801c800000000", hex(Commands.tone(1, -6, 440, 200, 0, 0)));
        // struct.pack("<BBbHHH", 0x84, 2, 0, 300, 100, 1000)
        assertEquals("840200" + "2c01" + "6400" + "e803", hex(Commands.sweep(2, 0, 300, 100, 1000)));
        // struct.pack("<BBHHbHb", 0x80, 0, 0, 1000, 0, 2000, 0)
        assertEquals("80000000e80300d00700", hex(Commands.rumble(1000, 2000)));
        assertFalse(Commands.pulse(3, 1, 1, 1).feature());
    }
}
