//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import io.github.aplite36.tactile.fabric.compat.old.ScrollArea;
import net.minecraft.client.gui.components.AbstractScrollWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/^* Lets the right stick and the D-pad scroll long texts. ^/
@Mixin(AbstractScrollWidget.class)
public abstract class ScrollWidgetMixin implements ScrollArea {
    @Shadow
    protected abstract double scrollAmount();

    @Shadow
    protected abstract void setScrollAmount(double pixels);

    @Override
    public double tactile$scrollAmount() {
        return scrollAmount();
    }

    @Override
    public void tactile$setScrollAmount(double pixels) {
        setScrollAmount(pixels);
    }
}
*///?}
