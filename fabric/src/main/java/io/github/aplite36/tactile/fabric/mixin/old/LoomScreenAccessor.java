//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.screens.inventory.LoomScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/^* Which patterns are in view. ^/
@Mixin(LoomScreen.class)
public interface LoomScreenAccessor {
    @Accessor("displayPatterns")
    boolean tactile$displayPatterns();

    @Accessor("startRow")
    int tactile$startRow();
}
*///?}
