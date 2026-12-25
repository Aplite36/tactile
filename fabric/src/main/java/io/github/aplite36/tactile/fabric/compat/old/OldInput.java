//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import com.mojang.blaze3d.platform.Window;
import io.github.aplite36.tactile.fabric.mixin.KeyMappingAccessor;
import io.github.aplite36.tactile.fabric.mixin.KeyboardHandlerAccessor;
import io.github.aplite36.tactile.fabric.mixin.MouseHandlerAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/^* Newer input calls that 1.21.1 doesn't have. ^/
public final class OldInput {
    /^* Set while Tactile clicks as if Shift were held: 1.21.1 looks at the keyboard for that, not at the click. ^/
    public static boolean shift;

    private OldInput() {
    }

    public static void press(MouseHandlerAccessor mouse, long window, MouseButtonInfo button, int action) {
        shift = button.modifiers() != 0;
        try {
            mouse.tactile$onPress(window, button.button(), action, button.modifiers());
        } finally {
            shift = false;
        }
    }

    public static void press(KeyboardHandlerAccessor keys, long window, int action, KeyEvent key) {
        keys.tactile$keyPress(window, key.key(), key.scancode(), action, key.modifiers());
    }

    public static void type(KeyboardHandlerAccessor keys, long window, CharacterEvent typed) {
        keys.tactile$charTyped(window, typed.codepoint(), typed.modifiers());
    }

    public static double scaledX(Window w) {
        return Minecraft.getInstance().mouseHandler.xpos() * w.getGuiScaledWidth() / w.getScreenWidth();
    }

    public static double scaledY(Window w) {
        return Minecraft.getInstance().mouseHandler.ypos() * w.getGuiScaledHeight() / w.getScreenHeight();
    }

    public static KeyMapping key(String name) {
        return KeyMappingAccessor.tactile$all().get(name);
    }

    /^* Whether a group of keys is one of the game's own: groups are only names here. ^/
    public static boolean minecraftsOwn(String category) {
        return switch (category) {
            case KeyMapping.CATEGORY_MOVEMENT, KeyMapping.CATEGORY_MISC, KeyMapping.CATEGORY_MULTIPLAYER, KeyMapping.CATEGORY_GAMEPLAY,
                 KeyMapping.CATEGORY_INVENTORY, KeyMapping.CATEGORY_INTERFACE, KeyMapping.CATEGORY_CREATIVE -> true;
            default -> false;
        };
    }
}
*///?}
