//? if >=1.21.9 <26.1 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^*
 * The server loads chunks only in the time left over in a tick. Fabric's test API runs it in step with the
 * client, so on a slow computer no time is left and a world never finishes loading.
 ^/
@Mixin(MinecraftServer.class)
abstract class ServerChunksMixin {
    @ModifyExpressionValue(method = "pollTaskInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;haveTime()Z"))
    private boolean tactile$loadChunksWhenLate(boolean haveTime) {
        return true;
    }
}
*///?}
