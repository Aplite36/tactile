package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26.4 {
import org.spongepowered.asm.mixin.injection.ModifyArg;
//?}

/** A recipe with more versions says "Right-Click for More": with the controller, that's X. */
@Mixin(RecipeButton.class)
public class RecipeButtonMixin {
    //? if >=26.4 {
    @ModifyArg(method = "extractTooltipForNextRenderPass", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeButton;createTooltip(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/client/gui/components/Tooltip;"))
    //?} else {
    /*@ModifyExpressionValue(method = "getTooltipText", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeButton;MORE_RECIPES_TOOLTIP:Lnet/minecraft/network/chat/Component;"))
    *///?}
    private Component tactile$nameButton(Component more) {
        return TactileClient.mouseText(more);
    }

    /** The narrator reads the same line in other words. */
    @ModifyExpressionValue(method = "updateWidgetNarration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent tactile$narrateButton(MutableComponent line) {
        return (MutableComponent) TactileClient.mouseText(line);
    }
}
