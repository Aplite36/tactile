package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Opened with the Steam button, over whatever is showing: the controller's
 * connection and battery, the profile (LB/RB switch), quick settings and links into settings.
 */
public final class QuickMenuScreen extends Screen implements TabSwitcher, ResetAction {
    private static final int STRIP_H = 18;

    private final Screen parent;
    private Frame f;
    private int paneW;

    public QuickMenuScreen(Screen parent) {
        super(Component.translatable("tactile_controller.quick_menu.title"));
        this.parent = parent;
    }

    public Screen parent() {
        return parent;
    }

    private int closeW;

    @Override
    protected void init() {
        // The same frame as settings, so opening settings from here doesn't jump.
        f = Frame.of(width, height);
        paneW = Math.max(150, f.w() * 46 / 100);
        TactileConfig c = TactileClient.config();

        // Nothing to switch between with one profile, so nothing about it is shown.
        profiles = TactileClient.profiles().names(c).size() > 1;
        ControllerCard card = new ControllerCard(paneW - 12, f.footer() - f.top() - (profiles ? STRIP_H + 18 : 8), false);
        card.setPosition(f.x() + 6, f.top() + 4);
        addRenderableWidget(card); // inactive, so focus and clicks skip it

        SectionList list = addRenderableWidget(new SectionList(minecraft, f.w() - paneW - 1));
        list.row(new Rows.Link(Component.translatable("tactile_controller.quick_menu.buttons"), null,
                () -> minecraft.gui.setScreen(new TactileControlsScreen(parent))));
        list.row(new Rows.Link(Component.translatable("tactile_controller.quick_menu.settings"), null,
                () -> minecraft.gui.setScreen(new SettingsScreen(parent))));
        list.gap();
        if (Parked.on) list.row(SettingWidgets.gyro(c));
        list.row(SettingWidgets.lookSpeed(c.camera));
        list.row(SettingWidgets.hapticStrength(c));
        list.updateSizeAndPosition(f.w() - paneW - 1, f.footer() - f.top(), f.x() + paneW + 1, f.top());

        closeW = font.width(Ui.wayOut(parent)) + 24;
        addRenderableWidget(new FlatButton(Ui.wayOut(parent), true, this::onClose)
                .at(f.footerButtonX(closeW), f.footerButtonY(), closeW, 16));
    }

    /** Whether there's more than one profile to switch between. */
    private boolean profiles;

    @Override
    public void switchTab(int direction) {
        if (!profiles) return;
        TactileClient.cycleProfile(direction);
        rebuildWidgets();
    }

    @Override
    public boolean resetSelected() {
        Rows.Row row = Rows.focused(this);
        if (row == null) return false;
        row.resetToDefault();
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // Keep the game visible round the frame: just dim it a little.
        g.fill(0, 0, width, height, 0x60000000);
        List<String[]> hints = new ArrayList<>();
        if (profiles) hints.add(Ui.hint("L1", "R1", Component.translatable("tactile_controller.hint.profile").getString()));
        hints.add(Ui.hint("A", Component.translatable("tactile_controller.hint.select").getString()));
        if (Rows.resettable(this)) hints.add(Ui.hint("X", Component.translatable("tactile_controller.hint.reset").getString()));
        hints.add(Ui.hint("Steam", "B", Ui.wayOut(parent).getString()));
        f.draw(g, font, title, f.footerButtonX(closeW), hints.toArray(String[][]::new));
        g.fill(f.x() + 1, f.top(), f.x() + paneW, f.footer(), Ui.BOX);
        Ui.vline(g, f.x() + paneW, f.top(), f.footer());

        if (!profiles) return;
        // Profile strip: [LB]  Profile: Default  [RB]
        int x = f.x() + 6, w = paneW - 12, y = f.footer() - STRIP_H - 8;
        Ui.rounded(g, x, y, w, STRIP_H, Ui.ROW);
        Ui.key(g, font, x + 4, y + 5, "L1");
        int rbw = font.width("R1") + 6;
        Ui.key(g, font, x + w - 4 - rbw, y + 5, "R1");
        g.centeredText(font, Component.literal(Ui.fit(font, TactileClient.config().profile, w - 60)), x + w / 2, y + 5, Ui.TEXT);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        TactileClient.saveConfig();
        minecraft.gui.setScreen(parent);
    }
}
