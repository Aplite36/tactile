package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For driving the game's mouse with the controller. These are private before 26.3. */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
    //? if >=26.3 {
    @Invoker("onMove")
    void tactile$onMove(long window, double x, double y, double xrel, double yrel);
    //?} else {
    /*@Invoker("onMove")
    void tactile$onMove(long window, double x, double y);
    *///?}

    //? if >=1.21.9 {
    @Invoker("onButton")
    void tactile$onButton(long window, MouseButtonInfo button, int action);
    //?} else {
    /*@Invoker("onPress")
    void tactile$onPress(long window, int button, int action, int modifiers);
    *///?}

    @Invoker("onScroll")
    void tactile$onScroll(long window, double x, double y);
}
