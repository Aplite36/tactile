package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The first tutorial tips talk about and picture WASD and the mouse: with the controller, they show the sticks. */
@Mixin(TutorialToast.class)
public class TutorialToastMixin {
    //? if >=1.21.9 {
    private static final String INIT = "<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/components/toasts/TutorialToast$Icons;"
            + "Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;ZI)V";
    //?} else {
    /*private static final String INIT = "<init>(Lnet/minecraft/client/gui/components/toasts/TutorialToast$Icons;"
            + "Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;Z)V";
    *///?}

    @ModifyVariable(method = INIT, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Component tactile$title(Component title) {
        return TactileClient.mouseText(title);
    }

    @ModifyVariable(method = INIT, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static Component tactile$message(Component message) {
        return TactileClient.mouseText(message);
    }

    @Unique
    private Identifier tactile$picture;

    @Inject(method = INIT, at = @At("TAIL"))
    private void tactile$pickPicture(CallbackInfo ci, @Local(argsOnly = true) TutorialToast.Icons icon) {
        tactile$picture = TactileClient.tutorialPicture(icon);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/TutorialToast$Icons;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void tactile$drawPicture(TutorialToast.Icons icon, GuiGraphicsExtractor g, int x, int y) {
        if (tactile$picture == null) icon.extractRenderState(g, x, y);
        else g.blitSprite(GuiPipeline.TEXTURED, tactile$picture, x, y, 20, 20);
    }
}
