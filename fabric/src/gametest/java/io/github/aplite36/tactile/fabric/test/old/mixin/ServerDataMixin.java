//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^*
 * The game narrates a server it hasn't asked yet with no message at all. NeoForge refuses that, but only in
 * development, so the finished jar isn't affected.
 ^/
@Mixin(ServerData.class)
abstract class ServerDataMixin {
    @Shadow
    public Component motd;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void tactile$emptyMessage(CallbackInfo ci) {
        motd = CommonComponents.EMPTY;
    }
}
*///?}
