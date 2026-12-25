package io.github.aplite36.tactile.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;

/** Moves the chat box and its suggestions up above the docked on-screen keyboard. */
@Mixin(ChatScreen.class)
public class ChatScreenLiftMixin {
    @WrapMethod(method = "extractRenderState")
    private void tactile$lift(GuiGraphicsExtractor g, Operation<Void> draw) {
        g.pose().pushMatrix();
        try {
            g.pose().translate(0, -TactileClient.chatLift());
            draw.call(g);
        } finally {
            g.pose().popMatrix();
        }
    }
}
