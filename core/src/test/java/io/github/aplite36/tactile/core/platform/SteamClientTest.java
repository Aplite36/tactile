package io.github.aplite36.tactile.core.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteamClientTest {
    @Test
    void onlyTheClientItselfCounts() {
        String mac = "Mac OS X", win = "Windows 11", linux = "Linux";
        assertTrue(SteamClient.isClient(mac, "/Applications/Steam.app/Contents/MacOS/steam_osx"));
        assertTrue(SteamClient.isClient(mac, "/Users/me/Library/Application Support/Steam/Steam.AppBundle/Steam/Contents/MacOS/steam_osx"));
        assertTrue(SteamClient.isClient(win, "C:\\Program Files (x86)\\Steam\\steam.exe"));
        assertTrue(SteamClient.isClient(win, "D:\\Games\\Steam\\Steam.exe"));
        assertTrue(SteamClient.isClient(linux, "/home/me/.local/share/Steam/ubuntu12_32/steam"));

        String macSteam = "/Users/me/Library/Application Support/Steam/";
        for (String other : new String[]{
                macSteam + "Steam.AppBundle/Steam/Contents/MacOS/Frameworks/Steam Helper.app/Contents/MacOS/Steam Helper",
                macSteam + "Steam.AppBundle/Steam/Contents/MacOS/ipcserver",
                macSteam + "steamapps/common/Some Game/Some Game.app/Contents/MacOS/Some Game",
                "/Applications/Steam Link.app/Contents/MacOS/Steam Link"}) {
            assertFalse(SteamClient.isClient(mac, other), other);
        }
        for (String other : new String[]{
                "C:\\Program Files (x86)\\Common Files\\Steam\\steamservice.exe", // runs with Steam closed
                "C:\\Program Files (x86)\\Steam\\bin\\cef\\cef.win7x64\\steamwebhelper.exe",
                "C:\\Program Files (x86)\\Steam\\steamapps\\common\\Some Game\\game.exe",
                "C:\\steamcmd\\steamcmd.exe"}) {
            assertFalse(SteamClient.isClient(win, other), other);
        }
        for (String other : new String[]{
                "/home/me/.local/share/Steam/ubuntu12_64/steamwebhelper",
                "/home/me/.local/share/Steam/linux32/steamcmd",
                "/home/me/.local/share/Steam/steamapps/common/Some Game/game",
                "/usr/bin/bash"}) {
            assertFalse(SteamClient.isClient(linux, other), other);
        }
    }

    /** A real program with Steam's name, found the way the game finds it. */
    @Test
    @EnabledOnOs(OS.LINUX)
    void findsARunningOne(@TempDir Path dir) throws Exception {
        boolean before = SteamClient.running();
        Path fake = Files.copy(Path.of("/bin/bash"), dir.resolve("steam"));
        fake.toFile().setExecutable(true);
        Process p = new ProcessBuilder(fake.toString(), "-c", "read").start();
        try {
            assertTrue(SteamClient.running());
        } finally {
            p.destroyForcibly().waitFor();
        }
        assertEquals(before, SteamClient.running());
    }
}
