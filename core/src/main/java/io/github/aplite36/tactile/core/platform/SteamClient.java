package io.github.aplite36.tactile.core.platform;

import java.util.Locale;

/** Whether Steam is running. It reads the controller too, and then a press does two things. */
public final class SteamClient {
    private SteamClient() {
    }

    /** Looks through the running programs, which can take a while: not for the game's own thread. */
    public static boolean running() {
        String os = System.getProperty("os.name", "");
        try {
            return ProcessHandle.allProcesses().anyMatch(p -> p.info().command().filter(c -> isClient(os, c)).isPresent());
        } catch (RuntimeException e) {
            return false; // not allowed to look
        }
    }

    /** The client's own program only, not its helpers and services, SteamCMD, or a game that Steam installed. */
    static boolean isClient(String os, String command) {
        String system = os.toLowerCase(Locale.ROOT);
        String name = command.substring(Math.max(command.lastIndexOf('/'), command.lastIndexOf('\\')) + 1);
        if (system.contains("mac")) return name.equals("steam_osx");
        if (system.contains("win")) return name.equalsIgnoreCase("steam.exe");
        return name.equals("steam");
    }
}
