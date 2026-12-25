package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.RadialMenu;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Eight actions in a ring, opened by clicking the left trackpad. Slide the thumb towards one and
 * lift it to run it; lift in the middle to close. A stick and A work too, and so does the mouse.
 * The game keeps running behind it.
 */
public final class RadialMenuScreen extends Screen {
    private static final int TILE_W = 96, TILE_H = 22;
    private static final double PAD_SPAN = 65535.0;
    private static final double STICK_SELECT = 0.5;

    private int highlighted = -1;
    private boolean usedPad;
    private boolean confirmHeld = true; // A or the pad click that opened it may still be down
    private double thumbX, thumbY;
    private boolean thumbShown;

    public RadialMenuScreen() {
        super(Component.translatable("tactile_controller.radial.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<String> actions() {
        return TactileClient.config().trackpads.radial;
    }

    /** Vertical radius: as big as fits, up to 96, leaving room for the hint at the top. */
    private int radiusY() {
        return Math.max(50, Math.min(96, height / 2 - TILE_H / 2 - 22));
    }

    private int radiusX() {
        return Math.min(width / 2 - TILE_W / 2 - 4, radiusY() * 4 / 3 + 8);
    }

    /**
     * Where each tile sits, as a share of the radii, from the top clockwise. Not a true circle:
     * the diagonals sit lower and wider so wide tiles don't crowd the top and bottom ones.
     */
    private static final double[] DX = {0, 0.9, 1, 0.9, 0, -0.9, -1, -0.9};
    private static final double[] DY = {1, 0.5, 0, -0.5, -1, -0.5, 0, 0.5};

    private int tileX(int i) {
        return (int) Math.round(width / 2.0 + DX[i] * radiusX()) - TILE_W / 2;
    }

    private int tileY(int i) {
        return (int) Math.round(height / 2.0 - DY[i] * radiusY()) - TILE_H / 2;
    }

    private void highlight(int slice) {
        if (slice >= 0 && Action.isNone(actions().get(slice))) slice = -1;
        if (slice != highlighted) {
            highlighted = slice;
            if (slice >= 0) TactileClient.slotTick();
        }
    }

    /** Called every frame with the controller's state, instead of the usual menu controls. */
    public void controllerFrame(ControllerState s) {
        boolean touching = s.pressed(Button.L_PAD_TOUCH);
        if (touching) {
            double x = s.leftPadXShare() * 2 - 1;
            double y = s.leftPadYShare() * 2 - 1;
            if (TactileClient.config().menus.trackpadInvertY) y = -y;
            thumbX = x;
            thumbY = -y; // pad y grows downwards like the screen; the ring's maths wants up
            thumbShown = true;
            usedPad = true;
            highlight(RadialMenu.slice(thumbX, thumbY));
        } else if (usedPad) {
            // The thumb lifted: run what it pointed at, or close.
            choose();
            return;
        }
        double sx = s.rightStickX(), sy = s.rightStickY();
        if (Math.hypot(sx, sy) < STICK_SELECT) {
            sx = s.leftStickX();
            sy = s.leftStickY();
        }
        if (!touching && Math.hypot(sx, sy) >= STICK_SELECT) {
            thumbShown = false;
            highlight(RadialMenu.slice(sx, sy));
        }
        boolean confirm = s.pressed(Button.A);
        if (confirm && !confirmHeld) {
            choose();
            return;
        }
        confirmHeld = confirm;
        if (s.pressed(Button.B)) onClose();
    }

    private void choose() {
        int slice = highlighted;
        onClose();
        if (slice >= 0) TactileClient.runAction(actions().get(slice));
    }

    private int tileAt(double mx, double my) {
        for (int i = 0; i < RadialMenu.SLICES; i++) {
            int x = tileX(i), y = tileY(i);
            if (mx >= x && mx < x + TILE_W && my >= y && my < y + TILE_H) return i;
        }
        return -1;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        int t = tileAt(mx, my);
        if (t >= 0) highlight(t);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int t = tileAt(event.x(), event.y());
        if (t >= 0) {
            highlight(t);
            choose();
        } else {
            onClose();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && highlighted >= 0) {
            choose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // Light dimming only: the game stays visible behind the ring.
        g.fill(0, 0, width, height, 0x60000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int cx = width / 2, cy = height / 2;
        List<String> list = actions();
        // The centre: what lifting now will do.
        Component centre = highlighted >= 0 ? Actions.name(list.get(highlighted)) : Component.translatable("tactile_controller.radial.close");
        int cw = Math.max(70, font.width(centre) + 16);
        Ui.rounded(g, cx - cw / 2, cy - 11, cw, 22, Ui.PANEL);
        Ui.roundedOutline(g, cx - cw / 2, cy - 11, cw, 22, Ui.PANEL_EDGE);
        g.centeredText(font, centre, cx, cy - 4, highlighted >= 0 ? Ui.TEXT : Ui.TEXT_DIM);

        for (int i = 0; i < RadialMenu.SLICES; i++) {
            String id = list.get(i);
            boolean none = Action.isNone(id);
            boolean on = i == highlighted;
            int x = tileX(i), y = tileY(i);
            Ui.rounded(g, x, y, TILE_W, TILE_H, on ? Ui.PRIMARY_HOT : Ui.PANEL);
            Ui.roundedOutline(g, x, y, TILE_W, TILE_H, on ? Ui.ACCENT : Ui.PANEL_EDGE);
            String name = none ? "·" : Ui.fit(font, Actions.name(id).getString(), TILE_W - 10);
            g.centeredText(font, Component.literal(name), x + TILE_W / 2, y + (TILE_H - 8) / 2,
                    none ? Ui.TEXT_FAINT : (on ? Ui.TEXT : Ui.TEXT_DIM));
        }
        if (thumbShown) {
            int tx = cx + (int) Math.round(thumbX * radiusX() * 0.9), ty = cy - (int) Math.round(thumbY * radiusY() * 0.9);
            Ui.rounded(g, tx - 3, ty - 3, 6, 6, Ui.SELECTED);
        }
        g.centeredText(font, Component.translatable("tactile_controller.radial.hint"), cx, 8, Ui.TEXT_DIM);
    }

    @Override
    public void onClose() {
        if (minecraft.gui.screen() == this) minecraft.gui.setScreen(null);
    }
}
