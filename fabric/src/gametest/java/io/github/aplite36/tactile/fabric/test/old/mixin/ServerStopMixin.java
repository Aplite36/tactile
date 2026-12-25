//? if neoforge {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.dedicated.DedicatedServer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^* NeoForge says the whole game is shutting down when a dedicated server stops, but here the client plays on. ^/
@Mixin(DedicatedServer.class)
abstract class ServerStopMixin {
    @WrapWithCondition(method = "stopServer", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
    private boolean tactile$gameGoesOn(IEventBus bus, Event e) {
        return false;
    }
}
*///?}
