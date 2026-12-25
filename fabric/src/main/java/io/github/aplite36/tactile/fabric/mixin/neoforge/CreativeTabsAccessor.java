package io.github.aplite36.tactile.fabric.mixin.neoforge;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** For stepping through the creative tabs with L1 and R1, across NeoForge's pages. */
@Mixin(CreativeModeInventoryScreen.class)
public interface CreativeTabsAccessor {
    @Accessor("selectedTab")
    static CreativeModeTab tactile$selectedTab() {
        throw new AssertionError();
    }

    @Accessor("pages")
    List<CreativeTabsScreenPage> tactile$pages();

    @Invoker("selectTab")
    void tactile$selectTab(CreativeModeTab tab);
}
