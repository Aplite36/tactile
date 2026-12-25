package io.github.aplite36.tactile.core.haptics.grip;

import io.github.aplite36.tactile.core.device.OutputReport;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * One of the controller's own haptics (menu tick, trackpad clicks, Bluetooth fallbacks): one
 * output report per side, sent {@code times} times, {@code gapMs} apart. Send it through
 * {@code ControllerService.send}, the ordinary output queue, not the grip stream.
 *
 * <p>The bytes come from {@code report_hex} in effects.json, which already holds the right
 * side byte for each side. Mind the quirk if you ever build or re-side one yourself: the side
 * byte is 0 = left, 1 = right, 2 = both, 5 = grips, except in the {@code 0x81} pulse report,
 * which numbers them the other way (0 = right, 1 = left). {@link #sideByte} knows this.
 */
public final class BuiltinEffect {
    /** Which pads or grips play it. */
    public enum Side {
        LEFT, RIGHT, BOTH, GRIPS;

        /** The key used in {@code report_hex}. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** The pulse report, whose side numbers are swapped. */
    public static final int PULSE_REPORT = 0x81;

    private final String id;
    private final Map<Side, byte[]> reports;
    private final int times;
    private final int gapMs;

    private BuiltinEffect(String id, Map<Side, byte[]> reports, int times, int gapMs) {
        this.id = id;
        this.reports = reports;
        this.times = Math.max(1, times);
        this.gapMs = Math.max(0, gapMs);
    }

    /**
     * From an effect's {@code report_hex} (side key to hex bytes, report ID first) and its
     * {@code repeat} block. Sides that are missing or empty are left out.
     */
    public static BuiltinEffect fromHex(String id, Map<String, String> reportHex, int times, int gapMs) {
        Map<Side, byte[]> m = new EnumMap<>(Side.class);
        for (Side s : Side.values()) {
            String hex = reportHex.get(s.key());
            if (hex == null || hex.isBlank()) continue;
            m.put(s, parseHex(hex));
        }
        return new BuiltinEffect(id, m, times, gapMs);
    }

    public String id() {
        return id;
    }

    /** How many times to send it. At least 1. */
    public int times() {
        return times;
    }

    /** Time between sends, in ms. */
    public int gapMs() {
        return gapMs;
    }

    public boolean has(Side side) {
        return reports.containsKey(side);
    }

    /** The report for a side, or null if the effect has none for it. */
    public OutputReport report(Side side) {
        byte[] b = reports.get(side);
        if (b == null || b.length == 0) return null;
        byte[] body = new byte[b.length - 1];
        System.arraycopy(b, 1, body, 0, body.length);
        return new OutputReport(b[0] & 0xFF, body, false);
    }

    /** The side byte a report takes for a side, with the {@code 0x81} swap. */
    public static int sideByte(int reportId, Side side) {
        return switch (side) {
            case LEFT -> reportId == PULSE_REPORT ? 1 : 0;
            case RIGHT -> reportId == PULSE_REPORT ? 0 : 1;
            case BOTH -> 2;
            case GRIPS -> 5;
        };
    }

    /** {@code "83 05 00 a0"} (spaces optional) to bytes. */
    static byte[] parseHex(String hex) {
        String s = hex.replaceAll("\\s+", "");
        if (s.length() % 2 != 0) throw new IllegalArgumentException("odd hex: " + hex);
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }
}
