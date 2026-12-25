package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.input.Action;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Names for action ids, and the key bindings a button can be set to. */
final class Actions {
    /**
     * Key bindings Tactile already does better itself (moving, jumping, attacking...), or that the
     * sticks cover. Left out of the list so there's one clear choice for each.
     */
    private static final Set<String> COVERED = Set.of(
            "key.forward", "key.back", "key.left", "key.right", "key.jump", "key.sneak", "key.sprint",
            "key.attack", "key.use", "key.pickItem", "key.drop", "key.swapOffhand", "key.inventory",
            "key.chat", "key.playerlist", "key.togglePerspective");

    /** Tactile's own actions, in the order left and right step through them. */
    static final List<String> BUILTINS;

    static {
        List<String> ids = new ArrayList<>();
        for (Action a : Action.values()) {
            boolean parked = a == Action.GYRO_TOGGLE || a == Action.GYRO_HOLD;
            if (!parked || Parked.on) ids.add(a.id());
        }
        BUILTINS = List.copyOf(ids);
    }

    private Actions() {
    }

    static Component name(String id) {
        if (Action.isKey(id)) {
            String key = Action.keyName(id);
            KeyMapping k = KeyMapping.get(key);
            return k != null ? Component.translatable(key)
                    : Component.translatable("tactile_controller.action.missing_key", key);
        }
        Action a = Action.builtin(id);
        return Component.translatable("tactile_controller.action." + (a == null ? "none" : a.name().toLowerCase(Locale.ROOT)));
    }

    /** Every key binding a button can press, Minecraft's and mods', grouped by category in the game's order. */
    static Map<KeyMapping.Category, List<KeyMapping>> keyBindings() {
        KeyMapping[] all = Minecraft.getInstance().options.keyMappings.clone();
        java.util.Arrays.sort(all);
        Map<KeyMapping.Category, List<KeyMapping>> out = new LinkedHashMap<>();
        for (KeyMapping k : all) {
            if (COVERED.contains(k.getName())) continue;
            out.computeIfAbsent(k.getCategory(), c -> new ArrayList<>()).add(k);
        }
        return out;
    }
}
