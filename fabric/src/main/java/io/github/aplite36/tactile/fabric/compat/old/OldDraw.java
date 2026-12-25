//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.compat.old;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/^* The newer drawing calls that 1.21.1's GuiGraphics doesn't have. ^/
public final class OldDraw {
    private OldDraw() {
    }

    public static void blitSprite(GuiGraphics g, Identifier sprite, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        g.blitSprite(sprite, x, y, width, height);
        RenderSystem.disableBlend();
    }

    public static void blit(GuiGraphics g, Identifier texture, int x, int y, float u, float v, int width, int height,
                            int regionWidth, int regionHeight, int textureWidth, int textureHeight, int color) {
        RenderSystem.enableBlend();
        g.setColor((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f);
        g.blit(texture, x, y, width, height, u, v, regionWidth, regionHeight, textureWidth, textureHeight);
        g.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    /^* Items and tooltips are drawn nearer than the rest here, so forget the depths to draw over them. ^/
    public static void nextStratum(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    public static Pose pose(GuiGraphics graphics) {
        return new Pose(graphics.pose());
    }

    /^* The flat matrix calls of newer versions, on the three-dimensional one. ^/
    public record Pose(PoseStack stack) {
        public void pushMatrix() {
            stack.pushPose();
        }

        public void popMatrix() {
            stack.popPose();
        }

        public void translate(float x, float y) {
            stack.translate(x, y, 0);
        }

        public void scale(float x, float y) {
            stack.scale(x, y, 1);
        }
    }
}
*///?}
