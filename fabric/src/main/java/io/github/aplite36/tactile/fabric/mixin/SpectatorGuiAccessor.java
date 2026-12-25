package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.spectator.SpectatorGui;
import net.minecraft.client.gui.spectator.SpectatorMenu;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** For moving through the spectator menu with the buttons that change hotbar slot. */
@Mixin(SpectatorGui.class)
public interface SpectatorGuiAccessor {
    @Accessor("menu")
    @Nullable SpectatorMenu tactile$getMenu();
}
