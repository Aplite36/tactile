package io.github.aplite36.tactile.fabric.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.screen.OnScreenKeyboard;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.mixin.ChatScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.CommandBlockScreenAccessor;
import io.github.aplite36.tactile.fabric.mixin.CommandSuggestionsAccessor;
import io.github.aplite36.tactile.fabric.compat.ContainerParts;
import io.github.aplite36.tactile.fabric.compat.BookPage;
import io.github.aplite36.tactile.fabric.compat.GameInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * The on-screen keyboard over chat and any text box, drawn on top of the screen and fed
 * with the controller's state each frame. Keys go to the screen as real key presses, so
 * chat suggestions, signs and books all behave as if typed on a keyboard.
 */
public final class ChatKeyboard {
    private static final int KEY_H = 18, GAP = 2, HINT_H = 14;
    private static final long STICK_DELAY_MS = 350, STICK_EVERY_MS = 110;

    /** True while this sends a key, so it isn't taken for someone typing on a real keyboard. */
    public static boolean sending;

    private final OnScreenKeyboard keys = new OnScreenKeyboard();
    private Screen screen;
    private int drawnTop, drawnBottom;

    /** Screens that are only for typing, so the keyboard comes up with them. */
    public static boolean opensByItself(Screen screen) {
        // In bed it would cover Leave Bed. A on the chat box still brings it up.
        if (screen instanceof net.minecraft.client.gui.screens.InBedChatScreen) return false;
        return screen instanceof ChatScreen || screen instanceof AbstractSignEditScreen;
    }

    /** Whether a screen has somewhere to type right now. */
    public static boolean wants(Screen screen) {
        // In bed there's also a button, so there it depends on which has the focus.
        boolean inBed = screen instanceof net.minecraft.client.gui.screens.InBedChatScreen;
        if (screen instanceof ChatScreen && !inBed || screen instanceof AbstractSignEditScreen) return true;
        GuiEventListener f = focused(screen);
        return f instanceof EditBox || BookPage.focused(screen) || (f != null && f == modBox());
    }

    /** A text box that isn't one of the game's own, such as a mod's search beside an inventory, or null. */
    private static GuiEventListener modBox() {
        Object owner = GameInput.typingIn();
        return owner instanceof GuiEventListener box && !(box instanceof EditBox || box instanceof MultiLineEditBox) ? box : null;
    }

    /** Whether A brings up the keyboard on a screen instead of pressing what's in focus. */
    public static boolean typesOnA(Screen screen) {
        return TactileClient.config().menus.onScreenKeyboard && wants(screen);
    }

    /** What has focus, however deep: the recipe book's search box is inside the book. */
    public static GuiEventListener focused(Screen screen) {
        if (screen == null) return null;
        EditBox drawn = ContainerParts.focusedDrawnBox(screen);
        if (drawn != null) return drawn;
        GuiEventListener modBox = modBox();
        if (modBox != null) return modBox;
        var path = screen.getCurrentFocusPath();
        return path == null ? null : path.leafComponent();
    }

    /** The whole keyboard's height, panel and hints included. Taller while typing a command. */
    public int height() {
        return keys.rows() * (KEY_H + GAP) - GAP + 12 + HINT_H;
    }

    /** The text box being typed in, or null for signs and books. */
    private static EditBox box(Screen screen) {
        return focused(screen) instanceof EditBox b ? b : null;
    }

    /** Whether what's being typed is a command: chat starting with a slash, or a command block's command. */
    private static boolean isCommand(Screen screen) {
        EditBox box = box(screen);
        if (box == null) return false;
        if (screen instanceof ChatScreen) return box.getValue().startsWith("/");
        return screen instanceof CommandBlockScreenAccessor c && box == c.tactile$getCommandEdit();
    }

    /** The game's own suggestion list for this screen, or null. */
    private static CommandSuggestions suggestions(Screen screen) {
        if (screen instanceof ChatScreenAccessor c) return c.tactile$getCommandSuggestions();
        if (screen instanceof CommandBlockScreenAccessor c) return c.tactile$getCommandSuggestions();
        return null;
    }

    private static final int LINE = CommandSuggestions.LINE_HEIGHT;
    /** The suggestion list made shorter to fit above the keyboard, and how many lines it had before. */
    private CommandSuggestions shortened;
    private int fullLines;

    /** While the keyboard is up, shows only as many suggestions as there's room for: the list scrolls. */
    public void fitSuggestions(Screen screen, boolean shown) {
        CommandSuggestions list = shown ? suggestions(screen) : null;
        if (shortened != null && list != shortened) {
            // Done with a command block's text: put its list away too, rather than leave it over the buttons.
            if (!(screen instanceof ChatScreen)) shortened.hide();
            setLines(shortened, fullLines);
            shortened = null;
        }
        if (list == null) return;
        if (shortened == null) {
            shortened = list;
            fullLines = ((CommandSuggestionsAccessor) list).tactile$getLineLimit();
            ((CommandSuggestionsAccessor) list).tactile$setLineStartOffset(1); // keeps the picked row in view
        }
        // Chat's list grows up from just over the text box, a command block's grows down from under it.
        int room = screen instanceof ChatScreen ? screen.height - 15 - (int) Math.ceil(TactileClient.chatLift())
                : screen.height - height() - 74;
        setLines(list, Math.max(1, Math.min(fullLines, room / LINE)));
    }

    private static void setLines(CommandSuggestions list, int lines) {
        CommandSuggestionsAccessor a = (CommandSuggestionsAccessor) list;
        if (a.tactile$getLineLimit() == lines) return;
        a.tactile$setLineLimit(lines);
        if (list.isVisible()) list.showSuggestions(false); // laid out again at the new length
    }

    public OnScreenKeyboard keys() {
        return keys;
    }

    public void reset(ControllerState s) {
        keys.reset(s);
    }

    private long lastFrameMs;
    private double scroll;
    /** Right stick through the suggestions: which way it's pushed, and when it steps again. */
    private int stickDir;
    private long stickAtMs;
    /** The last command put back, counting from the newest, and what the box held after. */
    private int recalled = -1;
    private String recalledText;

    /** Set when the keyboard should go away: B, or Menu on anything but chat. */
    private boolean dismissed;

    public boolean takeDismissed() {
        boolean d = dismissed;
        dismissed = false;
        return d;
    }

    public void frame(Screen screen, ControllerState s) {
        this.screen = screen;
        long now = Util.getMillis();
        double dt = lastFrameMs == 0 ? 0 : Math.min(0.1, (now - lastFrameMs) / 1000.0);
        lastFrameMs = now;
        //? if >=26.4 {
        // A box reached with the D-pad ignores typing until it's told someone is typing in it.
        EditBox box = box(screen);
        if (box != null) box.setCanChangeValue(true);
        //?}
        keys.setPadsEnabled(TactileClient.config().menus.keyboardTrackpads);
        keys.setLightPress(TactileClient.config().trackpads.lightPress);
        keys.setCommand(isCommand(screen));
        keys.setMultiLine(multiLine(screen));
        keys.frame(s, now, TactileClient.config().menus.trackpadInvertY, output);
        CommandSuggestions list = keys.command() ? suggestions(screen) : null;
        if (list != null && list.isVisible()) {
            stepSuggestions(s.rightStickY(), now);
        } else if (screen instanceof ChatScreen) {
            stickDir = 0;
            // Right stick scrolls the chat history, faster the further it's pushed.
            float y = s.rightStickY();
            if (Math.abs(y) < 0.25f) {
                scroll = 0;
            } else {
                scroll += y * Math.abs(y) * 14 * dt;
                int lines = (int) scroll;
                if (lines != 0) {
                    scroll -= lines;
                    screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, lines);
                }
            }
        }
    }

    /** Right stick up and down moves through the suggestions, repeating while it's held. */
    private void stepSuggestions(float y, long now) {
        int dir = y > 0.5f ? -1 : y < -0.5f ? 1 : 0;
        boolean fresh = dir != stickDir;
        stickDir = dir;
        if (dir == 0 || (!fresh && now < stickAtMs)) return;
        stickAtMs = now + (fresh ? STICK_DELAY_MS : STICK_EVERY_MS);
        output.suggest(dir);
        TactileClient.keyTick(1);
    }

    /** Signs and books, which get a key for a new line. */
    private static boolean multiLine(Screen s) {
        return s instanceof AbstractSignEditScreen || BookPage.multiLine(s);
    }

    private final OnScreenKeyboard.Output output = new OnScreenKeyboard.Output() {
        @Override
        public void type(String text) {
            sending = true;
            try {
                GameInput.type(text);
            } finally {
                sending = false;
            }
        }

        @Override
        public void backspace() {
            tap(InputConstants.KEY_BACKSPACE);
        }

        @Override
        public void cursor(int dir) {
            if (dir < 0) tap(InputConstants.KEY_LEFT);
            else tap(InputConstants.KEY_RIGHT);
        }

        @Override
        public void complete() {
            // One press fills in, even when the list was put away.
            CommandSuggestions list = keys.command() ? suggestions(screen) : null;
            if (list != null && !list.isVisible()) list.showSuggestions(true);
            tap(InputConstants.KEY_TAB);
        }

        @Override
        public void suggest(int dir) {
            CommandSuggestions list = suggestions(screen);
            if (list == null) return;
            // With no list up, the arrow keys would go through old messages. Bring the list back instead.
            if (!list.isVisible()) list.showSuggestions(true);
            else if (dir < 0) tap(InputConstants.KEY_UP);
            else tap(InputConstants.KEY_DOWN);
        }

        @Override
        public void previousCommand() {
            EditBox box = box(screen);
            if (box == null) return;
            if (!box.getValue().equals(recalledText)) recalled = -1; // edited since: start from the newest
            var sent = Minecraft.getInstance().gui.hud.getChat().getRecentChat().stream()
                    .filter(m -> m.startsWith("/")).toList().reversed();
            if (sent.isEmpty()) return;
            recalled = Math.min(recalled + 1, sent.size() - 1);
            box.setValue(sent.get(recalled));
            recalledText = box.getValue();
        }

        @Override
        public void newLine() {
            tap(InputConstants.KEY_RETURN);
        }

        @Override
        public void finish() {
            Screen s = screen;
            if (s == null) return;
            if (s instanceof ChatScreen) {
                tap(InputConstants.KEY_RETURN);
            } else if (s instanceof AbstractSignEditScreen) {
                s.onClose(); // saves the sign
            } else if (s instanceof RenameProfileScreen rename) {
                rename.save(); // the keyboard stays for another go when the name is turned down
            } else {
                putAway(s);
            }
        }

        @Override
        public void close() {
            Screen s = screen;
            if (s == null) return;
            if (s instanceof ChatScreen || s instanceof AbstractSignEditScreen) s.onClose();
            else putAway(s);
        }

        @Override
        public void tick(int side) {
            TactileClient.keyTick(side);
        }

        @Override
        public void tapped() {
            TactileClient.keyTap();
        }
    };

    /** Sends or saves what was typed, as Menu does on the keyboard. */
    public void finish(Screen s) {
        screen = s;
        output.finish();
    }

    /** Goes back to moving around the menu. */
    private void putAway(Screen s) {
        ContainerParts.leaveDrawnBox(s);
        // A menu's one-line box stays selected: the D-pad moves on from it, and A types in it again.
        // Inventories have a pointer instead.
        GuiEventListener modBox = modBox();
        if (modBox != null) modBox.setFocused(false);
        else if (s instanceof AbstractContainerScreen<?>) s.clearFocus();
        dismissed = true;
    }

    /** Taps a key without it counting as the player using a real keyboard. */
    public static void tap(int key) {
        sending = true;
        try {
            GameInput.tap(key);
        } finally {
            sending = false;
        }
    }

    /** Draws the keyboard near the text box, above it if the box is low on the screen. */
    public void draw(GuiGraphicsExtractor g, Screen screen) {
        Ui.matchContrast();
        Font font = Minecraft.getInstance().font;
        int unit = Math.max(18, Math.min(30, (screen.width - 24) / 10));
        int kbW = unit * 10;
        int kbH = keys.rows() * (KEY_H + GAP) - GAP;
        // In a small window the button hints move to the other end of the screen before the keyboard covers what's being typed.
        boolean showHints = fits(screen, kbH + 12 + HINT_H);
        int hintH = showHints ? HINT_H : 0;
        String[][] hints = Ui.fitHints(font, screen.width - 16, hints());
        int hintsW = Ui.hintsWidth(font, hints);
        int panelW = Math.min(screen.width - 4, Math.max(kbW, hintsW) + 12), panelH = kbH + 12 + hintH;
        int px = (screen.width - panelW) / 2;
        int py = place(screen, panelH);
        drawnTop = py;
        drawnBottom = py + panelH;

        // Solid, so the buttons it covers don't show through.
        Ui.rounded(g, px, py, panelW, panelH, Ui.PANEL | 0xFF000000);
        Ui.roundedOutline(g, px, py, panelW, panelH, Ui.PANEL_EDGE);
        int ox = px + (panelW - kbW) / 2, oy = py + 6;
        OnScreenKeyboard.Key sel = keys.selected();
        OnScreenKeyboard.Key left = keys.leftThumb(), right = keys.rightThumb();
        long now = Util.getMillis();
        boolean thumbs = left != null || right != null;
        for (OnScreenKeyboard.Key k : keys.keys()) {
            int x = ox + (int) Math.round(k.x() * unit);
            int w = (int) Math.round(k.w() * unit) - GAP;
            int y = oy + k.row() * (KEY_H + GAP);
            boolean hot = k == left || k == right || (!thumbs && k == sel);
            boolean send = k.kind() == OnScreenKeyboard.Kind.SEND;
            boolean special = !send && k.kind() != OnScreenKeyboard.Kind.CHAR && k.kind() != OnScreenKeyboard.Kind.SPACE;
            // Shift, Caps or the symbols are on.
            boolean on = k.kind() == OnScreenKeyboard.Kind.SHIFT && keys.shifted()
                    || k.kind() == OnScreenKeyboard.Kind.LAYER && keys.layer() == OnScreenKeyboard.Layer.SYMBOLS;
            int fill = on ? Ui.SELECTED : hot ? Ui.KEY_SELECTED : send ? Ui.PRIMARY : special ? Ui.KEY : Ui.CONTROL;
            // Pressed: the key lights up and sinks a pixel, then fades back once it's let go.
            double glow = keys.glow(k, now);
            if (glow > 0) fill = Ui.mix(fill, Ui.KEY_PRESSED, glow);
            boolean down = keys.held(k);
            int sink = down ? 1 : 0;
            if (!down) Ui.rounded(g, x, y + 1, w, KEY_H, Ui.KEY_EDGE);
            Ui.rounded(g, x, y + sink, w, KEY_H, fill);
            if (hot) Ui.roundedOutline(g, x - 1, y + sink - 1, w + 2, KEY_H + 2, keys.gripped(k) && !down ? Ui.SELECTED : Ui.TEXT);
            String label = Ui.fit(font, label(k), w - 4);
            boolean dark = on || glow > 0.5;
            int color = dark ? Ui.KEY_PRESSED_TEXT : Ui.TEXT;
            int tx = x + (w - font.width(label)) / 2, ty = y + sink + (KEY_H - 8) / 2;
            boolean symbol = k.kind() == OnScreenKeyboard.Kind.CHAR || k.kind() == OnScreenKeyboard.Kind.LAYER;
            if (symbol) g.text(font, Ui.asIs(label), tx, ty, color, !dark);
            else g.text(font, label, tx, ty, color, !dark);
        }
        // A dot where each thumb is, so you can see where a press will land.
        for (boolean rightPad : new boolean[]{false, true}) {
            double[] spot = keys.thumbSpot(rightPad);
            if (spot == null) continue;
            int tx = ox + (int) Math.round(spot[0] * unit), ty = oy + (int) Math.round(spot[1] * (KEY_H + GAP));
            Ui.rounded(g, tx - 3, ty - 3, 7, 7, 0xFF18191E);
            Ui.rounded(g, tx - 2, ty - 2, 5, 5, Ui.SELECTED);
        }
        int hintsX = (screen.width - hintsW) / 2, hintsY = oy + kbH + 6;
        if (!showHints) {
            boolean atTop = py < screen.height - py - panelH;
            // Clear of a hanging sign's title, which is lower down before 26.4.
            //? if >=26.4 {
            int top = 30;
            //?} else
            /*int top = 20;*/
            hintsY = atTop ? screen.height - HINT_H : top;
            Ui.rounded(g, hintsX - 6, hintsY - 4, hintsW + 12, 16, Ui.PANEL | 0xFF000000);
        }
        Ui.hints(g, font, hintsX, hintsY, hints);
    }

    private String[][] hints() {
        if (keys.command()) {
            return new String[][]{Ui.hint("A", str("type")), Ui.hint("X", str("delete")), Ui.hint("Y", str("space")),
                    Ui.hint("R2", str("complete")), Ui.hint("Menu", finishLabel()), Ui.hint("B", str("close"))};
        }
        boolean letters = keys.layer() == OnScreenKeyboard.Layer.LETTERS;
        return new String[][]{Ui.hint("A", str("type")), Ui.hint("X", str("delete")), Ui.hint("Y", str("space")),
                letters ? Ui.hint("L2", str("shift")) : Ui.hint("View", str("letters")), Ui.hint("Menu", finishLabel()), Ui.hint("B", str("close"))};
    }

    /** What Menu and the blue key both do. */
    private String finishLabel() {
        return Component.translatable(screen instanceof ChatScreen ? "tactile_controller.keyboard.send" : "tactile_controller.keyboard.done").getString();
    }

    private static String str(String key) {
        return Component.translatable("tactile_controller.keyboard.hint." + key).getString();
    }

    private String label(OnScreenKeyboard.Key k) {
        return switch (k.kind()) {
            case CHAR -> keys.typed(k);
            case SPACE -> Component.translatable("tactile_controller.keyboard.space").getString();
            case SHIFT -> Component.translatable(keys.capsLock() ? "tactile_controller.keyboard.caps" : "tactile_controller.keyboard.shift").getString();
            case BACKSPACE -> Component.translatable("tactile_controller.keyboard.delete").getString();
            case NEW_LINE -> Component.translatable("tactile_controller.keyboard.new_line").getString();
            case SEND -> finishLabel();
            case UP -> "▲";
            case DOWN -> "▼";
            case COMPLETE -> Component.translatable("tactile_controller.keyboard.complete").getString();
            case PREVIOUS -> Component.translatable("tactile_controller.keyboard.previous").getString();
            case LAYER -> "?123"; // lit while the symbols are up
        };
    }

    /** Top and bottom of the keyboard as last drawn: for tests. */
    public int[] drawnRows() {
        return new int[]{drawnTop, drawnBottom};
    }

    /** Whether the keyboard has room above or below the text box. Chat makes its own room. */
    private static boolean fits(Screen screen, int h) {
        if (screen instanceof ChatScreen || screen instanceof CommandBlockScreenAccessor) return true;
        if (screen instanceof AbstractSignEditScreen) return signTextBottom(screen) <= place(screen, h);
        if (BookPage.focused(screen)) {
            int y = place(screen, h), line = BookPage.typingLineBottom(screen);
            return line <= y || line - BookPage.TEXT_LINE >= y + h;
        }
        if (!(focused(screen) instanceof EditBox w)) return true;
        return Math.max(w.getY(), screen.height - w.getY() - w.getHeight()) >= h + 4;
    }

    private static int signTextBottom(Screen screen) {
        //? if >=26.4 {
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .mapToInt(b -> b.getY() + b.getHeight()).max().orElse(0);
        //?} else {
        /*var sign = (io.github.aplite36.tactile.fabric.mixin.old.SignScreenAccessor) screen;
        //? if >=1.21.9 {
        float middle = sign.tactile$getMiddle();
        //?} else {
        /^// A sign on a wall is drawn as low as a hanging one here.
        float middle = sign.tactile$getSign().getBlockState().getBlock() instanceof net.minecraft.world.level.block.StandingSignBlock ? 90 : 125;
        ^///?}
        return (int) middle + 2 * sign.tactile$getSign().getTextLineHeight();
        *///?}
    }

    //? if <26.4 {
    /*/^* How far to move a sign up to keep its last lines above the keyboard, without its button hints. ^/
    public int signLift(Screen screen) {
        return Math.max(0, signTextBottom(screen) - place(screen, keys.rows() * (KEY_H + GAP) - GAP + 12));
    }
    *///?}

    /** Top edge of the keyboard: just above a low text box, just below a high one. */
    private static int place(Screen screen, int h) {
        int boxTop, boxBottom;
        if (screen instanceof ChatScreen || screen instanceof CommandBlockScreenAccessor || screen instanceof AbstractSignEditScreen) {
            // Docked at the bottom; chat moves up above it. On a sign that keeps all four lines in
            // view, and only covers the Done button, which Menu presses.
            return screen.height - h - 2;
        } else if (BookPage.focused(screen)) {
            boxTop = BookPage.top(screen);
            boxBottom = BookPage.bottom(screen);
        } else if (focused(screen) instanceof AbstractWidget w) {
            boxTop = w.getY();
            boxBottom = w.getY() + w.getHeight();
        } else if (modBox() != null) {
            // Its own size isn't known to the game, but it was just clicked: it's where the pointer is.
            Minecraft mc = Minecraft.getInstance();
            int y = (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
            boxTop = y - 12;
            boxBottom = y + 12;
        } else {
            return screen.height - h - 4;
        }
        // In an inventory window: as low as it goes, so the first rows of what a search finds stay in view.
        int below = screen instanceof AbstractContainerScreen<?> ? screen.height : boxBottom + 4;
        int y = (boxTop + boxBottom) / 2 > screen.height / 2 ? boxTop - h - 4 : below;
        y = Math.max(2, Math.min(screen.height - h - 2, y));
        // A book's page is too tall to fit beside the keyboard in a small window: keep the line being typed in view.
        if (BookPage.focused(screen) && y < boxBottom && BookPage.typingLineBottom(screen) > y) return 2;
        return y;
    }
}
