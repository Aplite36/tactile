//? if >=1.21.9 <26.1 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.google.common.collect.ConcurrentHashMultiset;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;

/^*
 * Fabric's test API looks for packets on their way before it takes the lock, so the last one can arrive in
 * between. Its signal is lost then, and the server stops itself after 10 seconds. This looks again now and then.
 ^/
@Mixin(value = NetworkSynchronizer.class, remap = false)
abstract class NetworkSynchronizerMixin {
    @Shadow
    @Final
    private AtomicInteger inFlightPackets;
    @Shadow
    @Final
    private ConcurrentHashMultiset<?> mainThreadPacketHandlers;

    @WrapOperation(method = "waitForPacketHandlers", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/locks/Condition;await(JLjava/util/concurrent/TimeUnit;)Z"))
    private boolean tactile$lookAgain(Condition arrived, long time, TimeUnit unit, Operation<Boolean> await) {
        long end = System.nanoTime() + unit.toNanos(time);
        while (System.nanoTime() < end) {
            if (await.call(arrived, 20L, TimeUnit.MILLISECONDS)) return true;
            if (inFlightPackets.get() == 0 || !mainThreadPacketHandlers.isEmpty()) return true;
        }
        return false;
    }
}
*///?}
