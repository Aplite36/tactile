package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For typing with the controller. These are private before 26.3. */
@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerAccessor {
    //? if >=1.21.9 {
    @Invoker("keyPress")
    void tactile$keyPress(long window, int action, KeyEvent event);

    @Invoker("charTyped")
    void tactile$charTyped(long window, CharacterEvent event);
    //?} else {
    /*@Invoker("keyPress")
    void tactile$keyPress(long window, int key, int scancode, int action, int modifiers);

    @Invoker("charTyped")
    void tactile$charTyped(long window, int codepoint, int modifiers);
    *///?}
}
