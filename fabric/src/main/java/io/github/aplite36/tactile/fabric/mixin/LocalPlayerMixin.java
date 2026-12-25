package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla starts sprinting when forward is pressed twice quickly. A stick passes through
 * centre all the time, so while it is moving the player, that check is switched off and
 * Tactile's own sprint setting decides.
 */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Shadow
    protected int sprintTriggerTime;

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void tactile$noDoubleTapFromStick(CallbackInfo ci) {
        if (TactileInput.recentlyMoved()) sprintTriggerTime = 0;
    }
}
