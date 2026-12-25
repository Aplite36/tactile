package io.github.aplite36.tactile.core.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProfileCodeTest {
    @Test
    void roundTripsAndSurvivesChatLineBreaks() {
        String json = "{\"camera\":{\"yawSpeed\":300.0},\"name\":\"Bridging ✓\"}";
        String code = ProfileCode.encode(json);
        assertTrue(code.startsWith("TACTILE1:"));
        assertFalse(code.contains(" "));
        assertEquals(json, ProfileCode.decode(code));
        String mangled = "here you go: " + code.substring(0, 12) + "\n " + code.substring(12) + "  ";
        assertEquals(json, ProfileCode.decode(mangled));
    }

    @Test
    void wordsAfterACodeAreIgnored() {
        String json = "{\"profile\":\"Bridging\"}";
        String code = ProfileCode.encode(json);
        for (String after : new String[]{" enjoy!", ". Have fun", " a", " ab", " abc", "\nabcd"}) {
            assertEquals(json, ProfileCode.decode(code + after), after);
        }
        assertNull(ProfileCode.decode(code.substring(0, code.length() - 8)), "half a code");
    }

    @Test
    void rubbishIsRefused() {
        assertNull(ProfileCode.decode("hello"));
        assertNull(ProfileCode.decode("TACTILE1:!!!"));
        assertNull(ProfileCode.decode("TACTILE1:AAAA"));
        assertNull(ProfileCode.decode(null));
    }

    @Test
    void namesBecomeSafeFileNames() {
        assertEquals("My profile", ProfileCode.fileName("My profile"));
        assertEquals("etcpasswd", ProfileCode.fileName("../../etc/passwd"));
        assertEquals("Profile", ProfileCode.fileName("///"));
    }
}
