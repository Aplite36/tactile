//? if <26.2 {
/*package io.github.aplite36.tactile.fabric.compat;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.events.GuiEventListener;

/^* {@code ComponentPath.leafComponent()}, which the game itself has from 26.2. ^/
public final class FocusPaths {
    private FocusPaths() {
    }

    public static GuiEventListener leaf(ComponentPath path) {
        while (path instanceof ComponentPath.Path p) path = p.childPath();
        return path.component();
    }
}
*///?}
