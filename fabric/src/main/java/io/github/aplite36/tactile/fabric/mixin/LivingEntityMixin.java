package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes where a hit came from before its sound plays: the game's own hurt direction only arrives afterwards. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @Inject(method = "handleDamageEvent", at = @At("HEAD"))
    private void tactile$hitFrom(DamageSource source, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && TactileClient.haptics() != null) {
            TactileClient.haptics().hitFrom(source.getSourcePosition());
        }
    }
}
