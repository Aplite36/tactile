package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The full list of things a button can do: Tactile's own actions first, then every key binding
 * (Minecraft's and any mod's) under its category. LB and RB jump between categories.
 */
public final class ActionPickerScreen extends Screen implements TabSwitcher {
    private final Screen parent;
    private final String current;
    private final Consumer<String> onPick;
    private Frame f;
    private SectionList list;
    /** The first row of each category, for LB and RB. */
    private final List<Rows.Row> firsts = new ArrayList<>();

    public ActionPickerScreen(Screen parent, Component forWhat, String current, Consumer<String> onPick) {
        super(Component.translatable("tactile_controller.picker.title", forWhat));
        this.parent = parent;
        this.current = current;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        f = Frame.of(width, height);
        list = addRenderableWidget(new SectionList(minecraft, f.w() - 2));
        firsts.clear();
        Rows.Row focus = null;

        list.header(Component.translatable("tactile_controller.picker.tactile"));
        boolean first = true;
        for (String id : Actions.BUILTINS) {
            Rows.Row row = add(id, null);
            if (first) firsts.add(row);
            first = false;
            if (id.equals(current)) focus = row;
        }
        for (var cat : Actions.keyBindings().entrySet()) {
            list.header(cat.getKey().label());
            first = true;
            for (KeyMapping k : cat.getValue()) {
                String id = Action.key(k.getName());
                Rows.Row row = add(id, k.isUnbound() ? null : k.getTranslatedKeyMessage());
                if (first) firsts.add(row);
                first = false;
                if (id.equals(current)) focus = row;
            }
        }
        list.updateSizeAndPosition(f.w() - 2, f.footer() - f.top(), f.x() + 1, f.top());
        addRenderableWidget(new FlatButton(Ui.wayOut(parent), this::onClose)
                .at(f.footerButtonX(66), f.footerButtonY(), 66, 16));
        Rows.Row start = focus != null ? focus : firsts.getFirst();
        list.focus(start);
        setFocused(list);
    }

    private Rows.Row add(String id, Component note) {
        Rows.Link row = new Rows.Link(Actions.name(id), note, () -> pick(id));
        row.marked = id.equals(current);
        list.row(row);
        return row;
    }

    private void pick(String id) {
        onPick.accept(id);
        onClose();
    }

    @Override
    public void switchTab(int direction) {
        if (firsts.isEmpty()) return;
        int at = 0;
        if (list.focusedWidget() instanceof Rows.Row r) {
            // The category the focused row is in: the last first-row at or above it.
            int idx = indexOf(r);
            for (int i = 0; i < firsts.size(); i++) if (indexOf(firsts.get(i)) <= idx) at = i;
        }
        Rows.Row to = firsts.get(Math.floorMod(at + direction, firsts.size()));
        list.focus(to);
        setFocused(list);
        TactileClient.slotTick();
    }

    private int indexOf(Rows.Row r) {
        var rows = list.children();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).children().contains(r)) return i;
        return -1;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        f.draw(g, font, title, f.footerButtonX(66),
                Ui.hint("L1", "R1", Component.translatable("tactile_controller.hint.category").getString()),
                Ui.hint("A", Component.translatable("tactile_controller.controls.choose").getString()),
                Ui.hint("B", Ui.wayOut(parent).getString()));
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
