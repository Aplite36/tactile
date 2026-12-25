package io.github.aplite36.tactile.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notices typing on a real keyboard, so the on-screen one gets out of the way. */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    //? if >=1.21.9 {
    private void tactile$onKey(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
    //?} else
    /*private void tactile$onKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {*/
        if (action != InputConstants.RELEASE) TactileClient.realKeyboardInput();
    }

    @Inject(method = "charTyped", at = @At("HEAD"))
    private void tactile$onChar(CallbackInfo ci) {
        TactileClient.realKeyboardInput();
    }
}
