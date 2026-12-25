package io.github.aplite36.tactile.fabric.mixin;

import io.github.aplite36.tactile.fabric.TactileInput;
import net.minecraft.client.player.KeyboardInput;
//? if >=1.21.9 {
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
//?} else {
/*import net.minecraft.client.player.Input;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the controller to the keyboard's movement input. Vanilla normalises keyboard input to
 * length 1, but keeps whatever length it is given, so a half-pushed stick walks at half speed.
 */
@Mixin(KeyboardInput.class)
//? if >=1.21.9 {
abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void tactile$addController(CallbackInfo ci) {
        Input k = this.keyPresses;
        boolean stick = TactileInput.moving();
        if (!stick && !TactileInput.jump && !TactileInput.sneak && !TactileInput.sprint) return;
        float right = TactileInput.right, forward = TactileInput.forward;
        if (stick) {
            // Vec2.x is the left impulse, y the forward impulse.
            this.moveVector = new Vec2(-right, forward);
        }
        // Boats and other vehicles steer by these, with no halfway: a stick pushed nearly straight
        // ahead mustn't count as left or right, so up to 22 degrees off straight is straight.
        float least = 0.38f * (float) Math.hypot(right, forward);
        this.keyPresses = new Input(
                k.forward() || forward > least,
                k.backward() || forward < -least,
                k.left() || right < -least,
                k.right() || right > least,
                k.jump() || TactileInput.jump,
                k.shift() || TactileInput.sneak,
                k.sprint() || TactileInput.sprint);
    }
}
//?} else {
/*abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void tactile$addController(boolean slow, float slowFactor, CallbackInfo ci) {
        float right = TactileInput.right, forward = TactileInput.forward;
        if (TactileInput.moving()) {
            // Sneaking and crawling slow the player down here, before the stick is added.
            float factor = slow ? slowFactor : 1;
            this.leftImpulse = -right * factor;
            this.forwardImpulse = forward * factor;
        }
        // As above: up to 22 degrees off straight is straight.
        float least = 0.38f * (float) Math.hypot(right, forward);
        this.up |= forward > least;
        this.down |= forward < -least;
        this.left |= right < -least;
        this.right |= right > least;
        this.jumping |= TactileInput.jump;
        this.shiftKeyDown |= TactileInput.sneak;
    }
}
*///?}
