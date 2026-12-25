package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Renames the profile in use, in a small box in the middle. Done on the on-screen keyboard saves too. */
public final class RenameProfileScreen extends Screen {
    private final Screen parent;
    private Frame f;
    private EditBox name;
    /** Why the name was turned down, or null. Shown over the box, where the on-screen keyboard never covers it. */
    private @Nullable Component problem;

    public RenameProfileScreen(Screen parent) {
        super(Component.translatable("tactile_controller.profiles.rename"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = Math.min(280, width - 12);
        // In the middle, or higher where the on-screen keyboard wouldn't fit under the name.
        f = new Frame((width - w) / 2, Math.max(6, Math.min(height / 2 - 55, height - 194)), w, 102);
        String typed = name == null ? TactileClient.config().profile : name.getValue();
        name = new EditBox(font, f.x() + 14, f.top() + 21, w - 28, 18, Component.translatable("tactile_controller.profiles.name"));
        name.setMaxLength(io.github.aplite36.tactile.core.config.ProfileCode.MAX_NAME);
        name.setValue(typed);
        name.setResponder(v -> problem = null);
        addRenderableWidget(name);
        addRenderableWidget(new FlatButton(CommonComponents.GUI_DONE, true, this::save)
                .at(f.footerButtonX(66), f.footerButtonY(), 66, 16));
        addRenderableWidget(new FlatButton(Ui.wayOut(parent), this::onClose)
                .at(f.footerButtonX(66, 66), f.footerButtonY(), 66, 16));
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(name);
    }

    void save() {
        String why = TactileClient.profiles().nameProblem(TactileClient.config(), name.getValue());
        problem = why == null ? null : Component.translatable("tactile_controller.profiles.name." + why);
        if (why == null && TactileClient.profiles().rename(TactileClient.config(), name.getValue())) {
            TactileClient.saveConfig();
            onClose();
        }
    }

    /** For tests: why the name was turned down, or nothing. */
    public String problem() {
        return problem == null ? "" : problem.getString();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && getFocused() == name) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(0, 0, width, height, Ui.BACKDROP);
        f.draw(g, font, title, f.footerButtonX(66, 66),
                Ui.hint("A", Component.translatable("tactile_controller.hint.select").getString()),
                Ui.hint("B", Ui.wayOut(parent).getString()));
        g.text(font, problem == null ? Component.translatable("tactile_controller.profiles.name") : problem, f.x() + 14, f.top() + 9,
                problem == null ? Ui.TEXT_DIM : Ui.ERROR, false);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
