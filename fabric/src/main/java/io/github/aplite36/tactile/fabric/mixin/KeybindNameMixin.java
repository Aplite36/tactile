package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.KeybindContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Messages that name a key ("Press E") name the button instead while the controller is in use. */
@Mixin(KeybindContents.class)
public class KeybindNameMixin {
    @Shadow
    @Final
    private String name;

    @Inject(method = "getNestedComponent", at = @At("HEAD"), cancellable = true)
    private void tactile$nameButton(CallbackInfoReturnable<Component> cir) {
        Component button = TactileClient.buttonForKey(name);
        if (button != null) cir.setReturnValue(button);
    }
}
