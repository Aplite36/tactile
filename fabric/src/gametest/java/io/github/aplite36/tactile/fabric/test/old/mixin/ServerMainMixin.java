//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^* NeoForge loads every mod as its server starts, but the client has done that already. Fabric has no such call. ^/
@Mixin(Main.class)
abstract class ServerMainMixin {
    @WrapWithCondition(method = "main", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/server/loading/ServerModLoader;load()V", remap = false))
    private static boolean tactile$modsAreLoaded() {
        return false;
    }
}
*///?}
