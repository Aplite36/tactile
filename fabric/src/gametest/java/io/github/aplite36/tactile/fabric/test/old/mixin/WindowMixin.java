//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The game counts as focused however the window system sees it. ^/
@Mixin(Window.class)
abstract class WindowMixin {
    @Inject(method = {"onFocus", "onEnter"}, at = @At("HEAD"), cancellable = true)
    private void tactile$off(CallbackInfo ci) {
        ci.cancel();
    }
}
*///?}
