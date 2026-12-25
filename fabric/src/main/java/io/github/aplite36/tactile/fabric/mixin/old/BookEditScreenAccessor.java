//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BookEditScreen.class)
public interface BookEditScreenAccessor {
    @Accessor("isSigning")
    boolean tactile$signing();

    @Accessor("pageEdit")
    TextFieldHelper tactile$pageEdit();

    @Invoker("getCurrentPageText")
    String tactile$pageText();
}
*///?}
