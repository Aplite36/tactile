package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.platform.MacInputMonitoring;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.util.List;

/**
 * macOS only: explains Input Monitoring as three numbered steps, with buttons for the first two
 * and a live line saying what macOS currently allows.
 */
public final class PermissionScreen extends Screen {
    private static final int PAD = 14;
    private static final long CHECK_EVERY_MS = 1000;

    private final Screen parent;
    private Frame f;
    private FlatButton ask, open, skip;
    /** Smaller, and without the lead line, when a long translation wouldn't fit otherwise. */
    private int stepGap;
    private boolean showLead;
    private MacInputMonitoring.Access access = MacInputMonitoring.Access.NOT_APPLICABLE;
    private long checkedMs;

    public PermissionScreen(Screen parent) {
        super(Component.translatable("tactile_controller.permission.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        f = Frame.of(width, height);
        ask = addRenderableWidget(new FlatButton(Component.translatable("tactile_controller.permission.ask"), true,
                () -> {
                    MacInputMonitoring.request();
                    checkedMs = 0;
                }));
        open = addRenderableWidget(new FlatButton(Component.translatable("tactile_controller.permission.open"),
                MacInputMonitoring::openSettings));
        int skipW = font.width(Ui.wayOut(parent)) + 24;
        skip = addRenderableWidget(new FlatButton(Ui.wayOut(parent), this::onClose)
                .at(f.footerButtonX(skipW), f.footerButtonY(), skipW, 16));
        stepGap = 8;
        showLead = true;
        if (layoutSteps(null) > f.footer()) {
            stepGap = 2;
            if (layoutSteps(null) > f.footer()) {
                showLead = false;
                layoutSteps(null);
            }
        }
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(ask);
    }

    private int textX() {
        return f.x() + PAD + 18;
    }

    private int textW() {
        return f.w() - 2 * PAD - 18;
    }

    /** Lays out (and, with g, draws) the lead line and the three steps, putting each button under its step. Returns where it ends. */
    private int layoutSteps(GuiGraphicsExtractor g) {
        int y = f.top() + 10;
        List<FormattedCharSequence> lead = showLead
                ? font.split(Component.translatable("tactile_controller.permission.lead"), f.w() - 2 * PAD) : List.of();
        for (FormattedCharSequence line : lead) {
            if (g != null) g.text(font, line, f.x() + PAD, y, Ui.TEXT_DIM, false);
            y += 10;
        }
        if (showLead) y += 8;
        for (int i = 1; i <= 3; i++) {
            if (g != null) Ui.key(g, font, f.x() + PAD, y, Integer.toString(i));
            for (FormattedCharSequence line : font.split(Component.translatable("tactile_controller.permission.step" + i), textW())) {
                if (g != null) g.text(font, line, textX(), y, Ui.TEXT, false);
                y += 10;
            }
            FlatButton b = i == 1 ? ask : i == 2 ? open : null;
            if (b != null) {
                int bw = font.width(b.getMessage()) + 20;
                if (g == null) b.at(textX(), y + 3, bw, 18);
                y += 24;
            }
            y += stepGap;
        }
        if (g != null) drawStatus(g, y);
        return y + 10;
    }

    private void drawStatus(GuiGraphicsExtractor g, int y) {
        if (access == MacInputMonitoring.Access.NOT_APPLICABLE) return;
        boolean ok = access == MacInputMonitoring.Access.GRANTED;
        int dot = ok ? 0xFF81C784 : 0xFFFFD54F;
        Ui.rounded(g, f.x() + PAD + 2, y + 1, 6, 6, dot);
        String key = "tactile_controller.permission.status." + access.name().toLowerCase(java.util.Locale.ROOT);
        g.text(font, Ui.fit(font, Component.translatable(key).getString(), f.w() - 2 * PAD - 12),
                f.x() + PAD + 12, y, ok ? Ui.TEXT : Ui.TEXT_DIM, false);
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        if (now - checkedMs >= CHECK_EVERY_MS) {
            checkedMs = now;
            access = MacInputMonitoring.check();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        f.draw(g, font, title, skip.getX(),
                Ui.hint("A", Component.translatable("tactile_controller.hint.select").getString()),
                Ui.hint("B", Ui.wayOut(parent).getString()));
        layoutSteps(g);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
