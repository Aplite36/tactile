//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import io.github.aplite36.tactile.fabric.compat.old.KeyEvent;
import io.github.aplite36.tactile.fabric.compat.old.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/^* Newer game calls that the tests make. ^/
public final class Calls {
    public record Keys(boolean forward, boolean backward, boolean left, boolean right, boolean shift) {
    }

    private Calls() {
    }

    public static Keys keys(Minecraft mc) {
        var i = mc.player.input;
        return new Keys(i.up, i.down, i.left, i.right, i.shiftKeyDown);
    }

    public static void resize(Screen screen, int width, int height) {
        screen.resize(Minecraft.getInstance(), width, height);
    }

    public static boolean keyPressed(Screen screen, KeyEvent e) {
        return screen.keyPressed(e.key(), e.scancode(), e.modifiers());
    }

    public static boolean mouseClicked(Screen screen, MouseButtonEvent e, boolean doubleClick) {
        return screen.mouseClicked(e.x(), e.y(), e.button());
    }

    public static boolean mouseReleased(Screen screen, MouseButtonEvent e) {
        return screen.mouseReleased(e.x(), e.y(), e.button());
    }

    public static boolean mouseDragged(Screen screen, MouseButtonEvent e, double dx, double dy) {
        return screen.mouseDragged(e.x(), e.y(), e.button(), dx, dy);
    }
}
*///?}
