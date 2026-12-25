package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the on-screen keyboard treat a command block's text box as a command. */
@Mixin(AbstractCommandBlockEditScreen.class)
public interface CommandBlockScreenAccessor {
    @Accessor("commandSuggestions")
    CommandSuggestions tactile$getCommandSuggestions();

    @Accessor("commandEdit")
    EditBox tactile$getCommandEdit();
}
