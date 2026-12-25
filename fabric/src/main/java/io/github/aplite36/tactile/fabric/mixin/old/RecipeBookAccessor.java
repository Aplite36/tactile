//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/^* The recipe book's buttons, which the screen doesn't list as its own. ^/
@Mixin(RecipeBookComponent.class)
public interface RecipeBookAccessor {
    @Accessor("searchBox")
    EditBox tactile$searchBox();

    @Accessor("filterButton")
    CycleButton<Boolean> tactile$filterButton();

    @Accessor("tabButtons")
    List<RecipeBookTabButton> tactile$tabButtons();

    @Accessor("selectedTab")
    RecipeBookTabButton tactile$selectedTab();

    @Accessor("recipeBookPage")
    RecipeBookPage tactile$page();

    //? if >=1.21.9 {
    @Invoker("onTabButtonPress")
    void tactile$onTabButtonPress(Button tab);
    //?}
}
*///?}
