package io.github.aplite36.tactile.core.diagram;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.input.Control;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tactile's drawing of the controller, front and back: where each part is, for hit-testing and for
 * placing the lit overlays. Read from {@code tactile_controller/diagram/controller.txt}. Each part's click area is the solid
 * part of its lit overlay, so clicks match the drawing. Units are art units.
 */
public final class ControllerDiagram {
    public enum Kind { BUTTON, TRIGGER, STICK, PAD, GRIP }

    public enum View { FRONT, BACK }

    public record Bounds(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public double centerX() { return x + w / 2.0; }
        public double centerY() { return y + h / 2.0; }

        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < right() && py < bottom();
        }
    }

    /**
     * @param control the bindable control, or null for parts that only show state (grips)
     * @param button  the bit that lights it, or null when it lights from analog input
     * @param bounds  the click area's bounds
     * @param lit     where the lit overlay texture is drawn
     */
    public record Part(String id, Kind kind, Control control, Button button, View view, Bounds bounds, Bounds lit,
                       boolean[] mask) {
        /** Whether a point (art units, in this part's view) is on the part. */
        public boolean contains(double px, double py) {
            if (!bounds.contains(px, py)) return false;
            int cx = (int) ((px - bounds.x()) * MASK_CELLS), cy = (int) ((py - bounds.y()) * MASK_CELLS);
            return mask[cy * bounds.w() * MASK_CELLS + cx];
        }
    }

    public record Stick(double cx, double cy) {
    }

    /** Click-area cells per art unit, as in controller.txt. */
    public static final int MASK_CELLS = 2;

    private static final Map<View, int[]> SIZES = new EnumMap<>(View.class);
    private static final Map<String, Stick> STICKS = new java.util.HashMap<>();
    public static final List<Part> PARTS;
    /** The stick cap texture's size, in art units. */
    public static final int CAP_SIZE;
    /** How far the stick cap moves from centre at full tilt, in art units. */
    public static final double STICK_TRAVEL;

    static {
        List<Part> parts = new ArrayList<>();
        double[] cap = new double[2];
        load(parts, cap);
        PARTS = List.copyOf(parts);
        CAP_SIZE = (int) cap[0];
        STICK_TRAVEL = cap[1];
    }

    private ControllerDiagram() {
    }

    public static int width(View v) {
        return SIZES.get(v)[0];
    }

    public static int height(View v) {
        return SIZES.get(v)[1];
    }

    public static Stick stick(String id) {
        return STICKS.get(id);
    }

    /** How lit a part is right now, 0..1. Analog parts light partly. */
    public static float activity(Part p, ControllerState s) {
        return switch (p.id()) {
            case "lt" -> s.leftTriggerValue();
            case "rt" -> s.rightTriggerValue();
            case "lstick" -> s.pressed(Button.L3) ? 1 : 0;
            case "rstick" -> s.pressed(Button.R3) ? 1 : 0;
            case "lpad" -> s.pressed(Button.L_PAD_CLICK) ? 1 : s.pressed(Button.L_PAD_TOUCH) ? 0.5f : 0;
            case "rpad" -> s.pressed(Button.R_PAD_CLICK) ? 1 : s.pressed(Button.R_PAD_TOUCH) ? 0.5f : 0;
            default -> p.button() != null && s.pressed(p.button()) ? 1 : 0;
        };
    }

    /** The bindable part at a point (art units) in a view, or null. */
    public static Part partAt(View view, double x, double y) {
        for (Part p : PARTS) {
            if (p.view() == view && p.control() != null && p.contains(x, y)) return p;
        }
        return null;
    }

    /** The part a control lives on. */
    public static Part byControl(Control c) {
        for (Part p : PARTS) if (p.control() == c) return p;
        return null;
    }

    public static Part byId(String id) {
        for (Part p : PARTS) if (p.id().equals(id)) return p;
        return null;
    }

    private static void load(List<Part> parts, double[] cap) {
        try (InputStream in = ControllerDiagram.class.getResourceAsStream("/tactile_controller/diagram/controller.txt")) {
            if (in == null) throw new IllegalStateException("tactile_controller/diagram/controller.txt is missing");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                int hash = line.indexOf('#');
                if (hash >= 0) line = line.substring(0, hash);
                String[] f = line.trim().split("\\s+");
                if (f.length == 0 || f[0].isEmpty()) continue;
                switch (f[0]) {
                    case "view" -> SIZES.put(View.valueOf(f[1].toUpperCase(java.util.Locale.ROOT)),
                            new int[]{Integer.parseInt(f[2]), Integer.parseInt(f[3])});
                    case "cap" -> {
                        cap[0] = Double.parseDouble(f[1]);
                        cap[1] = Double.parseDouble(f[2]);
                    }
                    case "stick" -> STICKS.put(f[1], new Stick(Double.parseDouble(f[2]), Double.parseDouble(f[3])));
                    case "part" -> {
                        Bounds b = new Bounds(i(f[6]), i(f[7]), i(f[8]), i(f[9]));
                        Bounds lit = new Bounds(i(f[10]), i(f[11]), i(f[12]), i(f[13]));
                        parts.add(new Part(f[1], Kind.valueOf(f[2]),
                                f[3].equals("-") ? null : Control.valueOf(f[3]),
                                f[4].equals("-") ? null : Button.valueOf(f[4]),
                                View.valueOf(f[5].toUpperCase(java.util.Locale.ROOT)), b, lit,
                                decode(f[14], b.w() * MASK_CELLS * b.h() * MASK_CELLS)));
                    }
                    default -> throw new IllegalStateException("unknown line: " + line);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int i(String s) {
        return Integer.parseInt(s);
    }

    /** Run lengths, starting with a run of empty cells, into a flat grid. */
    private static boolean[] decode(String runs, int size) {
        boolean[] out = new boolean[size];
        int at = 0;
        boolean on = false;
        for (String run : runs.split(",")) {
            int n = Integer.parseInt(run);
            if (on) java.util.Arrays.fill(out, at, at + n, true);
            at += n;
            on = !on;
        }
        if (at != size) throw new IllegalStateException("mask has " + at + " cells, expected " + size);
        return out;
    }
}
