package io.github.aplite36.tactile.core.config;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What repair() makes of values no menu would write. */
class RepairTest {
    /** Sets every number in the settings, sections included, or checks that each one is usable. */
    private static void numbers(Object section, Float set) throws IllegalAccessException {
        for (Field f : section.getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (f.getType() == float.class) {
                if (set != null) f.setFloat(section, set);
                else assertTrue(Math.abs(f.getFloat(section)) <= 2000, f + " is " + f.getFloat(section));
            } else if (f.get(section) != null && f.getType().getName().startsWith(TactileConfig.class.getName() + "$")
                    && !f.getType().isEnum()) {
                numbers(f.get(section), set);
            }
        }
    }

    @Test
    void everyNumberEndsUpUsable() throws IllegalAccessException {
        for (float bad : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 1e30f, -1e30f}) {
            TactileConfig c = new TactileConfig();
            numbers(c, bad);
            numbers(c.repair(), null);
        }
    }

    @Test
    void profileNamesCanBeShownAndTyped() {
        for (String[] t : new String[][]{{"  PvP \n", "PvP"}, {"\u00a7k\u202eodd\u0000", "kodd"}, {"a\ud83d", "a"}, {"\u00a7", "Default"},
                {null, "Default"}, {"n".repeat(5000), "n".repeat(40)}, {"n".repeat(39) + "\ud83d\ude00", "n".repeat(39)}}) {
            TactileConfig c = new TactileConfig();
            c.profile = t[0];
            assertEquals(t[1], c.repair().profile);
        }
    }
}
