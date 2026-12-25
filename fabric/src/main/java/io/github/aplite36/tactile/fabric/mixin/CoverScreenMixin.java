package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A sign, anvil or command block isn't finished when only the quick menu goes over it. */
//? if >=26.2 {
@Mixin(net.minecraft.client.gui.Gui.class)
//?} else
/*@Mixin(net.minecraft.client.Minecraft.class)*/
abstract class CoverScreenMixin {
    @WrapWithCondition(method = "setScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;removed()V"))
    private boolean tactile$onlyCovered(Screen old) {
        return !TactileClient.isCovered(old);
    }
}
