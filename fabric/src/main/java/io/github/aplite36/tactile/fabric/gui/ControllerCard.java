package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.device.BatteryStatus;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.diagram.ControllerDiagram;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The live controller drawing with its connection and battery. Side by side when there is room,
 * or stacked (drawing on top) in a narrow column. Used in settings and the quick menu.
 */
final class ControllerCard extends AbstractWidget {
    private static final int STATUS_H = 38;
    private final boolean framed;

    ControllerCard(int w, int h, boolean framed) {
        super(0, 0, w, h, Component.empty());
        this.framed = framed;
        this.active = false;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        if (framed) Ui.panel(g, x, y, w, h);
        var font = Minecraft.getInstance().font;
        boolean stacked = w < h * 1.6;
        if (stacked) {
            var art = ControllerArt.fit(ControllerDiagram.View.FRONT, x + 4, y + 4, w - 8, h - STATUS_H - 8, 1);
            ControllerArt.draw(g, art, TactileClient.liveState(), null, null);
            drawStatus(g, font, x + 6, (int) Math.ceil(art.y() + art.height()) + 6, w - 12);
        } else {
            var art = ControllerArt.fit(ControllerDiagram.View.FRONT, x + 6, y + 6, Math.min(w * 0.5, 150), h - 12, 1);
            ControllerArt.draw(g, art, TactileClient.liveState(), null, null);
            int tx = (int) Math.ceil(art.x() + art.width()) + 12;
            drawStatus(g, font, tx, y + (h - STATUS_H) / 2 + 2, x + w - tx - 6);
        }
    }

    static void drawStatus(GuiGraphicsExtractor g, Font font, int x, int y, int maxW) {
        ControllerService service = TactileClient.service();
        ControllerService.Connection c = service.connection();
        g.text(font, Ui.fit(font, Component.translatable("tactile_controller.card.name").getString(), maxW), x, y, Ui.TEXT, false);
        if (c == null) {
            String key = "tactile_controller.quick_menu.status." + service.status().name().toLowerCase(Locale.ROOT);
            // Up to two lines, so a long status isn't cut short in a narrow card.
            int ly = y + 12;
            var lines = font.split(Component.translatable(key), Math.max(40, maxW));
            for (int i = 0; i < Math.min(2, lines.size()); i++, ly += 10) g.text(font, lines.get(i), x, ly, Ui.TEXT_DIM, false);
            return;
        }
        String line = Component.translatable("tactile_controller.card.connection", TactileClient.connectionText(c.type()), Math.round(service.rateHz() / 10) * 10).getString();
        g.text(font, Ui.fit(font, line, maxW), x, y + 12, Ui.TEXT_DIM, false);
        BatteryStatus b = service.battery();
        int by = y + 26;
        // A small battery: outline, nub, fill by charge.
        g.outline(x, by, 20, 9, Ui.TEXT_DIM);
        g.fill(x + 20, by + 3, x + 22, by + 6, Ui.TEXT_DIM);
        if (b != null) {
            int fillW = Math.max(1, Math.round(16 * b.percent() / 100f));
            int color = b.percent() <= 15 ? 0xFFE57373 : b.percent() <= 30 ? 0xFFFFD54F : 0xFF81C784;
            g.fill(x + 2, by + 2, x + 2 + fillW, by + 7, color);
            g.text(font, b.percent() + "%", x + 26, by + 1, Ui.TEXT_DIM, false);
        } else {
            g.text(font, Component.translatable("tactile_controller.quick_menu.battery_unknown"), x + 26, by + 1, Ui.TEXT_FAINT, false);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
    }
}
