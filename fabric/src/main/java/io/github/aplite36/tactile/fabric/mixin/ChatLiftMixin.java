package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Moves the chat lines up above the in-game button hints where the two would meet. */
@Mixin(ChatComponent.class)
public class ChatLiftMixin {
    //? if >=26.4 {
    @WrapMethod(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    private void tactile$lift(GuiGraphicsExtractor g, Font font, int tick, ChatComponent.DisplayMode mode, boolean focused, Operation<Void> draw) {
        tactile$lifted(g, () -> draw.call(g, font, tick, mode, focused));
    }
    //?} elif >=26.1 {
    /*@WrapMethod(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    private void tactile$lift(GuiGraphicsExtractor g, Font font, int tick, int mouseX, int mouseY, ChatComponent.DisplayMode mode, boolean focused,
                              Operation<Void> draw) {
        tactile$lifted(g, () -> draw.call(g, font, tick, mouseX, mouseY, mode, focused));
    }
    *///?} elif >=1.21.9 {
    /*@WrapMethod(method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;IIIZZ)V")
    private void tactile$lift(GuiGraphicsExtractor g, Font font, int tick, int mouseX, int mouseY, boolean focused, boolean insert, Operation<Void> draw) {
        tactile$lifted(g, () -> draw.call(g, font, tick, mouseX, mouseY, focused, insert));
    }
    *///?} else {
    /*@WrapMethod(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V")
    private void tactile$lift(GuiGraphicsExtractor g, int tick, int mouseX, int mouseY, boolean focused, Operation<Void> draw) {
        tactile$lifted(g, () -> draw.call(g, tick, mouseX, mouseY, focused));
    }
    *///?}

    @Unique
    private static void tactile$lifted(GuiGraphicsExtractor g, Runnable draw) {
        Minecraft mc = Minecraft.getInstance();
        boolean cut = TactileClient.chatLift() > 0; // no half a line at the top of the screen
        g.pose().pushMatrix();
        try {
            // An open chat screen draws its own lines, and ChatScreenLiftMixin has moved it all already.
            if (!(mc.gui.screen() instanceof ChatScreen)) g.pose().translate(0, -TactileClient.chatLift());
            //? if >=1.21.9 {
            if (cut) g.enableScissor(0, TactileClient.chatTop(mc), g.guiWidth(), g.guiHeight());
            //?} else {
            /*// This version counts the cut from the top of the screen, whatever has been moved.
            if (cut) g.enableScissor(0, TactileClient.chatTop(mc) - (int) TactileClient.chatLift(), g.guiWidth(), g.guiHeight());
            *///?}
            draw.run();
        } finally {
            if (cut) g.disableScissor();
            g.pose().popMatrix();
        }
    }
}
