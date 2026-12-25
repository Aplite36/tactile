//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import io.github.aplite36.tactile.fabric.test.old.Steps;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Lets the test in before each tick, and never ticks twice for one picture. ^/
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceTime(JZ)I"))
    private int tactile$oneTick(int ticks, @Share("ticks") LocalIntRef shared) {
        shared.set(Math.min(1, ticks));
        return Math.min(1, ticks);
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V", shift = At.Shift.AFTER))
    private void tactile$test(CallbackInfo ci, @Share("ticks") LocalIntRef ticks) {
        if (ticks.get() > 0) Steps.beforeTick();
    }
}
*///?}
