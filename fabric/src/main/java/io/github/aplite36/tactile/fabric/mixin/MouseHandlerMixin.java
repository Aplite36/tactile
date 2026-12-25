package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla turns the camera once per rendered frame here; the stick turns it at the same point.
 * Also notices the real mouse moving, so the controller hands the cursor back.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow
    private double xpos;
    @Shadow
    private double ypos;
    @Unique
    private long tactile$lastFrameNs;

    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
    private void tactile$turnWithStick(CallbackInfo ci) {
        long now = System.nanoTime();
        double dt = tactile$lastFrameNs == 0 ? 0 : (now - tactile$lastFrameNs) / 1e9;
        tactile$lastFrameNs = now;
        TactileClient.frame(dt, ((MouseHandler) (Object) this).isMouseGrabbed());
    }

    //? if >=1.21.9 {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void tactile$noticeRealClick(long handle, MouseButtonInfo button, int action, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "onPress", at = @At("HEAD"))
    private void tactile$noticeRealClick(long handle, int button, int action, int modifiers, CallbackInfo ci) {
    *///?}
        if (action == InputConstants.PRESS) TactileClient.realMouseButton();
    }

    @Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
    private void tactile$noticeRealMouse(CallbackInfo ci, @Local(argsOnly = true) long handle,
                                         @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y
                                         //? if >=26.3
                                         , @Local(argsOnly = true, ordinal = 2) double xrel, @Local(argsOnly = true, ordinal = 3) double yrel
    ) {
        boolean grabbed = ((MouseHandler) (Object) this).isMouseGrabbed();
        //? if <26.3
        /*double xrel = x - xpos, yrel = y - ypos;*/
        boolean bumped = TactileClient.onlyBumped(x, y, xrel, yrel, grabbed);
        // In a menu a bump would drag the controller's pointer off. While playing it still looks round.
        if (TactileClient.ignoreMouseMove() || bumped && !grabbed) {
            ci.cancel();
            return;
        }
        if (bumped) return;
        // While playing the pointer stands still and only the distance counts.
        double dx = grabbed ? xrel : x - xpos, dy = grabbed ? yrel : y - ypos;
        if (Math.abs(dx) + Math.abs(dy) > 2) TactileClient.mouseMoved();
    }
}
