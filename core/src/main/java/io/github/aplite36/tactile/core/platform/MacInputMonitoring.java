package io.github.aplite36.tactile.core.platform;

import com.sun.jna.Library;
import com.sun.jna.Native;

import java.util.Locale;

/**
 * macOS only lets an app open a HID device with a keyboard collection (the controller has one)
 * if the user granted it Input Monitoring. Minecraft's Java process inherits the permission of
 * whatever launched it: the launcher, or Terminal when started from a script.
 */
public final class MacInputMonitoring {
    public enum Access { GRANTED, DENIED, NOT_ASKED, NOT_APPLICABLE }

    private static final int LISTEN_EVENT = 1; // kIOHIDRequestTypeListenEvent

    private interface IOKit extends Library {
        int IOHIDCheckAccess(int requestType);

        boolean IOHIDRequestAccess(int requestType);
    }

    private static IOKit iokit;

    private MacInputMonitoring() {
    }

    public static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    }

    public static Access check() {
        if (!isMac()) return Access.NOT_APPLICABLE;
        try {
            return switch (lib().IOHIDCheckAccess(LISTEN_EVENT)) {
                case 0 -> Access.GRANTED;
                case 1 -> Access.DENIED;
                default -> Access.NOT_ASKED;
            };
        } catch (Throwable t) {
            return Access.NOT_APPLICABLE;
        }
    }

    /**
     * Shows the system prompt if the user hasn't been asked yet. Once they've answered, macOS
     * won't ask again, and they have to change it in System Settings.
     */
    public static void request() {
        if (!isMac()) return;
        try {
            lib().IOHIDRequestAccess(LISTEN_EVENT);
        } catch (Throwable ignored) {
        }
    }

    /** Opens System Settings at Privacy & Security, Input Monitoring. */
    public static void openSettings() {
        if (!isMac()) return;
        try {
            new ProcessBuilder("open",
                    "x-apple.systempreferences:com.apple.preference.security?Privacy_ListenEvent").start();
        } catch (Exception ignored) {
        }
    }

    private static synchronized IOKit lib() {
        if (iokit == null) iokit = Native.load("IOKit", IOKit.class);
        return iokit;
    }
}
