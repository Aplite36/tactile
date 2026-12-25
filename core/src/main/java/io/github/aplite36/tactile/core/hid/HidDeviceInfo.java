package io.github.aplite36.tactile.core.hid;

/** One HID interface (or, on macOS, one top-level collection) as the OS lists it. */
public record HidDeviceInfo(String path, int vendorId, int productId, int interfaceNumber,
                            int usagePage, int usage, String product) {
}
