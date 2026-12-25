package io.github.aplite36.tactile.core.hid;

/** The native HID library couldn't be loaded on this system. */
public final class HidUnavailableException extends Exception {
    public HidUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
