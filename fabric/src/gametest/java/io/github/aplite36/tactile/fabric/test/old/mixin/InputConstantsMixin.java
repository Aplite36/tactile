//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Shuts out the real mouse and keyboard. ^/
@Mixin(InputConstants.class)
abstract class InputConstantsMixin {
    @Inject(method = {"setupKeyboardCallbacks", "setupMouseCallbacks", "grabOrReleaseMouse"}, at = @At("HEAD"), cancellable = true)
    private static void tactile$off(CallbackInfo ci) {
        ci.cancel();
    }
}
*///?}
