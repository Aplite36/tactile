//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/^* The variants of one recipe. ^/
@Mixin(OverlayRecipeComponent.class)
public interface OverlayRecipeAccessor {
    @Accessor("recipeButtons")
    List<AbstractWidget> tactile$buttons();
}
*///?}
