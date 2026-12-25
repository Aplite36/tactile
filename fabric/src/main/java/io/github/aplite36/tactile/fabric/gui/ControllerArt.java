package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram.Part;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram.View;
import io.github.aplite36.tactile.core.input.Control;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/**
 * Draws the controller artwork, front or back, and lights the parts in use. The textures come in two resolutions and are filtered
 * smoothly, so the drawing can be any size.
 */
final class ControllerArt {
    /** Room round each part for its selection ring, in art units. The textures are drawn with it. */
    private static final int SEL_MARGIN = 3;

    /** Where a view sits and how big: {@code scale} GUI pixels per art unit. */
    record Placement(View view, double x, double y, double scale) {
        double width() { return ControllerDiagram.width(view) * scale; }
        double height() { return ControllerDiagram.height(view) * scale; }
    }

    private ControllerArt() {
    }

    /** The largest size of a view that fits the box, no bigger than {@code maxScale}, centred. */
    static Placement fit(View view, double boxX, double boxY, double boxW, double boxH, double maxScale) {
        int vw = ControllerDiagram.width(view), vh = ControllerDiagram.height(view);
        double scale = Math.min(maxScale, Math.min(boxW / vw, boxH / vh));
        double gs = Ui.guiScale();
        // Snap the corner to a whole screen pixel so edges stay crisp.
        double x = Math.round((boxX + (boxW - vw * scale) / 2) * gs) / gs;
        double y = Math.round((boxY + (boxH - vh * scale) / 2) * gs) / gs;
        return new Placement(view, x, y, scale);
    }

    /** The texture set closest to the drawn size: x4 once an art unit covers more than 2.5 screen pixels. */
    private static String set(Placement p) {
        return p.scale() * Ui.guiScale() > 2.5 ? "x4" : "x2";
    }

    private static Identifier tex(String set, String name) {
        return Ui.sprite("textures/gui/diagram/" + set + "/" + name + ".png");
    }

    /** Draws a whole texture over art units (x, y, w, h), tinted by an ARGB colour. */
    private static void blit(GuiGraphicsExtractor g, Identifier t, int x, int y, int w, int h, int color) {
        g.blit(GuiPipeline.TEXTURED, t, x, y, 0, 0, w, h, w, h, w, h, color);
    }

    private static int alpha(float a) {
        return (Math.round(Math.min(1f, a) * 255) << 24) | 0xFFFFFF;
    }

    static void draw(GuiGraphicsExtractor g, Placement p, ControllerState s, Control selected, Control hovered) {
        String set = set(p);
        View view = p.view();
        g.pose().pushMatrix();
        g.pose().translate((float) p.x(), (float) p.y());
        g.pose().scale((float) p.scale(), (float) p.scale());

        blit(g, tex(set, view == View.FRONT ? "front" : "back"), 0, 0,
                ControllerDiagram.width(view), ControllerDiagram.height(view), -1);
        for (Part part : ControllerDiagram.PARTS) {
            if (part.view() != view) continue;
            float a = ControllerDiagram.activity(part, s);
            if (a > 0) {
                var l = part.lit();
                blit(g, tex(set, part.id() + "_lit"), l.x(), l.y(), l.w(), l.h(), alpha(a));
            }
            if (part.kind() == ControllerDiagram.Kind.STICK) stick(g, set, part, s, a > 0);
        }
        ring(g, set, view, hovered, 0xFFFFFFFF);
        ring(g, set, view, selected, Ui.SELECTED);
        g.pose().popMatrix();
    }

    private static void stick(GuiGraphicsExtractor g, String set, Part part, ControllerState s, boolean pressed) {
        var c = ControllerDiagram.stick(part.id());
        boolean left = part.id().equals("lstick");
        float sx = left ? s.leftStickX() : s.rightStickX();
        float sy = left ? s.leftStickY() : s.rightStickY();
        int size = ControllerDiagram.CAP_SIZE;
        // The cap follows the stick smoothly, so draw it at a fractional offset.
        g.pose().pushMatrix();
        g.pose().translate((float) (c.cx() - size / 2.0 + sx * ControllerDiagram.STICK_TRAVEL),
                (float) (c.cy() - size / 2.0 - sy * ControllerDiagram.STICK_TRAVEL));
        blit(g, tex(set, pressed ? "stick_cap_lit" : "stick_cap"), 0, 0, size, size, -1);
        g.pose().popMatrix();
    }

    private static void ring(GuiGraphicsExtractor g, String set, View view, Control c, int color) {
        if (c == null) return;
        Part part = ControllerDiagram.byControl(c);
        if (part == null || part.view() != view) return;
        var b = part.bounds();
        int m = SEL_MARGIN;
        blit(g, tex(set, part.id() + "_sel"), b.x() - m, b.y() - m, b.w() + 2 * m, b.h() + 2 * m, color);
    }

    static Control controlAt(Placement p, double mouseX, double mouseY) {
        Part part = ControllerDiagram.partAt(p.view(), (mouseX - p.x()) / p.scale(), (mouseY - p.y()) / p.scale());
        return part == null ? null : part.control();
    }

    /** Which view shows a control. */
    static View viewOf(Control c) {
        Part part = c == null ? null : ControllerDiagram.byControl(c);
        return part == null ? View.FRONT : part.view();
    }
}
