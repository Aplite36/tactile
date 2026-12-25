package io.github.aplite36.tactile.core.device;

/**
 * Report {@code 0x44}: how the controller's grip audio buffer is doing. For logging and a debug
 * readout only; the stream's clock must not be trimmed from it.
 *
 * @param flags byte 2 of the report
 */
public record StreamFeedback(int flags) {
    public static final int OVERRUN = 0x01;
    public static final int STOPPED = 0x02;
    public static final int NEEDS_MORE = 0x04;
    public static final int HAS_ENOUGH = 0x08;
    public static final int CONFIG_ACCEPTED = 0x20;

    public boolean overrun() {
        return (flags & OVERRUN) != 0;
    }

    public boolean stopped() {
        return (flags & STOPPED) != 0;
    }

    public boolean needsMore() {
        return (flags & NEEDS_MORE) != 0;
    }

    public boolean hasEnough() {
        return (flags & HAS_ENOUGH) != 0;
    }

    public boolean configAccepted() {
        return (flags & CONFIG_ACCEPTED) != 0;
    }

    /** Short words for the flags that are set, like "needs more, config accepted", or "none". */
    public String describe() {
        StringBuilder b = new StringBuilder();
        if (overrun()) b.append(", overrun");
        if (stopped()) b.append(", stopped");
        if (needsMore()) b.append(", needs more");
        if (hasEnough()) b.append(", has enough");
        if (configAccepted()) b.append(", config accepted");
        int other = flags & ~(OVERRUN | STOPPED | NEEDS_MORE | HAS_ENOUGH | CONFIG_ACCEPTED);
        if (other != 0) b.append(", other 0x").append(Integer.toHexString(other));
        return b.length() == 0 ? "none" : b.substring(2);
    }
}
