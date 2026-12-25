package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For spreading with R2 (a click right after another isn't a double-click) and for the button hints. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    //? if >=26.4 {
    @Accessor("lastClickSlotWidget")
    void tactile$setLastClickSlot(net.minecraft.client.gui.components.inventory.@Nullable SlotWidget slot);
    //?} else {
    /*@Accessor("lastClickSlot")
    void tactile$setLastClickSlot(net.minecraft.world.inventory.@Nullable Slot slot);
    *///?}

    @Accessor("leftPos")
    int tactile$getLeft();

    @Accessor("topPos")
    int tactile$getTop();

    @Accessor("imageHeight")
    int tactile$getHeight();

    //? if >=26.4 {
    @Invoker("hasClickedOutside")
    boolean tactile$isOutside(double x, double y);
    //?} elif >=1.21.9 {
    /*@Invoker("hasClickedOutside")
    boolean tactile$isOutside(double x, double y, int left, int top);
    *///?} else {
    /*@Invoker("hasClickedOutside")
    boolean tactile$isOutside(double x, double y, int left, int top, int button);
    *///?}
}
