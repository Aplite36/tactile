package io.github.aplite36.tactile.fabric.mixin.neoforge;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.aplite36.tactile.fabric.loader.neoforge.HeldKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A binding like Ctrl+M counts as down while a controller button holds it, without Ctrl. */
@Mixin(KeyMapping.class)
public class HeldKeyMixin {
    @ModifyExpressionValue(method = "isDown", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;isConflictContextAndModifierActive()Z"))
    private boolean tactile$withoutModifier(boolean active) {
        KeyMapping key = (KeyMapping) (Object) this;
        return active || HeldKeys.holds(key) && key.getKeyConflictContext().isActive();
    }
}
