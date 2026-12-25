package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Shown once, the first time a controller connects. Everything here can be changed later. */
public final class FirstRunScreen extends Screen {
    private final Screen parent;
    private SectionList list;
    private FlatButton done;
    private Frame f;

    public FirstRunScreen(Screen parent) {
        super(Component.translatable("tactile_controller.first_run.title"));
        this.parent = parent;
    }

    private void layoutFrame() {
        f = Frame.of(width, height);
    }

    @Override
    protected void init() {
        layoutFrame();
        list = addRenderableWidget(new SectionList(minecraft, f.w() - 2));
        TactileConfig c = TactileClient.config();
        list.note(Component.translatable("tactile_controller.first_run.intro"));
        list.row(SettingWidgets.layout(c));
        list.row(SettingWidgets.backButtons(c));
        Rows.Row nearby = SettingWidgets.nearbySounds(c);
        list.row(SettingWidgets.hapticAmount(c, () -> nearby.active = !c.haptics.off));
        list.row(nearby);
        list.row(SettingWidgets.gameHints(c.menus));
        if (Parked.on) list.row(SettingWidgets.gyro(c));
        done = addRenderableWidget(new FlatButton(CommonComponents.GUI_DONE, true, this::onClose));
        place();
    }

    /** The window changed size, or this screen is back after another that may have changed settings or the profile. */
    @Override
    protected void repositionElements() {
        int at = getFocused() == list ? list.widgets().indexOf(list.focusedWidget()) : -1;
        rebuildWidgets();
        if (at < 0) return;
        list.focus(list.widgets().get(at));
        setFocused(list);
    }

    private void place() {
        if (list != null) list.updateSizeAndPosition(f.w() - 2, f.footer() - f.top() - SectionList.helpHeight(list.helpLines(2)), f.x() + 1, f.top());
        if (done != null) done.at(f.footerButtonX(66), f.footerButtonY(), 66, 16);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        f.draw(g, font, title, f.footerButtonX(66),
                Ui.hint("◀", "▶", Component.translatable("tactile_controller.hint.change").getString()),
                Ui.hint("B", CommonComponents.GUI_DONE.getString()));
        list.drawHelp(g);
    }

    /** For tests: whether the choices need scrolling. */
    public boolean scrolls() {
        return list.scrolls();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        TactileClient.config().firstRunDone = true;
        TactileClient.saveConfig();
    }
}
