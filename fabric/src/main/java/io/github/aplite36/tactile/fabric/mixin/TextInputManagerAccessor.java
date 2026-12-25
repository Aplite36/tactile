//? if >=26.3 {
package io.github.aplite36.tactile.fabric.mixin;

import com.mojang.blaze3d.platform.TextInputManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What is being typed in: mods report their own text boxes here too. */
@Mixin(TextInputManager.class)
public interface TextInputManagerAccessor {
    @Accessor("owner")
    Object tactile$getOwner();
}
//?}
