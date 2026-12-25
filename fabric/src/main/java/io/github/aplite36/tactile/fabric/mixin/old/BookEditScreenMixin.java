//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The book drops the selection every frame, so its buttons couldn't be used with the controller. ^/
@Mixin(BookEditScreen.class)
abstract class BookEditScreenMixin extends net.minecraft.client.gui.screens.Screen {
    @Shadow
    private boolean isSigning;
    @Shadow
    private Button signButton;

    private BookEditScreenMixin(Component title) {
        super(title);
    }

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/BookEditScreen;setFocused(Lnet/minecraft/client/gui/components/events/GuiEventListener;)V"))
    private boolean tactile$keepSelection(BookEditScreen self, GuiEventListener none) {
        return !TactileClient.controllerHasPointer();
    }

    @Inject(method = "updateButtonVisibility", at = @At("TAIL"))
    private void tactile$leaveHiddenButton(CallbackInfo ci) {
        if (getFocused() instanceof Button b && !b.visible) setFocused(isSigning ? null : signButton);
    }
}
*///?}
