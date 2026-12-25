//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^* Moves a sign up where the on-screen keyboard would cover its last lines. ^/
@Mixin(AbstractSignEditScreen.class)
public class SignLiftMixin {
    //? if >=1.21.9 {
    @ModifyExpressionValue(method = {"extractSign", "renderSign"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractSignEditScreen;getSignYOffset()F"))
    private float tactile$lift(float middle) {
        return middle - TactileClient.signLift();
    }
    //?} else {
    /^@org.spongepowered.asm.mixin.injection.Inject(method = "renderSign", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractSignEditScreen;offsetSign(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void tactile$lift(net.minecraft.client.gui.GuiGraphics graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        graphics.pose().translate(0, -TactileClient.signLift(), 0);
    }
    ^///?}
}
*///?}
