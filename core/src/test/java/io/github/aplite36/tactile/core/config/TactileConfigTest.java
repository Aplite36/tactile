package io.github.aplite36.tactile.core.config;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

class TactileConfigTest {
    private interface NumberCheck {
        void on(Object owner, Field field, String path) throws IllegalAccessException;
    }

    /** Every decimal setting, in the config and in the groups of settings inside it. */
    private static void eachNumber(Object o, String path, NumberCheck check) throws IllegalAccessException {
        for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !Modifier.isPublic(f.getModifiers())) continue;
            if (f.getType() == float.class) check.on(o, f, path + f.getName());
            else if (f.getType().isMemberClass() && !f.getType().isEnum()) eachNumber(f.get(o), path + f.getName() + ".", check);
        }
    }

    @Test
    void repairLeavesEveryNumberUsable() throws Exception {
        for (float bad : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 1e30f, -1e30f}) {
            TactileConfig c = new TactileConfig();
            eachNumber(c, "", (o, f, path) -> f.setFloat(o, bad));
            c.repair();
            eachNumber(c, "", (o, f, path) -> assertTrue(Math.abs(f.getFloat(o)) <= 2000, path + " is " + f.getFloat(o) + " after " + bad));
        }
    }

    @Test
    void anEndlessKeyNameIsDropped() {
        TactileConfig c = new TactileConfig();
        c.bindings.put(Control.A, Action.key("x".repeat(50_000)));
        c.bindings.put(Control.B, Action.key("key.some_mod.open_the_map"));
        c.repair();
        assertEquals(Action.NONE.id(), c.action(Control.A));
        assertEquals("key:key.some_mod.open_the_map", c.action(Control.B));
    }

    @Test
    void aProfileNameCanAlwaysBeSaved() {
        TactileConfig c = new TactileConfig();
        c.profile = "Bridging \uD83D and\nmore";
        c.repair();
        assertTrue(java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(c.profile), c.profile);
        assertFalse(c.profile.contains("\n"));
        c.profile = "\uD83D";
        assertEquals("Default", c.repair().profile);
        c.profile = "a" + "\uD83D\uDE00".repeat(30);
        c.repair();
        assertTrue(c.profile.length() <= 40);
        assertTrue(java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(c.profile), c.profile);
    }
}
