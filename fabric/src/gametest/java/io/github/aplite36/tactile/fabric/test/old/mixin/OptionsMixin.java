//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The options Fabric's test API starts with. ^/
@Mixin(Options.class)
abstract class OptionsMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void tactile$defaults(CallbackInfo ci) {
        Options o = (Options) (Object) this;
        o.tutorialStep = TutorialSteps.NONE;
        o.onboardAccessibility = false;
        o.cloudStatus().set(CloudStatus.OFF);
        o.renderDistance().set(5);
        o.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
    }
}
*///?}
