//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.aplite36.tactile.fabric.TactileInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^* Sprinting isn't part of the movement input yet: the player asks the key itself. ^/
@Mixin(LocalPlayer.class)
abstract class SprintKeyMixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
    private boolean tactile$sprint(boolean down) {
        return down || TactileInput.sprint;
    }
}
*///?}
