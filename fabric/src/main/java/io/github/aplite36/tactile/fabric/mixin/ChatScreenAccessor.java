package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the on-screen keyboard move through chat's suggestions. */
@Mixin(ChatScreen.class)
public interface ChatScreenAccessor {
    @Accessor("commandSuggestions")
    CommandSuggestions tactile$getCommandSuggestions();
}
