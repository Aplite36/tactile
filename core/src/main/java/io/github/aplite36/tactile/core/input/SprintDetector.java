package io.github.aplite36.tactile.core.input;

/**
 * Double-flick sprint: push the stick fully forward, let it come back, and push it fully
 * forward again within the window. Sprint then holds until the stick drops below half.
 */
public final class SprintDetector {
    static final float FULL = 0.9f;
    static final float RELEASED = 0.4f;
    static final float KEEP = 0.5f;

    private boolean wasFull;
    private long lastFlickMs = Long.MIN_VALUE / 2;
    private boolean sprinting;

    /**
     * @param forward shaped forward amount, -1..1
     * @return whether sprint should be held this tick
     */
    public boolean update(float forward, long nowMs, int windowMs) {
        boolean full = forward >= FULL;
        if (full && !wasFull) {
            if (nowMs - lastFlickMs <= windowMs) sprinting = true;
            lastFlickMs = nowMs;
        }
        if (forward < RELEASED) wasFull = false;
        else if (full) wasFull = true;
        if (forward < KEEP) sprinting = false;
        return sprinting;
    }

    public void reset() {
        wasFull = false;
        sprinting = false;
        lastFlickMs = Long.MIN_VALUE / 2;
    }
}
