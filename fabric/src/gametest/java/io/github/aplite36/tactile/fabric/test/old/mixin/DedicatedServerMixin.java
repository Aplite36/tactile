//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.aplite36.tactile.fabric.test.old.TestDedicatedServerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/^* Hands a starting server to the test, and leaves the game's worker threads running when it stops. ^/
@Mixin(DedicatedServer.class)
abstract class DedicatedServerMixin {
    @Inject(method = "initServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/dedicated/DedicatedServer;loadLevel()V"))
    private void tactile$started(CallbackInfoReturnable<Boolean> cir) {
        var starting = TestDedicatedServerContext.starting;
        if (starting != null) starting.complete((MinecraftServer) (Object) this);
    }

    @WrapWithCondition(method = "stopServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;shutdownExecutors()V"))
    private boolean tactile$keepWorkers() {
        return false;
    }
}
*///?}
