package io.github.aplite36.tactile.fabric.loader;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;

/** The settings button in Mod Menu's list. Only Mod Menu loads this class, so the game starts without it. */
public final class ModMenuButton implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return SettingsScreen::new;
    }
}
