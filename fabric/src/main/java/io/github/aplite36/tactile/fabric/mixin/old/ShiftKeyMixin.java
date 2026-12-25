//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.fabric.compat.old.OldInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/^* Makes a Shift-click from the controller count as one: the game asks the keyboard whether Shift is down. ^/
@Mixin(InputConstants.class)
public class ShiftKeyMixin {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void tactile$shift(long window, int key, CallbackInfoReturnable<Boolean> cir) {
        if (OldInput.shift && key == InputConstants.KEY_LSHIFT) cir.setReturnValue(true);
    }
}
*///?}
