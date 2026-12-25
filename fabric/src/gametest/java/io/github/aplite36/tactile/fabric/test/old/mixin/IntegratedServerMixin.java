//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import io.github.aplite36.tactile.fabric.test.old.Steps;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Keeps the server from getting ahead of a client that draws slowly. ^/
@Mixin(IntegratedServer.class)
abstract class IntegratedServerMixin {
    @Inject(method = "tickServer", at = @At("HEAD"))
    private void tactile$pace(CallbackInfo ci) {
        ((IntegratedServer) (Object) this).managedBlock(Steps::serverMayTick);
    }
}
*///?}
