package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the suggestion list be shorter while the on-screen keyboard takes up part of the screen. */
@Mixin(CommandSuggestions.class)
public interface CommandSuggestionsAccessor {
    @Accessor("suggestionLineLimit")
    int tactile$getLineLimit();

    @Mutable
    @Final
    @Accessor("suggestionLineLimit")
    void tactile$setLineLimit(int lines);

    /** Command blocks have 0 here, which leaves the picked row one below the last visible one. */
    @Mutable
    @Final
    @Accessor("lineStartOffset")
    void tactile$setLineStartOffset(int offset);
}
