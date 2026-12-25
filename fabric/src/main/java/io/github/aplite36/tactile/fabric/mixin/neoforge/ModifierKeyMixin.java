package io.github.aplite36.tactile.fabric.mixin.neoforge;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.fabric.loader.neoforge.HeldKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a mod is told about a binding like Ctrl+M from the controller, Ctrl counts as down. */
@Mixin(InputConstants.class)
public class ModifierKeyMixin {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void tactile$modifier(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) int key) {
        if (HeldKeys.pressesModifier(key)) cir.setReturnValue(true);
    }
}
