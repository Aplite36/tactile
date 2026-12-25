//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/^* Which recipes are in view. ^/
@Mixin(StonecutterScreen.class)
public interface StonecutterScreenAccessor {
    @Accessor("displayRecipes")
    boolean tactile$displayRecipes();

    @Accessor("startIndex")
    int tactile$startIndex();
}
*///?}
