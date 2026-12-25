//? if >=1.21.9 {
package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The "This is a custom screen" button at the top of a server's dialog. */
@Mixin(DialogScreen.class)
public interface DialogScreenAccessor {
    @Accessor("warningButton")
    Button tactile$getWarningButton();
}
//?}
