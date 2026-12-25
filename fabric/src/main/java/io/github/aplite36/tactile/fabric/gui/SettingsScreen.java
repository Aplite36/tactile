package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tactile's settings, in one frame: a sidebar of sections on the left, the open section's rows on
 * the right, a line of help for the highlighted row, and a footer with the controller hints and
 * the way out. Each section shows what most players change; the rest is one page deeper, under Advanced.
 * L1 and R1 step through the sections, and B goes back a page. Saves when closed.
 */
public final class SettingsScreen extends Screen implements TabSwitcher, ResetAction {
    public enum Section {
        BUTTONS("buttons"), STICKS("sticks"), GYRO("gyro"), TRACKPADS("trackpads"),
        HAPTICS("haptics"), MENUS("menus"), SETUP("setup");

        final String icon;

        Section(String icon) {
            this.icon = icon;
        }

        /** The sections in the sidebar: gyro and trackpads (the radial menu) are left out while they're parked. */
        public static List<Section> shown() {
            return java.util.Arrays.stream(values()).filter(s -> (s != GYRO && s != TRACKPADS) || Parked.on).toList();
        }

        Component title() {
            return Component.translatable("tactile_controller.section." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** A page one step deeper than its section. */
    public enum Page { MAIN, ADVANCED, TRACKPAD, EFFECTS, CONTROLLER, PROFILES }

    private static final int TAB_H = 18;
    private static final int CARD_H = 66;

    private final Screen parent;
    private Section section;
    private Page page = Page.MAIN;
    /** The rows that open a deeper page, so B can go back to the one that was used. */
    private final java.util.Map<Page, Rows.Row> doors = new java.util.EnumMap<>(Page.class);
    private final List<SidebarTab> tabs = new ArrayList<>();
    private SectionList list;
    private FlatButton done;
    private Frame f;
    private int sidebarW;

    public SettingsScreen(Screen parent) {
        this(parent, Section.STICKS);
    }

    public SettingsScreen(Screen parent, Section section) {
        super(Component.translatable("tactile_controller.settings.title"));
        this.parent = parent;
        this.section = section;
    }

    public Section section() {
        return section;
    }

    public Page page() {
        return page;
    }

    /** For tests: whether the open page has more rows than fit. */
    public boolean scrolls() {
        return list.scrolls();
    }

    /** For tests: the names of the rows on the open page. */
    public List<String> rowNames() {
        return list.widgets().stream().map(w -> w.getMessage().getString()).toList();
    }

    /** For tests: names too long for their row. */
    public List<String> cutOffNames() {
        return list.widgets().stream().filter(w -> w instanceof Rows.Row r && !r.nameFits()).map(w -> w.getMessage().getString()).toList();
    }

    /** For tests, and for the rows that lead here. */
    public void openPage(Page p) {
        page = p;
        confirmDelete = confirmReset = false;
        TactileClient.saveConfig();
        sidebarFocused = false;
        rebuildWidgets();
    }

    /** Lines of help under the rows. Pages that explain themselves have none. */
    private int helpLines() {
        if (section == Section.BUTTONS || section == Section.GYRO || section == Section.TRACKPADS || page == Page.PROFILES) return 0;
        return section == Section.STICKS && page == Page.ADVANCED || section == Section.SETUP ? 1 : 2;
    }

    private void layoutFrame() {
        f = Frame.of(width, height);
        // On narrow windows the sidebar shrinks to icons.
        sidebarW = f.w() < 360 ? 30 : 138;
    }

    @Override
    protected void init() {
        layoutFrame();
        tabs.clear();
        doors.clear();
        // Controls has a screen of its own instead of rows, so the highlight waits in the sidebar.
        if (section == Section.BUTTONS) sidebarFocused = true;
        for (Section s : Section.shown()) {
            SidebarTab tab = new SidebarTab(0, 0, sidebarW - 8, TAB_H, s.title(), s.icon, () -> press(s));
            tab.current = s == section;
            tabs.add(tab);
            addRenderableWidget(tab);
            if (tab.current && sidebarFocused) setInitialFocus(tab);
        }
        list = addRenderableWidget(new SectionList(minecraft, f.w() - sidebarW - 1));
        addOptions();
        done = addRenderableWidget(new FlatButton(Ui.wayOut(parent), true, this::leave));
        place();
        if (!sidebarFocused) focusRows();
    }

    /** The window changed size, or this screen is back after another that may have changed settings or the profile. */
    @Override
    protected void repositionElements() {
        rebuildInPlace();
    }

    private void place() {
        int y = f.top() + 3;
        // Squeeze the tabs on short windows so the last one stays clear of the footer.
        int step = tabs.isEmpty() ? TAB_H + 1 : Math.max(12, Math.min(TAB_H + 1, (f.footer() - f.top() - 5) / tabs.size()));
        for (SidebarTab tab : tabs) {
            tab.setPosition(f.x() + 4, y);
            tab.setHeight(step - 1);
            y += step;
        }
        if (list != null) list.updateSizeAndPosition(f.w() - sidebarW - 1,
                f.footer() - f.top() - SectionList.helpHeight(list.helpLines(helpLines())), f.x() + sidebarW + 1, f.top());
        if (done != null) done.at(f.footerButtonX(66), f.footerButtonY(), 66, 16);
    }

    /** Whether the sidebar has the focus, so a new section keeps it there instead of in the rows. */
    private boolean sidebarFocused;

    /** Whether stepping past Controls with L1 or R1 should go back into the rows. */
    private boolean rowsAfterControls;

    /** A on a tab, or a click. Controls opens its own screen straight away. */
    private void press(Section s) {
        if (s == Section.BUTTONS) minecraft.gui.setScreen(new TactileControlsScreen(this));
        else if (s != section || page != Page.MAIN) open(s);
        else focusRows();
    }

    private void open(Section s) {
        if (s == section && page == Page.MAIN) return;
        if (s == Section.BUTTONS) rowsAfterControls = !sidebarFocused;
        else if (rowsAfterControls) {
            rowsAfterControls = false;
            sidebarFocused = false;
        }
        section = s;
        page = Page.MAIN;
        confirmDelete = confirmReset = false;
        TactileClient.saveConfig();
        rebuildWidgets();
        TactileClient.slotTick();
    }

    /** The page picks its own first highlight; the game would move it on one more after the D-pad. */
    @Override
    protected void setInitialFocus() {
        if (getFocused() == null) super.setInitialFocus();
    }

    /** A click that opens another page puts the focus on what was clicked, which is gone by then. */
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        boolean used = super.mouseClicked(event, doubleClick);
        if (getFocused() != null && !children().contains(getFocused())) {
            setFocused(list);
            if (sidebarFocused) for (SidebarTab tab : tabs) if (tab.current) setFocused(tab);
        }
        return used;
    }

    /** Puts the focus on the first row of the open section. */
    private void focusRows() {
        var path = list.nextFocusPath(new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(
                net.minecraft.client.gui.navigation.ScreenDirection.DOWN));
        if (path != null) {
            changeFocus(net.minecraft.client.gui.ComponentPath.path(this, path));
            sidebarFocused = false;
        }
    }

    @Override
    public boolean resetSelected() {
        Rows.Row row = Rows.focused(this);
        if (row == null) return false;
        row.resetToDefault();
        return true;
    }

    /**
     * One highlight in the sidebar, always on the open section. On the sidebar, up and down open
     * the section above or below, and right goes into its rows. In the rows, up and down stay in
     * the rows (and the button below), and left goes back to the sidebar where a row doesn't use it.
     */
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        boolean up = key == com.mojang.blaze3d.platform.InputConstants.KEY_UP;
        boolean down = key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
        if (getFocused() instanceof SidebarTab) {
            sidebarFocused = true;
            if (up || down) {
                rowsAfterControls = false;
                List<Section> all = Section.shown();
                int i = all.indexOf(section) + (up ? -1 : 1);
                if (i >= 0 && i < all.size()) open(all.get(i));
                return true;
            }
            if (event.isRight() || event.isConfirmation()) {
                press(section);
                return true;
            }
            return super.keyPressed(event);
        }
        if (up || down) {
            var next = nextFocusPath(new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(
                    up ? net.minecraft.client.gui.navigation.ScreenDirection.UP : net.minecraft.client.gui.navigation.ScreenDirection.DOWN));
            if (next != null && next.leafComponent() instanceof SidebarTab) return true;
        }
        boolean used = super.keyPressed(event);
        if (getFocused() instanceof SidebarTab) {
            // Arrived from the rows: the highlight goes to the open section, not the nearest one.
            sidebarFocused = true;
            for (SidebarTab tab : tabs) if (tab.current) setFocused(tab);
        } else if (getFocused() != null) {
            sidebarFocused = false;
        }
        return used;
    }

    @Override
    public void switchTab(int direction) {
        List<Section> all = Section.shown();
        open(all.get(Math.floorMod(all.indexOf(section) + direction, all.size())));
    }

    /** What each setting starts as, for the reset on X. */
    private static final TactileConfig D = SettingWidgets.DEFAULTS;

    /** "Items and blocks" to "items_and_blocks", for lang keys. */
    private static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    private static Component t(String key) {
        return Component.translatable(key);
    }

    private void addOptions() {
        TactileConfig c = TactileClient.config();
        SectionList l = list;
        switch (page) {
            case MAIN -> addMain(l, c);
            case ADVANCED -> advanced(c).forEach(l::row);
            case TRACKPAD -> addTrackpad(l, c);
            case EFFECTS -> addEffects(l, c);
            case CONTROLLER -> {
                l.card(new ControllerCard(l.rowWidth(), CARD_H, true));
                l.row(new Rows.Link(t("tactile_controller.controller.test_haptics"), t("tactile_controller.option.preview.note"), TactileClient::previewHaptics));
                l.row(SettingWidgets.toggle("release_when_down", c.grip.releaseWhenSetDown, v -> c.grip.releaseWhenSetDown = v).def(D.grip.releaseWhenSetDown));
                l.row(SettingWidgets.toggle("pause_when_down", c.grip.pauseWhenSetDown, v -> c.grip.pauseWhenSetDown = v).def(D.grip.pauseWhenSetDown));
            }
            case PROFILES -> addProfiles(l, c);
        }
    }

    /** What most players change, short enough to fit without scrolling. */
    private void addMain(SectionList l, TactileConfig c) {
        switch (section) {
            case BUTTONS -> {
                l.card(new ControllerCard(l.rowWidth(), CARD_H, true));
                l.note(t("tactile_controller.note.controls"));
            }
            case STICKS -> {
                l.row(SettingWidgets.lookSpeed(c.camera));
                l.row(SettingWidgets.toggle("invert_y", c.camera.invertY, v -> c.camera.invertY = v).def(D.camera.invertY));
                l.row(SettingWidgets.sprintMode(c.movement));
                l.row(SettingWidgets.sneakMode(c.movement));
                l.row(door(Page.TRACKPAD, "trackpad", () -> t(c.trackpads.trackball ? "tactile_controller.on" : "tactile_controller.off")));
                advancedDoor(l, c);
            }
            case GYRO -> {
                TactileConfig.Gyro g = c.gyro;
                l.warning(t("tactile_controller.note.gyro_experimental"));
                l.note(t("tactile_controller.note.gyro"));
                l.row(SettingWidgets.gyro(c));
                l.row(SettingWidgets.gyroMode(c));
                l.row(new Rows.Info(t("tactile_controller.option.gyro_now"), TactileClient::gyroStatus));
                l.header(t("tactile_controller.settings.gyro_speed"));
                l.row(SettingWidgets.slider("gyro_sensitivity", 0.5, 6, 0.1, g.sensitivity, v -> g.sensitivity = v,
                        v -> String.format(Locale.ROOT, "%.1f×", v)).def(D.gyro.sensitivity));
                l.row(SettingWidgets.slider("gyro_vertical", 0.3, 1.5, 0.05, g.verticalRatio, v -> g.verticalRatio = v,
                        SettingWidgets::percent).def(D.gyro.verticalRatio));
                l.row(SettingWidgets.toggle("gyro_invert", g.invertPitch, v -> g.invertPitch = v).def(D.gyro.invertPitch));
                l.header(t("tactile_controller.settings.gyro_fine"));
                l.row(SettingWidgets.slider("gyro_smoothing", 0, 12, 0.5, g.smoothing, v -> g.smoothing = v,
                        v -> v == 0 ? t("tactile_controller.off").getString() : String.format(Locale.ROOT, "%.1f°/s", v)).def(D.gyro.smoothing));
                l.row(SettingWidgets.toggle("gyro_player_space", g.playerSpace, v -> g.playerSpace = v).def(D.gyro.playerSpace));
                l.row(SettingWidgets.toggle("gyro_auto_calibrate", g.autoCalibrate, v -> g.autoCalibrate = v).def(D.gyro.autoCalibrate));
                l.row(new Rows.Link(t("tactile_controller.option.gyro_calibrate"), t("tactile_controller.option.gyro_calibrate.note"),
                        TactileClient::calibrateGyro));
                l.note(t("tactile_controller.note.gyro_buttons"));
                TactileConfig.Camera cam = c.camera;
                l.header(t("tactile_controller.settings.flick_stick"));
                l.row(SettingWidgets.toggle("flick_stick", cam.flickStick, v -> cam.flickStick = v).def(D.camera.flickStick));
                l.row(SettingWidgets.slider("flick_time", 0, 300, 10, cam.flickMs,
                        v -> cam.flickMs = Math.round(v), v -> String.format(Locale.ROOT, "%.0f ms", v)).def(D.camera.flickMs));
                l.note(t("tactile_controller.note.flick_stick"));
            }
            case TRACKPADS -> {
                TactileConfig.Trackpads pads = c.trackpads;
                l.header(t("tactile_controller.settings.radial"));
                for (int i = 0; i < pads.radial.size(); i++) {
                    int slot = i;
                    Component name = t("tactile_controller.radial.slice." + i);
                    l.row(new Rows.Pick(name, pads.radial.get(i), Actions.BUILTINS, Actions::name,
                            v -> pads.radial.set(slot, v),
                            () -> minecraft.gui.setScreen(new ActionPickerScreen(this,
                                    Component.translatable("tactile_controller.picker.for", t("tactile_controller.settings.radial"), name),
                                    pads.radial.get(slot), v -> pads.radial.set(slot, v))), null));
                }
                l.note(t("tactile_controller.note.radial"));
            }
            case HAPTICS -> {
                List<Rows.Row> needHaptics = new ArrayList<>();
                l.row(SettingWidgets.hapticAmount(c, () -> needHaptics.forEach(r -> r.active = !c.haptics.off)));
                needHaptics.add(SettingWidgets.hapticStrength(c));
                needHaptics.add(SettingWidgets.nearbySounds(c));
                List<String> groups = SettingWidgets.effectGroups();
                Rows.Row effects = door(Page.EFFECTS, "effects", () -> Component.translatable("tactile_controller.settings.effects_on",
                        c.haptics.off ? 0 : groups.stream().filter(n -> c.haptics.group(n).on).count(), groups.size()));
                effects.active = !c.haptics.off;
                needHaptics.add(effects);
                needHaptics.forEach(l::row);
                advancedDoor(l, c);
                if (TactileClient.connectionType() == io.github.aplite36.tactile.core.device.ConnectionType.BLUETOOTH) {
                    l.note(t("tactile_controller.note.bluetooth_haptics"));
                }
            }
            case MENUS -> {
                l.row(SettingWidgets.slider("trackpad_speed", 0.2, 3, 0.1, c.menus.trackpadSpeed,
                        v -> c.menus.trackpadSpeed = v, SettingWidgets::percent).def(D.menus.trackpadSpeed));
                l.row(SettingWidgets.slider("stick_pointer_speed", 0.3, 2.5, 0.1, c.menus.stickPointerSpeed,
                        v -> c.menus.stickPointerSpeed = v, SettingWidgets::percent).def(D.menus.stickPointerSpeed));
                l.row(SettingWidgets.toggle("button_hints", c.menus.buttonHints, v -> c.menus.buttonHints = v).def(D.menus.buttonHints));
                l.row(SettingWidgets.gameHints(c.menus));
                l.row(SettingWidgets.toggle("on_screen_keyboard", c.menus.onScreenKeyboard, v -> c.menus.onScreenKeyboard = v).def(D.menus.onScreenKeyboard));
                advancedDoor(l, c);
            }
            case SETUP -> {
                l.row(door(Page.CONTROLLER, "controller", SettingsScreen::controllerSummary));
                l.row(door(Page.PROFILES, "profiles", () -> Component.literal(TactileClient.config().profile)));
                l.row(SettingWidgets.help("first_run", new Rows.Link(t("tactile_controller.settings.first_run"), t("tactile_controller.settings.first_run.note"),
                        () -> minecraft.gui.setScreen(new FirstRunScreen(this)))));
                resetRow = SettingWidgets.help("reset_all", Rows.Link.live(t("tactile_controller.settings.reset_all"),
                        () -> t(confirmReset ? "tactile_controller.settings.reset_all.confirm" : "tactile_controller.settings.reset_all.note"), () -> {
                    confirmReset = !confirmReset;
                    if (confirmReset) return;
                    TactileConfig fresh = new TactileConfig();
                    fresh.keepSeen(TactileClient.config());
                    fresh.firstRunDone = true;
                    fresh.profile = TactileClient.config().profile;
                    TactileClient.useProfile(fresh);
                    TactileClient.notify(t("tactile_controller.settings.reset_all.done"), Component.literal(fresh.profile));
                }));
                l.row(resetRow);
                l.row(SettingWidgets.help("report_issue", new Rows.Link(t("tactile_controller.settings.report_issue"), t("tactile_controller.settings.report_issue.note"),
                        () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, TactileClient.ISSUES_URL))));
                l.credit(Component.translatable("tactile_controller.credit.line", TactileClient.version()));
            }
        }
    }

    /** A row that opens a deeper page. */
    private Rows.Row door(Page to, String key, java.util.function.Supplier<Component> note) {
        Rows.Row row = SettingWidgets.help(key, Rows.Link.live(t("tactile_controller.page." + key), note, () -> openPage(to)));
        doors.put(to, row);
        return row;
    }

    /** The way to the rest of the section, saying how many settings in there were changed. */
    private void advancedDoor(SectionList l, TactileConfig c) {
        long changed = advanced(c).stream().filter(Rows.Row::changed).count();
        l.gap();
        l.row(door(Page.ADVANCED, "advanced", () -> changed == 0 ? Component.empty()
                : Component.translatable("tactile_controller.settings.changed", changed)));
    }

    /** "Wireless puck, 82%", or what's wrong. */
    private static Component controllerSummary() {
        var battery = TactileClient.service().battery();
        Component by = TactileClient.connectionText();
        return TactileClient.connectionType() == null || battery == null ? by
                : Component.translatable("tactile_controller.settings.controller_summary", by, battery.percent());
    }

    /** The settings behind a section's Advanced row. */
    private List<Rows.Row> advanced(TactileConfig c) {
        TactileConfig.Movement m = c.movement;
        TactileConfig.Camera cam = c.camera;
        return switch (section) {
            case STICKS -> List.of(
                    SettingWidgets.upDownSpeed(cam),
                    SettingWidgets.steadyAim(cam),
                    SettingWidgets.speedUp(cam),
                    SettingWidgets.slider("move_dead_zone", 0.02, 0.4, 0.01, m.deadZone,
                            v -> m.deadZone = v, SettingWidgets::percent).def(D.movement.deadZone),
                    SettingWidgets.slider("camera_dead_zone", 0.02, 0.4, 0.01, cam.deadZone,
                            v -> cam.deadZone = v, SettingWidgets::percent).def(D.camera.deadZone),
                    SettingWidgets.slider("flick_window", 150, 700, 10, m.doubleFlickMs, v -> m.doubleFlickMs = Math.round(v),
                            v -> String.format(Locale.ROOT, "%.2f s", v / 1000)).def(D.movement.doubleFlickMs),
                    SettingWidgets.slider("trigger_threshold", 0.05, 0.9, 0.05, c.triggerThreshold,
                            v -> c.triggerThreshold = v, SettingWidgets::percent).def(D.triggerThreshold));
            case HAPTICS -> List.of(
                    SettingWidgets.toggle("click_feel", c.trackpads.clickFeel, v -> c.trackpads.clickFeel = v).def(D.trackpads.clickFeel),
                    SettingWidgets.slider("light_press", 0.05, 0.9, 0.05, c.trackpads.lightPress, v -> c.trackpads.lightPress = v,
                            SettingWidgets::percent).def(D.trackpads.lightPress),
                    SettingWidgets.toggle("slot_ticks", c.haptics.slotTicks, v -> c.haptics.slotTicks = v).def(D.haptics.slotTicks),
                    SettingWidgets.toggle("startup_jingle", c.haptics.startupJingle, v -> c.haptics.startupJingle = v).def(D.haptics.startupJingle),
                    SettingWidgets.help("connected_by", new Rows.Info(t("tactile_controller.option.connected_by"), TactileClient::connectionText)),
                    SettingWidgets.help("grip_format", new Rows.Info(t("tactile_controller.option.grip_format"), TactileClient::gripFormatText)));
            case MENUS -> List.of(
                    SettingWidgets.toggle("trackpad_invert", c.menus.trackpadInvertY, v -> c.menus.trackpadInvertY = v).def(D.menus.trackpadInvertY),
                    SettingWidgets.toggle("stick_pointer", c.menus.stickPointer, v -> c.menus.stickPointer = v).def(D.menus.stickPointer),
                    SettingWidgets.toggle("keyboard_trackpads", c.menus.keyboardTrackpads, v -> c.menus.keyboardTrackpads = v).def(D.menus.keyboardTrackpads));
            default -> List.of();
        };
    }

    /** Looking around with the right trackpad. */
    private void addTrackpad(SectionList l, TactileConfig c) {
        TactileConfig.Trackpads pads = c.trackpads;
        Rows.Slider speed = SettingWidgets.slider("trackball_speed", 0.2, 3, 0.1, pads.trackballSpeed,
                v -> pads.trackballSpeed = v, SettingWidgets::percent).def(D.trackpads.trackballSpeed);
        Rows.Slider glide = SettingWidgets.slider("trackball_glide", 0, 1, 0.05, pads.trackballGlide, v -> pads.trackballGlide = v,
                v -> v < 0.001 ? t("tactile_controller.off").getString() : SettingWidgets.percent(v)).def(D.trackpads.trackballGlide);
        l.row(SettingWidgets.toggle("trackball", pads.trackball, v -> {
            pads.trackball = v;
            speed.active = glide.active = v;
        }).def(D.trackpads.trackball));
        speed.active = glide.active = pads.trackball;
        l.row(speed);
        l.row(glide);
    }

    /** Off, Soft, Normal or Strong for each group of effects. */
    private void addEffects(SectionList l, TactileConfig c) {
        for (String group : SettingWidgets.effectGroups()) {
            String key = slug(group);
            Component name = Component.translatableWithFallback("tactile_controller.group." + key, group);
            TactileConfig.Haptics.Group g = c.haptics.group(group);
            l.row(SettingWidgets.help("group." + key, new Rows.Choice<>(name, List.of(TactileConfig.Haptics.Level.values()), g.level(),
                    v -> t("tactile_controller.haptic_level." + v.name().toLowerCase(Locale.ROOT)), v -> {
                g.set(v);
                TactileClient.previewGroup(group);
            }).<Rows.Row>def(TactileConfig.Haptics.onByDefault(group) ? TactileConfig.Haptics.Level.NORMAL : TactileConfig.Haptics.Level.OFF)));
        }
        l.note(t("tactile_controller.note.haptics"));
    }

    private boolean confirmDelete, confirmReset;
    private Rows.Row deleteRow, resetRow;

    /** Moving off a row that waits for its second press calls it off. */
    @Override
    public void tick() {
        Rows.Row waiting = confirmDelete ? deleteRow : confirmReset ? resetRow : null;
        if (waiting != null && (getFocused() != list || list.focusedWidget() != waiting)) confirmDelete = confirmReset = false;
    }

    private void addProfiles(SectionList l, TactileConfig c) {
        var store = TactileClient.profiles();
        java.util.List<String> names = store.names(c);
        l.note(t("tactile_controller.note.profiles"));
        l.header(t("tactile_controller.profiles.yours"));
        for (String name : names) {
            boolean current = name.equals(c.profile);
            l.row(new Rows.Link(Component.literal(name), t(current ? "tactile_controller.profiles.active" : "tactile_controller.profiles.use"), () -> {
                if (current) return;
                TactileClient.useProfile(store.load(TactileClient.config(), name));
                rebuildInPlace();
            }));
        }
        l.header(t("tactile_controller.profiles.this_one"));
        l.row(new Rows.Link(t("tactile_controller.profiles.rename"), null,
                () -> minecraft.gui.setScreen(new RenameProfileScreen(this))));
        l.row(new Rows.Link(t("tactile_controller.profiles.duplicate"), null, () -> {
            TactileClient.useProfile(store.duplicate(TactileClient.config()));
            rebuildInPlace();
        }));
        l.row(new Rows.Link(t("tactile_controller.profiles.new"), null, () -> {
            TactileClient.useProfile(store.create(TactileClient.config()));
            rebuildInPlace();
        }));
        Rows.Link delete = Rows.Link.live(t("tactile_controller.profiles.delete"),
                () -> t(confirmDelete ? "tactile_controller.profiles.delete.confirm" : "tactile_controller.profiles.delete.note"), () -> {
            confirmDelete = !confirmDelete;
            if (confirmDelete) return;
            String gone = TactileClient.config().profile;
            String next = names.get(names.indexOf(gone) == 0 ? 1 : 0);
            TactileClient.useProfile(store.load(TactileClient.config(), next));
            store.delete(TactileClient.config(), gone);
            rebuildInPlace();
        });
        if (names.size() < 2) delete.active = false;
        deleteRow = delete;
        l.row(delete);
        l.header(t("tactile_controller.profiles.share"));
        l.row(new Rows.Link(t("tactile_controller.profiles.export"), null, () -> {
            minecraft.keyboardHandler.setClipboard(store.export(TactileClient.config()));
            TactileClient.notify(t("tactile_controller.profiles.copied"), t("tactile_controller.profiles.copied.detail"));
        }));
        l.row(new Rows.Link(t("tactile_controller.profiles.import"), null, () -> {
            TactileConfig imported = store.importCode(TactileClient.config(), minecraft.keyboardHandler.getClipboard());
            if (imported == null) {
                if (!TactileClient.saveFailed()) TactileClient.notify(t("tactile_controller.profiles.not_a_code"), t("tactile_controller.profiles.not_a_code.detail"));
                return;
            }
            TactileClient.notify(t("tactile_controller.profiles.imported"), Component.literal(imported.profile));
            rebuildInPlace();
        }));
    }

    /** Rebuilds the rows with the highlight on the same place in the list, or the nearest row to it. */
    private void rebuildInPlace() {
        int at = getFocused() == list ? list.widgets().indexOf(list.focusedWidget()) : -1;
        confirmDelete = confirmReset = false;
        rebuildWidgets();
        List<net.minecraft.client.gui.components.AbstractWidget> rows = list.widgets();
        if (at < 0 || rows.isEmpty()) return;
        var row = rows.get(Math.min(at, rows.size() - 1));
        if (row.active) focusRow(row);
    }

    private void focusRow(net.minecraft.client.gui.components.AbstractWidget row) {
        list.focus(row);
        setFocused(list);
        sidebarFocused = false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        List<String[]> hints = new ArrayList<>();
        hints.add(Ui.hint("L1", "R1", t("tactile_controller.hint.section").getString()));
        hints.add(Ui.hint("A", t("tactile_controller.hint.select").getString()));
        if (Rows.resettable(this)) hints.add(Ui.hint("X", t("tactile_controller.hint.reset").getString()));
        hints.add(Ui.hint("B", (page == Page.MAIN ? Ui.wayOut(parent) : t("tactile_controller.hint.back")).getString()));
        f.draw(g, font, Component.empty(), f.footerButtonX(66), hints.toArray(String[][]::new));
        // The mod's name over the sidebar, the open section's name over the content.
        int ty = f.y() + (Frame.HEADER - 8) / 2;
        if (sidebarW > 40) g.text(font, Ui.fit(font, title.getString(), sidebarW - 14), f.x() + 10, ty, Ui.TEXT_DIM, false);
        Component here = page == Page.MAIN ? section.title() : Component.translatable("tactile_controller.settings.page_title", section.title(),
                t("tactile_controller.page." + page.name().toLowerCase(Locale.ROOT)));
        g.text(font, Ui.fit(font, here.getString(), f.w() - sidebarW - 18), f.x() + sidebarW + 9, ty, Ui.TEXT, false);
        Ui.vline(g, f.x() + sidebarW, f.top(), f.footer());
        if (helpLines() > 0) list.drawHelp(g);
    }

    /** B: back to the section from a deeper page, with the highlight on the row that led there, or out. */
    @Override
    public void onClose() {
        if (page == Page.MAIN) {
            leave();
            return;
        }
        Page from = page;
        openPage(Page.MAIN);
        Rows.Row row = doors.get(from);
        if (row != null && row.active) focusRow(row);
    }

    private void leave() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        TactileClient.saveConfig();
    }
}
