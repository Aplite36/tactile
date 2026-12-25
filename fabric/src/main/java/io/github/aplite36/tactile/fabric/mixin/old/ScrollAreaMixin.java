//? if >=1.21.9 <26.1 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^*
 * The arrow keys skip the row nearest to where they enter a scroll area, so a server's only link couldn't be
 * selected. This starts them from the area's edge, as 26.1 does.
 ^/
@Mixin(targets = "net.minecraft.client.gui.components.ScrollableLayout$Container")
public class ScrollAreaMixin {
    @ModifyReturnValue(method = "getBorderForArrowNavigation", at = @At("RETURN"))
    private ScreenRectangle tactile$edge(ScreenRectangle area, ScreenDirection side) {
        return area.getBorder(side);
    }
}
*///?}
