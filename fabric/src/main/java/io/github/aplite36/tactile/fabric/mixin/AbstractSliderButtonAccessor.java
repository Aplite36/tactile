package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a slider is, and whether left and right move it. */
@Mixin(AbstractSliderButton.class)
public interface AbstractSliderButtonAccessor {
    @Accessor("value")
    double tactile$getValue();

    @Accessor("canChangeValue")
    boolean tactile$canChangeValue();
}
