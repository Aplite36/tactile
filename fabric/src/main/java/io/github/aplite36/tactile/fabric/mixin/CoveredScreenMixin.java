package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sign, anvil or command block comes back from under the quick menu as it was, not built from nothing. */
@Mixin(Screen.class)
abstract class CoveredScreenMixin {
    //? if >=1.21.9 {
    @Inject(method = "init(II)V", at = @At("HEAD"), cancellable = true)
    private void tactile$comeBack(int width, int height, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("HEAD"), cancellable = true)
    private void tactile$comeBack(net.minecraft.client.Minecraft mc, int width, int height, CallbackInfo ci) {
    *///?}
        if (TactileClient.uncover((Screen) (Object) this, width, height)) ci.cancel();
    }
}
