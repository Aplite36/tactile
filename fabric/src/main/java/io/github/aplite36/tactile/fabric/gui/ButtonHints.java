package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.compat.ContainerParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import io.github.aplite36.tactile.fabric.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.CrafterSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Button hints at the bottom left, drawn with the controller's own button pictures, like
 * "[A] Take  [Y] Quick move  [B] Exit". In inventories they follow what you're doing. While
 * playing (if turned on) they show what the main buttons are bound to, at the bottom right or left.
 */
public final class ButtonHints {
    private static final int ICON_H = 12, GAP = 3, SPACING = 9, MARGIN = 5;
    /** One line to the next: each background is ICON_H + 4 tall, so this leaves a 1 px gap. */
    private static final int LINE_STEP = ICON_H + 5;

    /** How far the hints can move down and still be on the screen, background included. */
    private static final int LOWER = MARGIN - 2;
    /** The Other Players panel, frame included: it reaches down to the hints. */
    private static final int SOCIAL_PANEL_W = 236;
    /** The credits start this far left of the middle. */
    private static final int CREDITS_LEFT = 128;
    /** The off-hand slot beside the hotbar, with the gap between them. */
    private static final int OFFHAND_W = 29, OFFHAND_H = 22;

    private ButtonHints() {
    }

    private record Hint(String icon, Component label) {
    }

    public static Identifier icon(String name) {
        return Ui.sprite("prompt/" + name);
    }

    private static int iconWidth(String name) {
        return switch (name) {
            case "lb", "rb" -> 15;
            case "lt", "rt" -> 14;
            default -> 12;
        };
    }

    private static Component t(String key) {
        return Component.translatable("tactile_controller.hints." + key);
    }

    /** For tests: the hints a screen shows now, like "a Select". A button with no label is just its name. */
    public static List<String> shown(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        return describe(forScreen(screen, mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())));
    }

    /** For tests: the same for the in-game hints. */
    public static List<String> shownInGame() {
        return describe(hudHints());
    }

    private static List<String> describe(List<Hint> hints) {
        return hints.stream().map(h -> (h.icon() + " " + h.label().getString()).strip()).toList();
    }

    /** Hints for a menu or inventory. Empty for Tactile's own screens, which have their own. */
    private static List<Hint> forScreen(Screen screen, double mx, double my) {
        List<Hint> out = new ArrayList<>();
        if (screen instanceof AbstractContainerScreen<?> container) {
            ItemStack carried = container.getMenu().getCarried();
            Slot hovered = slotAt(container, mx, my);
            boolean overItem = hovered != null && hovered.hasItem();
            if (hovered == null && TactileClient.pointsAtWidget(mx, my)) {
                out.add(new Hint("a", t("select")));
            } else if (screen instanceof CreativeModeInventoryScreen && hovered != null && !isInventoryTab()) {
                addCreative(out, carried, hovered);
            } else if (carried.isEmpty()) {
                if (overItem) {
                    out.add(new Hint("a", t("take")));
                    var bundle = hovered.getItem().get(DataComponents.BUNDLE_CONTENTS);
                    if (bundle != null && !bundle.isEmpty()) out.add(new Hint("x", t("take_out")));
                    // The result of a recipe only comes out whole.
                    if (hovered.getItem().getCount() > 1 && hovered.allowModification(Minecraft.getInstance().player)) out.add(new Hint("x", t("take_half")));
                    out.add(new Hint("y", t("quick_move")));
                } else if (hovered instanceof CrafterSlot && container.getMenu() instanceof CrafterMenu crafter) {
                    out.add(new Hint("a", t(crafter.isSlotDisabled(hovered.index) ? "slot_on" : "slot_off")));
                }
            } else if (hovered != null) {
                addCarrying(out, carried, hovered.getItem());
            } else if (ContainerParts.isOutside(container, mx, my)) {
                // Clicking out here throws the stack on the ground.
                out.add(new Hint("a", t("drop")));
                if (carried.getCount() > 1) out.add(new Hint("x", t("drop_one")));
            }
            if (TactileClient.hasTabs()) addTabs(out);
            out.add(new Hint("b", t("exit")));
        } else if (screen instanceof KeyBindsScreen keyBinds && keyBinds.selectedKey != null) {
            // Waiting for a key: any button calls it off.
            out.add(new Hint("b", t("cancel")));
        } else {
            if (screen instanceof AdvancementsScreen) {
                addTabs(out);
                out.add(new Hint("lstick", t("move")));
            } else {
                // The credits and loading screens have nothing to select, nor does the death screen at first.
                if (screen.children().stream().anyMatch(c -> !(c instanceof AbstractWidget w) || w.active) || TactileClient.pointerOnly()) out.add(new Hint("a", t(ChatKeyboard.typesOnA(screen) ? "type" : "select")));
                if (screen instanceof WinScreen) out.add(new Hint("a", t("speed_up")));
                if (TactileClient.hasTabs()) addTabs(out);
            }
            if (screen instanceof BookViewScreen || screen instanceof BookEditScreen) {
                out.add(new Hint("lb", Component.empty()));
                out.add(new Hint("rb", t("pages")));
            }
            if (canGoBack(screen)) out.add(new Hint("b", t("back")));
        }
        return out;
    }

    /** Holding a stack over a slot. Over a different item every button swaps the two, unless one is a bundle. */
    private static void addCarrying(List<Hint> out, ItemStack carried, ItemStack there) {
        if (there.isEmpty() || ItemStack.isSameItemSameComponents(carried, there)) {
            out.add(new Hint("a", t("place")));
            var bundle = carried.get(DataComponents.BUNDLE_CONTENTS);
            out.add(new Hint("x", t(bundle != null && !bundle.isEmpty() ? "take_out" : "place_one")));
            if (carried.getCount() > 1) out.add(new Hint("rt", t("spread")));
        } else if ((carried.has(DataComponents.BUNDLE_CONTENTS) && BundleContents.canItemBeInBundle(there))
                || (there.has(DataComponents.BUNDLE_CONTENTS) && BundleContents.canItemBeInBundle(carried))) {
            if (!TactileClient.BUNDLE_BUTTON.equals("a")) out.add(new Hint("a", t("swap")));
            out.add(new Hint(TactileClient.BUNDLE_BUTTON, t("add_to_bundle")));
        } else {
            out.add(new Hint("a", t("swap")));
        }
    }

    private static boolean isInventoryTab() {
        return TactileClient.loader().creativeTab((CreativeModeInventoryScreen) Minecraft.getInstance().gui.screen()).getType() == CreativeModeTab.Type.INVENTORY;
    }

    /** The item lists in creative: taking doesn't use anything up, and putting something down there deletes it. */
    private static void addCreative(List<Hint> out, ItemStack carried, Slot slot) {
        ItemStack there = slot.getItem();
        if (slot.container instanceof Inventory) {
            if (!carried.isEmpty()) {
                addCarrying(out, carried, there);
            } else if (!there.isEmpty()) {
                out.add(new Hint("a", t("take")));
                if (there.getCount() > 1) out.add(new Hint("x", t("take_half")));
                out.add(new Hint("y", t("delete")));
            }
        } else if (carried.isEmpty()) {
            if (there.isEmpty()) return;
            out.add(new Hint("a", t("take")));
            if (there.getMaxStackSize() > 1) out.add(new Hint("y", t("take_stack")));
        } else if (ItemStack.isSameItemSameComponents(carried, there)) {
            if (carried.getCount() < carried.getMaxStackSize()) {
                out.add(new Hint("a", t("take_one_more")));
                out.add(new Hint("y", t("take_stack")));
            }
            out.add(new Hint("x", t("delete_one")));
        } else {
            out.add(new Hint("a", t("delete")));
            if (carried.getCount() > 1) out.add(new Hint("x", t("delete_one")));
        }
    }

    private static void addTabs(List<Hint> out) {
        out.add(new Hint("lb", Component.empty()));
        out.add(new Hint("rb", t("tabs")));
    }

    /** The buttons hinted at on a menu: for tests. */
    public static List<String> buttons(Screen screen) {
        return buttons(screen, -1, -1);
    }

    /** The same with the pointer somewhere: for tests. */
    public static List<String> buttons(Screen screen, double x, double y) {
        return forScreen(screen, x, y).stream().map(Hint::icon).toList();
    }

    /** Whether B does anything: some screens (death, disconnected) only have their buttons. */
    private static boolean canGoBack(Screen screen) {
        // These two turn Escape down but handle it themselves, as a no.
        return screen.shouldCloseOnEsc() || screen instanceof ConfirmScreen || screen instanceof BackupConfirmScreen;
    }

    /** The slot under a point. */
    private static Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
        for (ContainerParts.SlotBox b : ContainerParts.slots(screen)) if (b.box().contains(x, y)) return b.slot();
        return null;
    }

    /** Whether a screen is one of Tactile's, which draw their own hints. */
    public static boolean ownScreen(Screen screen) {
        return screen.getClass().getPackageName().startsWith("io.github.aplite36.tactile");
    }

    public static void drawForScreen(GuiGraphicsExtractor g, Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        List<Hint> hints = forScreen(screen, mx, my);
        Room room = room(mc.font, screen, hints);
        draw(g, hints, screen.width, room.bottom(), room.width(), false);
    }

    /** Whether REI or JEI puts its buttons along the bottom of inventories and recipes. Tests change it. */
    public static boolean itemList;
    /** The height of that row of buttons. */
    private static final int ITEM_LIST_ROW = 24;

    private static boolean recipeWindow(Screen screen) {
        String name = screen.getClass().getName();
        return name.startsWith("mezz.jei.") || name.startsWith("me.shedaniel.rei.impl.client.gui.screen.");
    }

    /** The line the hints sit on, clear of what's drawn in the corner. */
    public static int screenBottom(Screen screen) {
        // The title screen's bottom line has the game's version in this corner.
        if (screen instanceof TitleScreen) return screen.height - Minecraft.getInstance().font.lineHeight;
        if (itemList && (screen instanceof AbstractContainerScreen<?> || recipeWindow(screen))) return screen.height - ITEM_LIST_ROW;
        return screen.height;
    }

    private record Room(int width, int bottom) {
    }

    /**
     * The whole width, or the space left of an inventory window or button the hints would otherwise
     * cover. Where a hint is too wide for that space, they go above the buttons.
     */
    private static Room room(Font font, Screen screen, List<Hint> hints) {
        int width = screen.width - 2 * MARGIN, bottom = screenBottom(screen);
        Room full = new Room(width, bottom);
        if (hints.isEmpty()) return full;
        int top = stackTop(font, hints, width, bottom);
        int beside = width, above = bottom;
        if (screen instanceof AbstractContainerScreen<?>) {
            AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
            if (window.tactile$getTop() + window.tactile$getHeight() <= top) return full;
            beside = Math.min(window.tactile$getLeft(), TactileClient.leftmostWidget()) - MARGIN - 1;
        } else if (recipeWindow(screen)) {
            // JEI's recipe window has buttons down its left side.
            beside = screen.width / 5;
        } else {
            if (screen instanceof WinScreen) beside = screen.width / 2 - CREDITS_LEFT - MARGIN - 5;
            if (screen instanceof SocialInteractionsScreen) beside = (screen.width - SOCIAL_PANEL_W) / 2 - MARGIN - 5;
            for (var child : screen.children()) {
                if (child instanceof AbstractWidget w && !(child instanceof ContainerEventHandler) && w.isVisible()
                        && w.getY() + w.getHeight() > top) {
                    beside = Math.min(beside, w.getX() - MARGIN - 4);
                    above = Math.min(above, w.getY());
                }
            }
        }
        // Too narrow even one to a line: covering an inventory window's edge is better than no hints.
        for (List<Hint> line : lines(font, hints, 0)) if (width(font, line) > beside) return new Room(width, above);
        return new Room(beside, coversWidget(screen, stackTop(font, hints, beside, bottom), bottom) ? bottom + LOWER : bottom);
    }

    private static int stackTop(Font font, List<Hint> hints, int width, int bottom) {
        return bottom - MARGIN - ICON_H - 2 - (lines(font, hints, width).size() - 1) * LINE_STEP;
    }

    private static boolean coversWidget(Screen screen, int top, int bottom) {
        return screen.children().stream().anyMatch(c -> c instanceof AbstractWidget w && !(c instanceof ContainerEventHandler)
                && w.isVisible() && w.getY() + w.getHeight() > top && w.getY() + w.getHeight() <= bottom - MARGIN - ICON_H);
    }

    /** The top of the hints on a menu, background included: for tests. */
    public static int topEdge(Screen screen) {
        Font font = Minecraft.getInstance().font;
        List<Hint> hints = forScreen(screen, -1, -1);
        Room room = room(font, screen, hints);
        return stackTop(font, hints, room.width(), room.bottom());
    }

    /** While playing: what A, B, X, Y and the triggers are bound to, beside the hotbar on the chosen side. */
    public static void drawForHud(GuiGraphicsExtractor g, int width, int height) {
        List<Hint> hints = hudHints();
        draw(g, hints, width, height - (besideOffhand(hints, width) ? 0 : OFFHAND_H), hudMaxWidth(hints, width),
                TactileClient.config().menus.hudHintsSide == TactileConfig.HintSide.RIGHT);
    }

    /** How far up from the bottom of the screen the in-game hints reach, background included. */
    public static int hudHeight(int width) {
        List<Hint> hints = hudHints();
        if (hints.isEmpty()) return 0;
        int n = lines(Minecraft.getInstance().font, hints, hudMaxWidth(hints, width)).size();
        return MARGIN + ICON_H + 2 + (n - 1) * LINE_STEP + 2 + (besideOffhand(hints, width) ? 0 : OFFHAND_H);
    }

    /** How far in from the side of the screen the in-game hints reach, background included. */
    public static int hudWidth(int width) {
        Font font = Minecraft.getInstance().font;
        List<Hint> hints = hudHints();
        return hints.isEmpty() ? 0 : lines(font, hints, hudMaxWidth(hints, width)).stream().mapToInt(l -> width(font, l)).max().orElseThrow() + MARGIN + 3;
    }

    private static int hudMaxWidth(List<Hint> hints, int width) {
        return offhandInTheWay() && besideOffhand(hints, width) ? besideHotbar(width) - OFFHAND_W : besideHotbar(width);
    }

    private static int besideHotbar(int width) {
        return width / 2 - 91 - 2 * MARGIN;
    }

    /** Whether the hints fit beside the hotbar as it is now. If not, they go above the off-hand slot. */
    private static boolean besideOffhand(List<Hint> hints, int width) {
        if (!offhandInTheWay()) return true;
        int room = besideHotbar(width) - OFFHAND_W;
        return hints.stream().allMatch(h -> width(Minecraft.getInstance().font, h) <= room);
    }

    /** Whether the off-hand slot shows, on the side of the hotbar the hints are on. */
    private static boolean offhandInTheWay() {
        var player = Minecraft.getInstance().player;
        return player != null && !player.getOffhandItem().isEmpty() && (player.getMainArm() == HumanoidArm.LEFT)
                == (TactileClient.config().menus.hudHintsSide == TactileConfig.HintSide.RIGHT);
    }

    private static List<Hint> hudHints() {
        Minecraft mc = Minecraft.getInstance();
        List<Hint> out = new ArrayList<>();
        if (TactileClient.spectatorMenuOpen(mc)) {
            addBound(out, Action.HOTBAR_PREVIOUS, Component.empty());
            addBound(out, Action.HOTBAR_NEXT, t("move"));
            addBound(out, Action.PICK_BLOCK, t("select"));
            addBound(out, Action.DROP, t("close"));
            return out;
        }
        boolean spectator = mc.player != null && mc.player.isSpectator();
        TactileConfig c = TactileClient.config();
        // With these hints off, a new spectator is still told about their menu.
        if (c.menus.hudHints) for (Control control : new Control[]{Control.A, Control.B, Control.X, Control.Y, Control.LT, Control.RT}) {
            String id = c.action(control);
            // Spectators have no items to drop or swap.
            boolean idle = spectator && (id.equals(Action.DROP.id()) || id.equals(Action.SWAP_OFFHAND.id()));
            if (!Action.isNone(id) && !idle) out.add(new Hint(icon(control), Actions.name(id)));
        }
        if (spectator) {
            addBound(out, Action.HOTBAR_PREVIOUS, Component.empty());
            addBound(out, Action.HOTBAR_NEXT, t("open_menu"));
        }
        return out;
    }

    /** A hint for the first button set to an action, if there is one. */
    private static void addBound(List<Hint> out, Action action, Component label) {
        for (Control c : Control.values()) {
            if (!TactileClient.config().action(c).equals(action.id())) continue;
            out.add(new Hint(icon(c), label));
            return;
        }
    }

    private static String icon(Control c) {
        return switch (c) {
            case L3 -> "lstick_click";
            case R3 -> "rstick_click";
            case L_PAD_CLICK -> "lpad_click";
            case R_PAD_CLICK -> "rpad_click";
            default -> c.name().toLowerCase(Locale.ROOT);
        };
    }

    /** A hint with no label sits right next to the one after it, as in "[L1][R1] Tabs". */
    private static int width(Font font, Hint h) {
        String label = h.label().getString();
        return iconWidth(h.icon()) + (label.isEmpty() ? 0 : GAP + font.width(h.label()));
    }

    /** How far the hints on a menu come in from the left edge: for tests. */
    public static int rightEdge(Screen screen) {
        Font font = Minecraft.getInstance().font;
        List<Hint> hints = forScreen(screen, -1, -1);
        return lines(font, hints, room(font, screen, hints).width()).stream().mapToInt(l -> width(font, l)).max().orElse(0) + MARGIN + 3;
    }

    private static int step(Hint h) {
        return h.label().getString().isEmpty() ? 2 : SPACING;
    }

    private static int width(Font font, List<Hint> line) {
        int w = -step(line.getLast());
        for (Hint h : line) w += width(font, h) + step(h);
        return w;
    }

    /** Splits the hints into lines that fit, top line first. Buttons that share a label stay together. */
    private static List<List<Hint>> lines(Font font, List<Hint> hints, int maxWidth) {
        List<List<Hint>> lines = new ArrayList<>();
        List<Hint> line = new ArrayList<>();
        for (int i = 0; i < hints.size(); ) {
            int end = i;
            while (end < hints.size() - 1 && hints.get(end).label().getString().isEmpty()) end++;
            List<Hint> together = hints.subList(i, ++end);
            if (!line.isEmpty() && width(font, line) + SPACING + width(font, together) > maxWidth) {
                lines.add(line);
                line = new ArrayList<>();
            }
            line.addAll(together);
            i = end;
        }
        lines.add(line);
        return lines;
    }

    /** Lays the hints out from a bottom corner, wrapping upwards when they don't fit. */
    private static void draw(GuiGraphicsExtractor g, List<Hint> hints, int width, int height, int maxWidth, boolean right) {
        if (hints.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        List<List<Hint>> lines = lines(font, hints, maxWidth);
        int y = height - MARGIN - ICON_H - (lines.size() - 1) * LINE_STEP;
        for (List<Hint> l : lines) {
            int lineW = width(font, l);
            int x = right ? width - MARGIN - lineW : MARGIN;
            g.fill(x - 3, y - 2, x + lineW + 3, y + ICON_H + 2, 0xA0000000);
            for (Hint h : l) {
                int iw = iconWidth(h.icon());
                g.blitSprite(GuiPipeline.TEXTURED, icon(h.icon()), x, y, iw, ICON_H);
                if (!h.label().getString().isEmpty()) g.text(font, h.label(), x + iw + GAP, y + 2, 0xFFFFFFFF, true);
                x += width(font, h) + step(h);
            }
            y += LINE_STEP;
        }
    }
}
