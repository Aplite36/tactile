//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/^* The recipes on the open page, and its arrows. ^/
@Mixin(RecipeBookPage.class)
public interface RecipeBookPageAccessor {
    @Accessor("buttons")
    List<RecipeButton> tactile$buttons();

    @Accessor("overlay")
    OverlayRecipeComponent tactile$overlay();

    @Accessor("forwardButton")
    ImageButton tactile$forwardButton();

    @Accessor("backButton")
    ImageButton tactile$backButton();
}
*///?}
