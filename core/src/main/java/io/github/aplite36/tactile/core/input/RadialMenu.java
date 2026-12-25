package io.github.aplite36.tactile.core.input;

/** Which slice of the radial menu a thumb or stick points at. */
public final class RadialMenu {
    public static final int SLICES = 8;
    /** Distance from the centre (0..1 of the pad's half width) below which nothing is chosen. */
    public static final double CENTRE = 0.3;

    private RadialMenu() {
    }

    /**
     * The slice for a point, x right and y up, both -1..1 from the centre; -1 for the centre. Slice
     * 0 is at the top and they go round clockwise.
     */
    public static int slice(double x, double y) {
        if (Math.hypot(x, y) < CENTRE) return -1;
        double deg = Math.toDegrees(Math.atan2(x, y));
        if (deg < 0) deg += 360;
        double width = 360.0 / SLICES;
        return (int) Math.floor((deg + width / 2) / width) % SLICES;
    }
}
