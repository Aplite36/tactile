package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.OutputReport;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BuiltinEffectTest {
    @Test
    void readsReportHexAndRepeat() {
        // bt_danger from effects.json
        BuiltinEffect e = BuiltinEffect.fromHex("bt_danger", Map.of(
                "left", "83 00 f8 dc 00 46 00 00 00 00",
                "both", "83 02 f8 dc 00 46 00 00 00 00",
                "right", "83 01 f8 dc 00 46 00 00 00 00",
                "grips", "83 05 f8 dc 00 46 00 00 00 00"), 3, 200);
        assertEquals("bt_danger", e.id());
        assertEquals(3, e.times());
        assertEquals(200, e.gapMs());
        OutputReport r = e.report(BuiltinEffect.Side.GRIPS);
        assertEquals(0x83, r.id());
        assertFalse(r.feature());
        assertArrayEquals(new byte[] {0x05, (byte) 0xf8, (byte) 0xdc, 0x00, 0x46, 0, 0, 0, 0}, r.body());
        assertEquals(0x01, e.report(BuiltinEffect.Side.RIGHT).body()[0]);
    }

    @Test
    void missingSidesAndOddHex() {
        BuiltinEffect tick = BuiltinEffect.fromHex("menu_tick", Map.of("both", "8202 01fa"), 1, 0);
        assertArrayEquals(new byte[] {0x02, 0x01, (byte) 0xfa}, tick.report(BuiltinEffect.Side.BOTH).body());
        assertEquals(0x82, tick.report(BuiltinEffect.Side.BOTH).id());
        assertNull(tick.report(BuiltinEffect.Side.LEFT));
        assertFalse(tick.has(BuiltinEffect.Side.GRIPS));
        assertEquals(1, BuiltinEffect.fromHex("x", Map.of(), 0, -5).times());
        assertThrows(IllegalArgumentException.class, () -> BuiltinEffect.fromHex("x", Map.of("both", "123"), 1, 0));
    }

    @Test
    void pulseReportSwapsLeftAndRight() {
        assertEquals(0, BuiltinEffect.sideByte(0x83, BuiltinEffect.Side.LEFT));
        assertEquals(1, BuiltinEffect.sideByte(0x83, BuiltinEffect.Side.RIGHT));
        assertEquals(1, BuiltinEffect.sideByte(0x81, BuiltinEffect.Side.LEFT));
        assertEquals(0, BuiltinEffect.sideByte(0x81, BuiltinEffect.Side.RIGHT));
        assertEquals(2, BuiltinEffect.sideByte(0x81, BuiltinEffect.Side.BOTH));
        assertEquals(5, BuiltinEffect.sideByte(0x82, BuiltinEffect.Side.GRIPS));
    }
}
