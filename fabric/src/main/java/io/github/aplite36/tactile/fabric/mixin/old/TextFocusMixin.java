//? if >=26.1 <26.3 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import io.github.aplite36.tactile.fabric.compat.GameInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Notes which text box is being typed in: the game only keeps that from 26.3. ^/
@Mixin(Minecraft.class)
public class TextFocusMixin {
    @Inject(method = "onTextInputFocusChange", at = @At("HEAD"))
    private void tactile$noteTextFocus(GuiEventListener element, boolean focused, CallbackInfo ci) {
        GameInput.noteTextFocus(element, focused);
    }
}
*///?}
