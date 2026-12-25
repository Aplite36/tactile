package io.github.aplite36.tactile.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Stands in for another mod with keys of its own, to check the Controls screen lists them. */
public final class TestModKeys implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        //? if >=1.21.9 {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("examplemod", "main"));
        //?} else
        /*String category = "key.category.examplemod.main";*/
        KeyMappingHelper.registerKeyMapping(new KeyMapping("key.examplemod.map", InputConstants.KEY_M, category));
    }
}
