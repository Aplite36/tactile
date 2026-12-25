package io.github.aplite36.tactile.fabric.mixin;

import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** For changing tabs and moving the map on the advancements page. */
@Mixin(AdvancementsScreen.class)
public interface AdvancementsScreenAccessor {
    @Accessor("tabs")
    Map<AdvancementHolder, AdvancementTab> tactile$getTabs();

    @Accessor("selectedTab")
    @Nullable AdvancementTab tactile$getSelectedTab();

    @Accessor("advancements")
    ClientAdvancements tactile$getAdvancements();
}
