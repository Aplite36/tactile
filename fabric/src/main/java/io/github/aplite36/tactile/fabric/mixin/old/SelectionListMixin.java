//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import io.github.aplite36.tactile.fabric.compat.old.ScrollArea;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/^* Lets the right stick and the D-pad scroll lists. ^/
@Mixin(AbstractSelectionList.class)
public abstract class SelectionListMixin implements ScrollArea {
    @Shadow
    public abstract double getScrollAmount();

    @Shadow
    public abstract void setScrollAmount(double pixels);

    @Override
    public double tactile$scrollAmount() {
        return getScrollAmount();
    }

    @Override
    public void tactile$setScrollAmount(double pixels) {
        setScrollAmount(pixels);
    }
}
*///?}
