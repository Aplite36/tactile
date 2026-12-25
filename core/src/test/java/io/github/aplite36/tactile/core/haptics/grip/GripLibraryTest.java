package io.github.aplite36.tactile.core.haptics.grip;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** effects.json can be the player's own, so anything in it may be missing or wrong. */
class GripLibraryTest {
    private static GripLibrary.Effect effect(String id, String kind) {
        GripLibrary.Effect e = new GripLibrary.Effect();
        e.id = id;
        e.kind = kind;
        e.soundEvent = "sound".equals(kind) ? "entity.player.hurt" : null;
        return e;
    }

    @Test
    void anEffectThatCantPlayIsLeftOutAndSaid() {
        GripLibrary lib = new GripLibrary();
        GripLibrary.Effect good = effect("good", "sound"), silent = effect("silent", "sound"), odd = effect("odd", "sound"),
                hex = effect("hex", "builtin"), kind = effect("kind", "sounds");
        silent.soundEvent = null;
        odd.soundEvent = "Entity Player Hurt";
        hex.reportHex = Map.of("both", "82 zz");
        lib.effects = Arrays.asList(good, null, silent, odd, hex, kind);
        lib.index();
        assertSame(good, lib.get("good"));
        for (String id : List.of("silent", "odd", "hex", "kind")) assertNull(lib.get(id), id);
        assertEquals(5, lib.problems().size(), lib.problems().toString());
    }

    @Test
    void blocksLeftEmptyGetTheirUsualValues() {
        GripLibrary lib = new GripLibrary();
        GripLibrary.Effect e = effect("good", "sound");
        e.category = e.priority = null;
        e.settings = e.haptify = null;
        e.reportHex = null;
        e.repeat = null;
        lib.haptifyDefaults = lib.mixing = null;
        lib.settingsScreen = null;
        lib.effects = Arrays.asList(e);
        lib.index();
        assertEquals("", lib.get("good").category);
        assertEquals("normal", lib.get("good").priority);
        assertEquals(1, lib.get("good").repeat.times);
        assertTrue(lib.haptifyFor(e).isEmpty() && lib.groups().isEmpty() && e.settings.isEmpty() && e.reportHex.isEmpty());
        lib.effects = null;
        assertTrue(lib.index().problems().isEmpty());
    }
}
