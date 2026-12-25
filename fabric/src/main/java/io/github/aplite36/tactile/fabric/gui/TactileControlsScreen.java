package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.ControlsEditor;
import io.github.aplite36.tactile.core.config.Parked;
import io.github.aplite36.tactile.core.config.Presets;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram.View;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What every button does, on one page: the controller in the middle with its buttons labelled down
 * both sides. A changes the highlighted one, X waits for a press and jumps to that button, Y takes
 * the last change back. The rules about changes are in {@link ControlsEditor}. Choosing an action,
 * the layouts and the left pad's settings open as boxes over the page; B closes a box, or the page.
 */
public final class TactileControlsScreen extends Screen implements TabSwitcher, ResetAction, SecondaryAction {
    /** The box open over the page. */
    public enum Popup { NONE, PICK, MORE, LAYOUTS, PAD, LEAVE }

    private static final long LISTEN_MS = 6000;
    /** After finding a button, how long the Steam button still belongs to this screen: the press that was found. */
    private static final long STEAM_GRACE_MS = 300;

    private static final List<Control> LEFT = List.of(Control.LT, Control.LB, Control.L4, Control.L5, Control.VIEW,
            Control.DPAD_UP, Control.DPAD_LEFT, Control.DPAD_RIGHT, Control.DPAD_DOWN, Control.L3, Control.L_PAD_CLICK);
    private static final List<Control> RIGHT = List.of(Control.RT, Control.RB, Control.R4, Control.R5, Control.MENU,
            Control.Y, Control.X, Control.B, Control.A, Control.R3, Control.R_PAD_CLICK);
    /** Rows on each side that sit level with Steam and quick access in the middle. */
    private static final int STEAM_ROW = 9, QAM_ROW = 10;

    private record Group(String name, List<Action> actions) {
    }

    /** The actions on the first page of the list, by column. */
    private static final List<List<Group>> ACTIONS = List.of(
            List.of(new Group("moving", List.of(Action.JUMP, Action.SNEAK, Action.SPRINT)),
                    new Group("hands", List.of(Action.ATTACK, Action.USE, Action.PICK_BLOCK, Action.SWAP_OFFHAND, Action.DROP))),
            List.of(new Group("items", List.of(Action.INVENTORY, Action.HOTBAR_PREVIOUS, Action.HOTBAR_NEXT)),
                    new Group("menus", List.of(Action.CHAT, Action.PLAYER_LIST, Action.PERSPECTIVE, Action.PAUSE, Action.QUICK_MENU))));

    private enum SlideLength {
        SHORT(0.06f), MEDIUM(0.1f), LONG(0.15f);

        final float spacing;

        SlideLength(float spacing) {
            this.spacing = spacing;
        }

        static SlideLength nearest(float spacing) {
            return spacing < 0.08f ? SHORT : spacing < 0.125f ? MEDIUM : LONG;
        }
    }

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final Screen parent;
    private TactileConfig editing = TactileClient.config();
    private ControlsEditor editor = new ControlsEditor(editing);
    private Control selected = Control.A;
    private Popup popup = Popup.NONE;
    /** Where choosing an action goes back to: the page, or the left pad's box. */
    private Popup pickFrom = Popup.NONE;

    private Frame f;
    private int colW;
    private final Map<Control, ControlRow> rows = new EnumMap<>(Control.class);
    private Tile layoutButton;
    private FooterButton done;
    private final List<FooterButton> footer = new ArrayList<>();
    /** What the footer was laid out for, so it's redone when that changes. */
    private String footerFor = "";
    /** Everything up, down, left and right can reach in the open box. */
    private final List<AbstractWidget> cells = new ArrayList<>();
    private @Nullable Rect panel;
    private @Nullable SectionList list;
    /** The first row of each category in the long list, for L1 and R1. */
    private final List<Rows.Row> firsts = new ArrayList<>();
    private @Nullable AbstractWidget wantFocus;

    private boolean listening;
    private long listenStartedMs, listenEndedMs;
    private ControllerState listenBaseline;

    public TactileControlsScreen(Screen parent) {
        super(Component.translatable("tactile_controller.controls.title"));
        this.parent = parent;
    }

    // ---- for tests and the frame loop

    public Control selected() {
        return selected;
    }

    public Popup popup() {
        return popup;
    }

    public ControlsEditor editor() {
        return editor;
    }

    /** For tests: highlights a button, as moving to it would. */
    public void select(Control c) {
        selected = c;
        popup = Popup.NONE;
        rebuildWidgets();
    }

    // ---- layout

    private static Component t(String key, Object... args) {
        return Component.translatable("tactile_controller.controls." + key, args);
    }

    /** A button's name as it's printed, short enough for a key cap. */
    public static String cap(Control c) {
        return switch (c) {
            case LB -> "L1";
            case RB -> "R1";
            case LT -> "L2";
            case RT -> "R2";
            case DPAD_UP -> "▲";
            case DPAD_DOWN -> "▼";
            case DPAD_LEFT -> "◀";
            case DPAD_RIGHT -> "▶";
            case VIEW -> "View";
            case MENU -> "Menu";
            case STEAM -> "Steam";
            case QAM -> "...";
            case L_PAD_CLICK -> t("left_pad.cap").getString();
            case R_PAD_CLICK -> t("right_pad.cap").getString();
            default -> c.name();
        };
    }

    static Component fullName(Control c) {
        return Component.translatable("tactile_controller.control." + c.name().toLowerCase(Locale.ROOT));
    }

    /** What a button's row says it does. The pads also do something without being pressed. */
    private static Component does(Control c) {
        TactileConfig config = TactileClient.config();
        String action = config.action(c);
        Component press = Actions.name(action);
        if (c == Control.STEAM) return t("fixed", press);
        Component slide = c == Control.L_PAD_CLICK && config.trackpads.hotbarStrip ? t("pad.hotbar")
                : c == Control.R_PAD_CLICK ? t(config.trackpads.trackball ? "pad.look" : "pad.pointer") : null;
        if (slide == null) return press;
        return Action.isNone(action) ? slide : Component.literal(slide.getString() + ", " + press.getString());
    }

    @Override
    protected void init() {
        if (editing != TactileClient.config()) {
            // The profile was changed from the quick menu, which opens over this screen.
            editing = TactileClient.config();
            editor = new ControlsEditor(editing);
        }
        f = Frame.of(width, height);
        colW = Math.clamp(f.w() * 295L / 1000, 88, 140);
        rows.clear();
        cells.clear();
        footer.clear();
        firsts.clear();
        panel = null;
        list = null;
        wantFocus = null;

        for (int i = 0; i < LEFT.size(); i++) {
            place(LEFT.get(i), f.x() + 4, rowY(i), colW, false);
            place(RIGHT.get(i), f.right() - 4 - colW, rowY(i), colW, true);
        }
        int midW = Math.min(150, f.w() - 2 * colW - 20), midX = f.x() + (f.w() - midW) / 2;
        place(Control.STEAM, midX, rowY(STEAM_ROW), midW, false);
        place(Control.QAM, midX, rowY(QAM_ROW), midW, false);

        TactileConfig c = TactileClient.config();
        Presets.Layout layout = Presets.Layout.of(c);
        if (Presets.BackButtons.of(c) == Presets.BackButtons.CUSTOM) layout = Presets.Layout.CUSTOM;
        Component label = t("layout", Component.translatable("tactile_controller.preset." + layout.name().toLowerCase(Locale.ROOT)));
        int lw = font.width(label) + 24;
        layoutButton = new Tile(f.right() - 6 - lw, f.y() + 4, lw, 16, label, () -> open(Popup.LAYOUTS)).arrow();
        done = new FooterButton("B", Ui.wayOut(parent), true, this::onClose);
        done.setPosition(f.right() - 8 - done.getWidth(), f.footerButtonY());

        if (popup == Popup.NONE) {
            rows.values().forEach(this::addRenderableWidget);
            addRenderableWidget(layoutButton);
            addRenderableWidget(done);
            wantFocus = rows.get(selected);
        }
        switch (popup) {
            case PICK -> pickBox();
            case MORE -> moreBox();
            case LAYOUTS -> layoutsBox(c);
            case PAD -> padBox(c);
            case LEAVE -> leaveBox();
            default -> {
            }
        }
        footerFor = "";
        layoutFooter();
        setInitialFocus();
    }

    @Override
    protected void setInitialFocus() {
        if (wantFocus == null) return;
        if (list != null && popup == Popup.MORE) {
            list.focus(wantFocus);
            setFocused(list);
        } else {
            setFocused(wantFocus);
        }
    }

    private int rowY(int i) {
        return f.top() + 3 + i * (f.footer() - f.top() - 4) / LEFT.size();
    }

    private void place(Control c, int x, int y, int w, boolean right) {
        rows.put(c, new ControlRow(c, x, y, w, rowY(1) - rowY(0) - 2, right));
    }

    private <T extends AbstractWidget> T cell(T w) {
        cells.add(addRenderableWidget(w));
        return w;
    }

    private void open(Popup p) {
        popup = p;
        rebuildWidgets();
        TactileClient.slotTick();
    }

    /** After a change: the rows and the footer say what's true now. */
    private void refresh() {
        rebuildWidgets();
    }

    // ---- the boxes

    /** The left pad has settings of its own; everything else goes straight to the list of actions. */
    private void change(Control c) {
        selected = c;
        if (c == Control.STEAM) return;
        pickFrom = Popup.NONE;
        open(c == Control.L_PAD_CLICK ? Popup.PAD : Popup.PICK);
    }

    private void choose(String action) {
        editor.set(selected, action);
        open(pickFrom);
    }

    private Rect rightPanel(int w, int h) {
        return new Rect(f.right() - w - 4, f.top() + 2, w, Math.min(h, f.footer() - f.top() - 4));
    }

    private void pickBox() {
        Rect p = panel = rightPanel(Math.min(300, f.w() - 20), 175);
        String now = TactileClient.config().action(selected);
        int cw = (p.w - 14) / 2;
        for (int col = 0; col < ACTIONS.size(); col++) {
            int x = p.x + 6 + col * (cw + 2), y = p.y + 17;
            for (Group group : ACTIONS.get(col)) {
                y += 11; // the group's name, drawn with the box
                for (Action a : group.actions) {
                    ActionCell cell = cell(new ActionCell(x, y, cw, 12, a.id(), a.id().equals(now)));
                    if (a.id().equals(now) || wantFocus == null) wantFocus = cell;
                    y += 13;
                }
                y += 3;
            }
        }
        int y = p.y + p.h - 18;
        Tile none = cell(new Tile(p.x + 6, y, 86, 14, Actions.name(Action.NONE.id()), () -> choose(Action.NONE.id())));
        if (Action.isNone(now)) wantFocus = none;
        cell(new Tile(p.x + 94, y, p.w - 100, 14, t("more"), () -> open(Popup.MORE)));
    }

    private void moreBox() {
        Rect p = panel = rightPanel(Math.min(300, f.w() - 20), 400);
        list = addRenderableWidget(new SectionList(minecraft, p.w - 2));
        String now = TactileClient.config().action(selected);
        if (Parked.on) {
            list.header(Component.translatable("tactile_controller.picker.tactile"));
            for (Action a : List.of(Action.RADIAL_MENU, Action.GYRO_TOGGLE, Action.GYRO_HOLD)) more(a.id(), null, now);
        }
        var categories = Actions.keyBindings();
        // Mods first: Minecraft's own keys mostly have a place on the first page already.
        for (boolean mods : new boolean[]{true, false}) {
            for (var category : categories.entrySet()) {
                if (mods == category.getKey().id().getNamespace().equals("minecraft")) continue;
                list.header(mods ? category.getKey().label() : t("minecraft_group", category.getKey().label()));
                boolean first = true;
                for (KeyMapping k : category.getValue()) {
                    Rows.Row row = more(Action.key(k.getName()), k.isUnbound() ? null : t("key", k.getTranslatedKeyMessage()), now);
                    if (first) firsts.add(row);
                    first = false;
                }
            }
        }
        if (wantFocus == null && !firsts.isEmpty()) wantFocus = firsts.getFirst();
        list.updateSizeAndPosition(p.w - 2, p.h - 20, p.x + 1, p.y + 18);
    }

    private Rows.Row more(String id, @Nullable Component note, String now) {
        Rows.Link row = new Rows.Link(Actions.name(id), note, () -> choose(id));
        row.marked = id.equals(now);
        if (row.marked) wantFocus = row;
        list.row(row);
        return row;
    }

    private void layoutsBox(TactileConfig c) {
        Rect p = panel = rightPanel(Math.min(236, f.w() - 20), 175);
        Presets.Layout layout = Presets.Layout.of(c);
        Presets.BackButtons back = Presets.BackButtons.of(c);
        int y = p.y + 14;
        for (Presets.Layout l : List.of(Presets.Layout.STANDARD, Presets.Layout.SNEAK_ON_B)) {
            String key = "tactile_controller.preset." + l.name().toLowerCase(Locale.ROOT);
            Tile tile = cell(new Tile(p.x + 5, y, p.w - 10, 21, Component.translatable(key), () -> {
                editor.apply(l);
                refresh();
            }).about(Component.translatable(key + ".about")).ticked(l == layout));
            if (l == layout || wantFocus == null) wantFocus = tile;
            y += 23;
        }
        y += 13;
        for (Presets.BackButtons b : List.of(Presets.BackButtons.NONE, Presets.BackButtons.JUMP_AND_SNEAK, Presets.BackButtons.HOTBAR)) {
            String key = "tactile_controller.back_preset." + b.name().toLowerCase(Locale.ROOT);
            cell(new Tile(p.x + 5, y, p.w - 10, 21, Component.translatable(key), () -> {
                editor.apply(b);
                refresh();
            }).about(Component.translatable(key + ".about")).ticked(b == back));
            y += 23;
        }
        cell(new Tile(p.x + 5, p.y + p.h - 20, p.w - 10, 16, t("reset_all"), () -> {
            editor.resetAll();
            refresh();
        }));
    }

    private void padBox(TactileConfig c) {
        int w = Math.min(250, f.w() - 20);
        Rect p = panel = new Rect(f.right() - w - 4, f.top() + (f.footer() - f.top() - 88) / 2, w, 88);
        int y = p.y + 18;
        wantFocus = padRow(new Rows.Choice<>(t("pad.slide"), List.of(true, false), c.trackpads.hotbarStrip,
                on -> on ? t("pad.slide.hotbar") : Actions.name(Action.NONE.id()), editor::setStrip), y);
        var length = padRow(new Rows.Choice<>(t("pad.length"), List.of(SlideLength.values()), SlideLength.nearest(c.trackpads.stripSpacing),
                v -> t("pad.length." + v.name().toLowerCase(Locale.ROOT)), v -> editor.setStripSpacing(v.spacing)), y + 22);
        var press = padRow(new Rows.Link(t("pad.press"), Actions.name(c.action(Control.L_PAD_CLICK)), () -> {
            pickFrom = Popup.PAD;
            open(Popup.PICK);
        }), y + 44);
        // Back from choosing what a press does, the highlight stays on that row.
        if (pickFrom == Popup.PAD) wantFocus = press;
        pickFrom = Popup.NONE;
    }

    private <T extends Rows.Row> T padRow(T row, int y) {
        row.setRectangle(panel.w - 10, Rows.HEIGHT, panel.x + 5, y);
        return cell(row);
    }

    private void leaveBox() {
        boolean one = editor.missingNow().size() == 1;
        int w = Math.min(250, f.w() - 20), h = 92;
        Rect p = panel = new Rect(f.x() + (f.w() - w) / 2, f.top() + (f.footer() - f.top() - h) / 2, w, h);
        wantFocus = cell(new Tile(p.x + 8, p.y + 38, w - 16, 20, t("leave.back"), () -> open(Popup.NONE)).centred());
        cell(new Tile(p.x + 8, p.y + 62, w - 16, 20, t(one ? "leave.anyway_one" : "leave.anyway"), this::leave).centred());
    }

    // ---- the footer

    /** The last change left something with no button, and there's room in the footer to say so. */
    private boolean barShown() {
        return !editor.lost().isEmpty() && canEdit();
    }

    /** Whether Undo works here: on the page and in the boxes that make changes themselves. */
    private boolean canEdit() {
        return popup == Popup.NONE || popup == Popup.PAD || popup == Popup.LAYOUTS;
    }

    private Component barText() {
        // A mod's key can have a long name; the buttons after it still need room.
        String first = Ui.fit(font, Actions.name(editor.lost().getFirst()).getString(), 100);
        int more = editor.lost().size() - 1;
        return more == 0 ? t("lost", first) : t("lost_more", first, more);
    }

    /** Room for the bar's text, before Undo and the way out. */
    private int barW() {
        int buttons = 0;
        for (FooterButton b : footer) buttons += b.getWidth() + 6;
        return done.getX() - buttons - 10 - f.x() - 18;
    }

    private void layoutFooter() {
        String now = popup + "/" + barShown() + "/" + editor.canUndo() + "/" + (popup == Popup.NONE ? hintForFocus() : "");
        if (now.equals(footerFor)) return;
        footerFor = now;
        footer.forEach(this::removeWidget);
        footer.clear();
        if (barShown()) {
            hint("Y", t("undo"), this::undo).bright = true;
        } else if (popup == Popup.NONE) {
            String a = hintForFocus();
            if (!a.isEmpty()) hint("A", t(a), null);
            hint("X", t("find"), this::startListening);
            hint("Y", t("undo"), this::undo).active = editor.canUndo();
        } else {
            if (popup == Popup.MORE) hint("L1 R1", Component.translatable("tactile_controller.hint.category"), null);
            hint("A", t("choose"), null);
            if (popup == Popup.LAYOUTS || popup == Popup.PAD) hint("Y", t("undo"), this::undo).active = editor.canUndo();
        }
        if (popup != Popup.NONE) hint("B", Component.translatable("tactile_controller.hint.back"), this::onClose);
        int x = f.x() + 10 + (barShown() ? 8 + Math.min(font.width(barText()), barW()) + 10 : 0);
        for (FooterButton b : footer) {
            b.setPosition(x, f.footerButtonY());
            x += b.getWidth() + 6;
            addRenderableWidget(b);
        }
    }

    private String hintForFocus() {
        if (getFocused() == done) return "";
        return getFocused() == rows.get(Control.STEAM) ? "steam_fixed" : getFocused() == layoutButton ? "choose" : "change";
    }

    private FooterButton hint(String key, Component label, @Nullable Runnable action) {
        FooterButton b = new FooterButton(key, label, false, action);
        footer.add(b);
        return b;
    }

    // ---- the buttons that work anywhere on the page

    private void undo() {
        if (!canEdit() || !editor.canUndo()) return;
        editor.undo();
        refresh();
        TactileClient.slotTick();
    }

    /** Y. */
    @Override
    public void secondaryAction() {
        undo();
    }

    /** X. */
    @Override
    public boolean resetSelected() {
        if (popup == Popup.NONE) startListening();
        return true;
    }

    /** L1 and R1: through the groups of the long list. */
    @Override
    public void switchTab(int direction) {
        if (popup != Popup.MORE || firsts.isEmpty()) return;
        int at = 0, here = list.focusedWidget() instanceof Rows.Row r ? indexOf(r) : 0;
        for (int i = 0; i < firsts.size(); i++) if (indexOf(firsts.get(i)) <= here) at = i;
        list.focusBelowHeader(firsts.get(Math.floorMod(at + direction, firsts.size())));
        setFocused(list);
        TactileClient.slotTick();
    }

    private int indexOf(Rows.Row r) {
        var all = list.children();
        for (int i = 0; i < all.size(); i++) if (all.get(i).children().contains(r)) return i;
        return -1;
    }

    // ---- press to find

    public void startListening() {
        if (popup != Popup.NONE) return;
        listening = true;
        listenStartedMs = Util.getMillis();
        listenBaseline = TactileClient.liveState();
    }

    /** True while waiting for a press; the menu controls stand aside so any button can be found. */
    public boolean isListening() {
        return listening;
    }

    /** Whether a Steam press now is one being found, not one to open the quick menu. */
    public boolean ownsSteam() {
        return listening || Util.getMillis() - listenEndedMs < STEAM_GRACE_MS;
    }

    private void stopListening() {
        listening = false;
        listenEndedMs = Util.getMillis();
    }

    /** Called every frame while listening, with the live controller state. */
    public void listenFrame(ControllerState s) {
        float threshold = TactileClient.config().triggerThreshold;
        for (Control c : Control.values()) {
            if (!rows.containsKey(c)) continue;
            if (c.isDown(s, threshold) && !c.isDown(listenBaseline, threshold)) {
                stopListening();
                selected = c;
                setFocused(rows.get(c));
                TactileClient.slotTick();
                return;
            }
        }
        listenBaseline = s;
    }

    // ---- moving the highlight

    @Override
    public boolean keyPressed(KeyEvent event) {
        ScreenDirection dir = event.isUp() ? ScreenDirection.UP : event.isDown() ? ScreenDirection.DOWN
                : event.isLeft() ? ScreenDirection.LEFT : event.isRight() ? ScreenDirection.RIGHT : null;
        if (listening) {
            if (event.isEscape()) stopListening();
            return true;
        }
        if (dir == null) return super.keyPressed(event);
        if (popup == Popup.MORE) {
            ComponentPath path = nextFocusPath(new FocusNavigationEvent.ArrowNavigation(dir));
            if (path != null && !(path.leafComponent() instanceof FooterButton)) changeFocus(path);
            return true;
        }
        if (popup == Popup.NONE) {
            AbstractWidget next = neighbour(dir);
            if (next != null) setFocused(next);
            return true;
        }
        // A choice takes left and right itself.
        if ((event.isLeft() || event.isRight()) && getFocused() instanceof Rows.Choice<?> row) return row.keyPressed(event);
        AbstractWidget next = getFocused() instanceof AbstractWidget w && cells.contains(w) ? nearest(w, dir) : wantFocus;
        if (next != null) setFocused(next);
        return true;
    }

    /** The page's own map: down each side, across to Steam from the bottom, Layout on top and the way out below. */
    private @Nullable AbstractWidget neighbour(ScreenDirection dir) {
        boolean up = dir == ScreenDirection.UP, down = dir == ScreenDirection.DOWN;
        boolean toLeft = dir == ScreenDirection.LEFT, toRight = dir == ScreenDirection.RIGHT;
        Object at = getFocused();
        if (at == layoutButton) return down ? rows.get(RIGHT.getFirst()) : toLeft ? rows.get(LEFT.getFirst()) : null;
        if (at == done) return up || toLeft ? rows.get(selected) : null;
        if (!(at instanceof ControlRow row)) return rows.get(selected);
        Control c = row.control;
        if (c == Control.STEAM || c == Control.QAM) {
            int i = c == Control.STEAM ? STEAM_ROW : QAM_ROW;
            if (toLeft) return rows.get(LEFT.get(i));
            if (toRight) return rows.get(RIGHT.get(i));
            if (c == Control.STEAM) return rows.get(up ? LEFT.get(i - 1) : Control.QAM);
            return up ? rows.get(Control.STEAM) : done;
        }
        boolean onLeft = LEFT.contains(c);
        List<Control> side = onLeft ? LEFT : RIGHT;
        int i = side.indexOf(c);
        if (up) return i == 0 ? layoutButton : rows.get(side.get(i - 1));
        if (down) return i == side.size() - 1 ? done : rows.get(side.get(i + 1));
        if (onLeft ? toLeft : toRight) return null;
        if (i == STEAM_ROW) return rows.get(Control.STEAM);
        if (i == QAM_ROW) return rows.get(Control.QAM);
        return rows.get((onLeft ? RIGHT : LEFT).get(i));
    }

    /** The closest cell in a direction, favouring ones straight ahead. */
    private @Nullable AbstractWidget nearest(AbstractWidget from, ScreenDirection dir) {
        AbstractWidget best = null;
        double bestCost = Double.MAX_VALUE;
        for (AbstractWidget w : cells) {
            // Left edges, so a wide button under two columns is straight below both.
            double dy = w.getY() + w.getHeight() / 2.0 - from.getY() - from.getHeight() / 2.0;
            double gapX = Math.max(0, Math.max(w.getX() - from.getRight(), from.getX() - w.getRight()));
            double along = switch (dir) {
                case UP -> -dy;
                case DOWN -> dy;
                case LEFT -> from.getX() - w.getRight() + 1;
                case RIGHT -> w.getX() - from.getRight() + 1;
            };
            if (w == from || along <= 0) continue;
            boolean vertical = dir == ScreenDirection.UP || dir == ScreenDirection.DOWN;
            double cost = along + (vertical ? gapX * 20 : Math.abs(dy)) * 2.5;
            if (cost < bestCost) {
                bestCost = cost;
                best = w;
            }
        }
        return best;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (listening) {
            stopListening();
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (popup != Popup.NONE) {
            if (panel.contains(event.x(), event.y()) || event.y() >= f.footer()) return false;
            onClose();
            return true;
        }
        Control c = ControllerArt.controlAt(art(), event.x(), event.y());
        if (c == null || !rows.containsKey(c)) return false;
        change(c);
        return true;
    }

    // ---- leaving

    /** B, Esc, Menu and the button for it: closes the open box, or the page once nothing important is missing. */
    @Override
    public void onClose() {
        if (listening) {
            stopListening();
        } else if (popup == Popup.MORE) {
            open(Popup.PICK);
        } else if (popup == Popup.PICK) {
            open(pickFrom);
        } else if (popup != Popup.NONE) {
            open(Popup.NONE);
        } else if (!editor.missingNow().isEmpty()) {
            open(Popup.LEAVE);
        } else {
            leave();
        }
    }

    private void leave() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        TactileClient.saveConfig();
    }

    // ---- drawing

    private ControllerArt.Placement art() {
        int x = f.x() + 4 + colW + 5;
        int y = f.top() + 6;
        return ControllerArt.fit(ControllerArt.viewOf(selected), x, y, f.right() - 4 - colW - 5 - x,
                rowY(STEAM_ROW) - 16 - y, 1.2);
    }

    @Override
    public void tick() {
        if (listening && Util.getMillis() - listenStartedMs > LISTEN_MS) stopListening();
        if (getFocused() instanceof ControlRow row) selected = row.control;
        layoutFooter();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        if (getFocused() instanceof ControlRow row) selected = row.control;
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        f.draw(g, font, title, f.right());
        ControllerArt.Placement art = art();
        ControllerArt.draw(g, art, TactileClient.liveState(), selected, null);
        if (art.view() == View.BACK) {
            g.centeredText(font, Ui.fit(font, t("from_behind").getString(), f.w() - 2 * colW - 16), f.x() + f.w() / 2, rowY(STEAM_ROW) - 12, Ui.TEXT_DIM);
        } else {
            leader(g, art);
        }
        if (popup != Popup.NONE) {
            // The page behind a box is only a picture of itself.
            rows.values().forEach(r -> r.draw(g, false));
            layoutButton.draw(g, false);
            g.nextStratum();
            g.fill(f.x() + 1, f.top(), f.right() - 1, f.footer(), popup == Popup.LEAVE ? 0xA0000000 : Ui.SHADE);
            drawPanel(g);
        }
        if (barShown()) {
            g.fill(f.x() + 1, f.footer() + 1, f.right() - 1, f.y() + f.h() - 1, 0xFF33291A);
            g.text(font, "!", f.x() + 10, f.footer() + 9, Ui.WARNING, false);
            g.text(font, Ui.fit(font, barText().getString(), barW()), f.x() + 18, f.footer() + 9, Ui.TEXT, false);
        }
    }

    /** A line from the highlighted row to its part of the drawing. */
    private void leader(GuiGraphicsExtractor g, ControllerArt.Placement art) {
        ControllerDiagram.Part part = ControllerDiagram.byControl(selected);
        ControlRow row = rows.get(selected);
        boolean left = LEFT.contains(selected);
        if (part == null || row == null || (!left && !RIGHT.contains(selected))) return;
        var b = part.bounds();
        int py = (int) Math.round(art.y() + b.centerY() * art.scale());
        int px = (int) Math.round(art.x() + (left ? b.x() - 3 : b.right() + 3) * art.scale());
        int rx = left ? row.getRight() : row.getX(), ry = row.getY() + row.getHeight() / 2;
        int mid = left ? rx + 2 : rx - 3;
        g.fill(Math.min(px, mid), py, Math.max(px, mid + 1), py + 1, Ui.SELECTED);
        g.fill(mid, Math.min(py, ry), mid + 1, Math.max(py, ry) + 1, Ui.SELECTED);
        g.fill(Math.min(mid, rx), ry, Math.max(mid, rx), ry + 1, Ui.SELECTED);
    }

    private void drawPanel(GuiGraphicsExtractor g) {
        Rect p = panel;
        Ui.rounded(g, p.x - 1, p.y - 1, p.w + 2, p.h + 2, Ui.FRAME_EDGE);
        Ui.rounded(g, p.x, p.y, p.w, p.h, Ui.BOX);
        switch (popup) {
            case PICK, MORE -> {
                Component question = t("what", fullName(selected));
                g.text(font, question, p.x + 8, p.y + 5, Ui.TEXT, false);
                String now = TactileClient.config().action(selected);
                if (popup == Popup.PICK && !Action.isNone(now) && cells.stream().noneMatch(w -> w instanceof ActionCell a && a.now)) {
                    // Set to something from the long list: say what, since nothing here is ticked.
                    int room = p.w - 24 - font.width(question);
                    String s = Ui.fit(font, t("now_is", Actions.name(now)).getString(), room);
                    g.text(font, s, p.x + p.w - 8 - font.width(s), p.y + 5, Ui.SELECTED, false);
                }
                if (popup == Popup.PICK) groupNames(g, p);
            }
            case LAYOUTS -> {
                g.text(font, t("layouts.buttons"), p.x + 7, p.y + 4, Ui.LABEL_NAME, false);
                g.text(font, t("layouts.back"), p.x + 7, p.y + 63, Ui.LABEL_NAME, false);
            }
            case PAD -> g.text(font, t("left_pad"), p.x + 8, p.y + 6, Ui.TEXT, false);
            case LEAVE -> {
                int cx = p.x + p.w / 2;
                List<String> names = editor.missingNow().stream().map(a -> Actions.name(a).getString()).toList();
                if (names.size() == 1) {
                    g.centeredText(font, t("lost", names.getFirst()), cx, p.y + 16, Ui.TEXT);
                    return;
                }
                g.centeredText(font, t("leave.missing"), cx, p.y + 9, Ui.TEXT_DIM);
                g.centeredText(font, Component.literal(Ui.fit(font, String.join(", ", names), p.w - 12)), cx, p.y + 22, Ui.TEXT);
            }
            default -> {
            }
        }
    }

    private void groupNames(GuiGraphicsExtractor g, Rect p) {
        int cw = (p.w - 14) / 2;
        for (int col = 0; col < ACTIONS.size(); col++) {
            int y = p.y + 17;
            for (Group group : ACTIONS.get(col)) {
                g.text(font, t("group." + group.name), p.x + 8 + col * (cw + 2), y + 2, Ui.LABEL_NAME, false);
                y += 14 + group.actions.size() * 13;
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        if (!listening) return;
        g.nextStratum();
        g.fill(f.x() + 1, f.y() + 1, f.right() - 1, f.y() + f.h() - 1, 0xB0000000);
        int textW = Math.max(font.width(t("listening")), font.width(t("listening.about")));
        int w = Math.min(Math.max(250, textW + 20), f.w() - 20), h = 60, x = (width - w) / 2, y = (height - h) / 2;
        Ui.frame(g, x, y, w, h);
        long left = (LISTEN_MS - (Util.getMillis() - listenStartedMs) + 999) / 1000;
        g.centeredText(font, t("listening"), width / 2, y + 11, Ui.TEXT);
        g.centeredText(font, Ui.fit(font, t("listening.about").getString(), w - 12), width / 2, y + 25, Ui.TEXT_DIM);
        g.centeredText(font, t("listening.closes", Math.max(1, left)), width / 2, y + 42, Ui.TEXT_DIM);
    }

    // ---- widgets

    /** A button that draws itself in Tactile's style and can also be drawn as part of the page behind a box. */
    private abstract static class Drawn extends AbstractButton {
        private final @Nullable Runnable action;

        Drawn(int x, int y, int w, int h, Component label, @Nullable Runnable action) {
            super(x, y, w, h, label);
            this.action = action;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (action != null) action.run();
        }

        abstract void draw(GuiGraphicsExtractor g, boolean live);

        boolean hot(boolean live) {
            return live && active && (isHovered() || Ui.showFocus(this));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g) {
            draw(g, true);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }

        static Font font() {
            return Minecraft.getInstance().font;
        }
    }

    /** One button of the controller and what it does. */
    private final class ControlRow extends Drawn {
        final Control control;
        private final boolean right;

        ControlRow(Control control, int x, int y, int w, int h, boolean right) {
            super(x, y, w, h, Component.empty(), () -> change(control));
            this.control = control;
            this.right = right;
            setMessage(Component.literal(fullName(control).getString() + ": " + does(control).getString()));
        }

        @Override
        void draw(GuiGraphicsExtractor g, boolean live) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), ty = y + (h - 8) / 2;
            boolean mine = control == selected;
            Ui.control(g, x, y, w, h, mine || hot(live) ? Ui.ROW_HOT : Ui.ROW);
            String key = cap(control);
            int kw = font().width(key) + 6;
            Ui.key(g, font(), right ? x + w - 3 - kw : x + 3, ty, key);
            if (mine && (!live || getFocusedRow() == this || getFocusedRow() == null)) Ui.roundedOutline(g, x, y, w, h, Ui.SELECTED);
            String text = Ui.fit(font(), does(control).getString(), w - kw - 13);
            boolean dim = control == Control.STEAM || text.equals(Actions.name(Action.NONE.id()).getString());
            g.text(font(), text, right ? x + w - kw - 8 - font().width(text) : x + kw + 8, ty, dim ? Ui.TEXT_DIM : Ui.TEXT, false);
        }
    }

    /** The row in focus, or null when focus is on something else, such as Layout or Done. */
    private @Nullable ControlRow getFocusedRow() {
        return getFocused() instanceof ControlRow row ? row : null;
    }

    /** An action on the first page of the list, with the buttons it's on now. */
    private final class ActionCell extends Drawn {
        private final String action;
        private final boolean now;

        ActionCell(int x, int y, int w, int h, String action, boolean now) {
            super(x, y, w, h, Actions.name(action), () -> choose(action));
            this.action = action;
            this.now = now;
        }

        @Override
        void draw(GuiGraphicsExtractor g, boolean live) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            Ui.control(g, x, y, w, h, hot(live) ? Ui.ROW_HOT : Ui.ROW);
            int capsX = x + w - 2;
            List<Control> on = editor.on(action);
            for (int i = Math.min(2, on.size()) - 1; i >= 0; i--) {
                String key = cap(on.get(i));
                capsX -= font().width(key) + 6;
                Ui.key(g, font(), capsX, y + 2, key);
                capsX -= 2;
            }
            if (Ui.showFocus(this)) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
            String text = Ui.fit(font(), getMessage().getString(), capsX - x - 8);
            g.text(font(), text, x + 6, y + 2, Ui.TEXT, false);
            int after = x + 6 + font().width(text) + 4;
            if (now && after + Ui.nowWidth(font()) < capsX) {
                Ui.now(g, font(), after, y + 2);
            } else if (now) {
                g.fill(x, y + 1, x + 2, y + h - 1, Ui.SELECTED);
            }
        }
    }

    /** A flat button, with a line about what it does under its name when there's something to say. */
    private static final class Tile extends Drawn {
        private @Nullable Component about;
        private boolean ticked, arrow, centred;

        Tile(int x, int y, int w, int h, Component label, Runnable action) {
            super(x, y, w, h, label, action);
        }

        Tile about(Component text) {
            about = text;
            return this;
        }

        Tile ticked(boolean on) {
            ticked = on;
            return this;
        }

        Tile arrow() {
            arrow = true;
            return this;
        }

        Tile centred() {
            centred = true;
            return this;
        }

        @Override
        void draw(GuiGraphicsExtractor g, boolean live) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            Ui.control(g, x, y, w, h, about != null ? (hot(live) ? Ui.ROW_HOT : Ui.ROW) : hot(live) ? Ui.CONTROL_HOT : Ui.CONTROL);
            if (live && Ui.showFocus(this)) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
            if (ticked) Ui.tickMark(g, x + w - 14, y + (h - 8) / 2);
            if (about != null) {
                g.text(font(), getMessage(), x + 6, y + 2, Ui.TEXT, false);
                g.text(font(), Ui.fit(font(), about.getString(), w - (ticked ? 24 : 10)), x + 6, y + 11, Ui.TEXT_DIM, false);
                return;
            }
            String text = Ui.fit(font(), getMessage().getString(), w - (arrow ? 18 : 6));
            int tx = arrow ? x + 6 : x + (w - font().width(text)) / 2;
            g.text(font(), text, tx, y + (h - 8) / 2, Ui.TEXT, false);
            if (arrow) g.text(font(), Ui.asIs("›"), x + w - 9, y + (h - 8) / 2, Ui.TEXT_DIM, false);
        }
    }

    /** A controller hint in the footer that the mouse can press too. */
    private static final class FooterButton extends Drawn {
        private final String key;
        private final boolean primary;
        private final boolean pressable;
        /** Stands out from the ordinary hints: an offer, not a reminder. */
        boolean bright;

        FooterButton(String key, Component label, boolean primary, @Nullable Runnable action) {
            super(0, 0, font().width(key) + 6 + 4 + font().width(label) + (primary ? 12 : 4), 16, label, action);
            this.key = key;
            this.primary = primary;
            this.pressable = action != null;
        }

        @Override
        void draw(GuiGraphicsExtractor g, boolean live) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), ty = y + 4;
            boolean hot = pressable && hot(live);
            if (primary) {
                Ui.control(g, x, y, w, h, hot ? Ui.PRIMARY_HOT : Ui.PRIMARY);
                if (Ui.showFocus(this)) Ui.roundedOutline(g, x, y, w, h, Ui.ACCENT);
                x += 4;
            }
            int kw = Ui.key(g, font(), x, ty, key);
            // Nothing to do yet, such as Undo before any change: key and name both fade.
            if (!active) Ui.rounded(g, x, ty - 2, kw, 12, Ui.FADE);
            g.text(font(), getMessage(), x + kw + 4, ty, !active ? Ui.OFF : primary || bright || hot ? Ui.TEXT : Ui.TEXT_DIM, false);
        }
    }
}
