package io.github.aplite36.tactile.fabric.loader.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Key bindings the controller is holding. NeoForge lets a binding need Ctrl, Shift or Alt as well, and
 * reports it as up while that key isn't down. Many NeoForge mods also only look at their bindings when
 * a key event arrives. A button bound to such a key has to do both.
 */
public final class HeldKeys {
    private static final Set<KeyMapping> held = Collections.newSetFromMap(new IdentityHashMap<>());
    private static KeyModifier modifier = KeyModifier.NONE;

    private HeldKeys() {
    }

    static void set(KeyMapping key, boolean down) {
        if (down) held.add(key);
        else held.remove(key);
        InputConstants.Key code = key.getKey();
        if (code.getType() == InputConstants.Type.MOUSE) return;
        int action = down ? InputConstants.PRESS : InputConstants.RELEASE;
        modifier = key.getKeyModifier();
        try {
            //? if >=1.21.9 {
            NeoForge.EVENT_BUS.post(new InputEvent.Key(new net.minecraft.client.input.KeyEvent(code.getValue(), 0, 0), action));
            //?} else
            /*NeoForge.EVENT_BUS.post(new InputEvent.Key(code.getValue(), 0, action, 0));*/
        } finally {
            modifier = KeyModifier.NONE;
        }
    }

    public static boolean holds(KeyMapping key) {
        return held.contains(key);
    }

    /** Whether this is the Ctrl, Shift or Alt key of the binding whose key event is going out right now. */
    public static boolean pressesModifier(int code) {
        return modifier.matches(InputConstants.Type.KEYSYM.getOrCreate(code));
    }
}
