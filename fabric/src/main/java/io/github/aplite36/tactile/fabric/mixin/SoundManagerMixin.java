package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hears every sound the game plays, once it has picked the recording, so haptic effects can follow them. */
@Mixin(SoundManager.class)
public class SoundManagerMixin {
    @Inject(method = "play", at = @At("RETURN"))
    //? if >=1.21.9 {
    private void tactile$onPlay(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
    //?} else
    /*private void tactile$onPlay(SoundInstance sound, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {*/
        TactileClient.onSound(sound);
    }
}
