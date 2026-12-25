//? if <26.1 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import io.github.aplite36.tactile.fabric.compat.GameInput;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Notes when REI's own text box is being typed in: the game has no way for mods to report that before 26.1. ^/
@Pseudo
@Mixin(targets = "me.shedaniel.rei.impl.client.gui.widget.basewidgets.TextFieldWidget", remap = false)
public class ReiTextFocusMixin {
    @Inject(method = {"setFocused(Z)V", "method_25365(Z)V"}, at = @At("HEAD"), require = 0, remap = false)
    private void tactile$noteTextFocus(boolean focused, CallbackInfo ci) {
        GameInput.noteTextFocus((GuiEventListener) this, focused);
    }
}
*///?}
