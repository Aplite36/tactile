package io.github.aplite36.tactile.core.hid;

import java.util.List;

/** Lists and opens HID devices. Swapped for a fake in tests. */
public interface HidBackend {
    List<HidDeviceInfo> enumerate(int vendorId) throws HidUnavailableException;

    /** @return null if the OS refused (missing permission, device gone, held exclusively) */
    HidConnection open(String path) throws HidUnavailableException;
}
