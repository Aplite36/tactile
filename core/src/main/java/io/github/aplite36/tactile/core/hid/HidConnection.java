package io.github.aplite36.tactile.core.hid;

import io.github.aplite36.tactile.core.device.OutputReport;

/** An open HID device. Reads come from one thread; sends may come from another. */
public interface HidConnection extends AutoCloseable {
    /**
     * Waits up to {@code timeoutMs} for one report and copies it, report ID first, into {@code buf}.
     *
     * @return bytes read, 0 on timeout, or -1 if the device has gone
     */
    int read(byte[] buf, int timeoutMs);

    /** @return false if the device rejected the report or has gone */
    boolean send(OutputReport report);

    @Override
    void close();
}
