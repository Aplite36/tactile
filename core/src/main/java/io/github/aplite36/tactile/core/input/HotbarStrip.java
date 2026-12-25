package io.github.aplite36.tactile.core.input;

/**
 * The left trackpad as a hotbar strip: slide right for the next slot, left for the one before,
 * one slot for every {@code spacing} of the pad's width. Where the thumb lands doesn't matter,
 * only how far it slides, so it works without looking.
 */
public final class HotbarStrip {
    /** The first readings after the thumb lands wobble; they're skipped. */
    static final int LANDING_SAMPLES = 2;

    private boolean touching;
    private int landing;
    private double anchor;

    /**
     * One trackpad report. {@code x} is 0 (left edge) to 1 (right edge). Returns how many slots
     * to move: positive is right.
     */
    public int sample(boolean touched, double x, double spacing) {
        if (!touched) {
            touching = false;
            return 0;
        }
        if (!touching) {
            touching = true;
            landing = LANDING_SAMPLES;
        }
        if (landing > 0) {
            landing--;
            anchor = x;
            return 0;
        }
        int steps = 0;
        while (x - anchor >= spacing) {
            anchor += spacing;
            steps++;
        }
        while (anchor - x >= spacing) {
            anchor -= spacing;
            steps--;
        }
        return steps;
    }

    public void reset() {
        touching = false;
    }
}
