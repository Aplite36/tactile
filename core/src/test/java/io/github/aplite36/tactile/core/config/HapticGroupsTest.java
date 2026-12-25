package io.github.aplite36.tactile.core.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HapticGroupsTest {
    @org.junit.jupiter.api.BeforeEach
    void withParkedFeatures() {
        io.github.aplite36.tactile.core.config.Parked.on = true;
    }

    @org.junit.jupiter.api.AfterEach
    void parkAgain() {
        io.github.aplite36.tactile.core.config.Parked.on = false;
    }

    private static final List<String> GROUPS = List.of("Combat", "Mining", "Movement", "Body", "World", "Ambience",
            "Rewards", "Music", "Accessibility cues", "Items and blocks", "Creatures", "Menus", "Trackpad");

    @Test
    void startsLight() {
        TactileConfig.Haptics h = new TactileConfig().haptics;
        for (String g : List.of("Combat", "Body", "World", "Rewards", "Menus", "Trackpad")) assertEquals(0, h.groupDb(g), g);
        for (String g : List.of("Mining", "Movement", "Items and blocks", "Creatures", "Music", "Ambience")) {
            assertTrue(Float.isNaN(h.groupDb(g)), g);
        }
        assertFalse(h.soundCues);
        assertEquals(TactileConfig.HapticAmount.LIGHT, h.amount(GROUPS));
    }

    @Test
    void fullTurnsEverythingOnAndLightGoesBack() {
        TactileConfig.Haptics h = new TactileConfig().haptics;
        h.group("Mining").set(TactileConfig.Haptics.Level.SOFT);
        h.setFull(GROUPS, true);
        assertEquals(TactileConfig.HapticAmount.FULL, h.amount(GROUPS));
        assertEquals(-8, h.groupDb("Mining"));
        h.setFull(GROUPS, false);
        assertTrue(Float.isNaN(h.groupDb("Mining")));
        assertEquals(0, h.groupDb("Combat"));
    }

    @Test
    void levelsSetTheStrengthAndSurviveSwitchingOff() {
        TactileConfig c = new TactileConfig();
        TactileConfig.Haptics.Group g = c.haptics.group("Combat");
        assertEquals(TactileConfig.Haptics.Level.NORMAL, g.level());
        g.set(TactileConfig.Haptics.Level.STRONG);
        assertEquals(5, c.haptics.groupDb("Combat"));
        assertEquals(TactileConfig.HapticAmount.LIGHT, c.haptics.amount(GROUPS), "strength isn't part of how much to feel");
        c.haptics.setAmount(GROUPS, TactileConfig.HapticAmount.OFF);
        c.haptics.setAmount(GROUPS, TactileConfig.HapticAmount.FULL);
        assertEquals(TactileConfig.Haptics.Level.STRONG, g.level());
        g.set(TactileConfig.Haptics.Level.OFF);
        assertTrue(Float.isNaN(c.haptics.groupDb("Combat")));
        // An in-between strength from an older version settles on the nearest level.
        c.haptics.group("World").db = -9.5f;
        c.haptics.group("Body").db = 1;
        c.repair();
        assertEquals(-8, c.haptics.groupDb("World"));
        assertEquals(0, c.haptics.groupDb("Body"));
    }

    @Test
    void offSilencesEverythingAndKeepsWhatWasPicked() {
        TactileConfig.Haptics h = new TactileConfig().haptics;
        h.group("Mining").on = true;
        assertEquals(TactileConfig.HapticAmount.CUSTOM, h.amount(GROUPS));
        h.setAmount(GROUPS, TactileConfig.HapticAmount.OFF);
        assertEquals(TactileConfig.HapticAmount.OFF, h.amount(GROUPS));
        assertEquals(TactileConfig.HapticAmount.CUSTOM, h.pickedAmount(GROUPS));
        for (String g : GROUPS) assertTrue(Float.isNaN(h.groupDb(g)), g);
        h.setAmount(GROUPS, TactileConfig.HapticAmount.CUSTOM);
        assertEquals(0, h.groupDb("Mining"));
        assertTrue(Float.isNaN(h.groupDb("Movement")));
    }
}
