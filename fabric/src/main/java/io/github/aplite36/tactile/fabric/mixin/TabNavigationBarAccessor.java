package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For stepping through tabs with L1 and R1. Private before 26.4. */
@Mixin(TabNavigationBar.class)
public interface TabNavigationBarAccessor {
    @Invoker("currentTabButton")
    @Nullable TabButton tactile$currentTabButton();

    //? if <1.21.9 {
    /*@org.spongepowered.asm.mixin.gen.Accessor("tabs")
    com.google.common.collect.ImmutableList<net.minecraft.client.gui.components.tabs.Tab> tactile$tabs();
    *///?}
}
