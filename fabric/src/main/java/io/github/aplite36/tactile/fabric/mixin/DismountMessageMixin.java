package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** "Press Left Shift to dismount" names the sneak button instead while the controller is in use. */
@Mixin(ClientPacketListener.class)
public class DismountMessageMixin {
    @ModifyExpressionValue(method = "handleSetEntityPassengersPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;getTranslatedKeyMessage()Lnet/minecraft/network/chat/Component;"))
    private Component tactile$nameButton(Component key) {
        Component button = TactileClient.buttonForKey("key.sneak");
        return button == null ? key : button;
    }
}
