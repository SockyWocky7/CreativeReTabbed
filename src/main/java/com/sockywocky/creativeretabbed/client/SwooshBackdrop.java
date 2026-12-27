package com.sockywocky.creativeretabbed.client;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

public final class SwooshBackdrop {

    public static final SwooshBackdrop BEHIND = new SwooshBackdrop();
    static final SwooshBackdrop LAST_FRAME = new SwooshBackdrop();
    static final SwooshBackdrop LAST_PANEL = new SwooshBackdrop();

    // State
    private RenderTarget copy;

    // Construction
    private SwooshBackdrop() {}

    // Copying the frame
    public void capture(GuiGraphics g) {
        copy = copyFrame(g, copy);
    }

    void captureShown() {
        copy = copyFrom(Minecraft.getInstance().getMainRenderTarget().frameBufferId, copy);
    }

    static RenderTarget copyFrame(GuiGraphics g, RenderTarget into) {
        g.flush();
        return copyFrom(GlStateManager.getBoundFramebuffer(), into);
    }

    private static RenderTarget copyFrom(int source, RenderTarget into) {
        RenderTarget copy = into;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width;
        int h = main.height;
        try (GlScope scope = GlScope.capture()) {
            if (copy == null) {
                copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            } else if (copy.width != w || copy.height != h) {
                copy.resize(w, h, Minecraft.ON_OSX);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, copy.frameBufferId);
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0f, 0f, 0f, 1f);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.clearColor(0f, 0f, 0f, 0f);
        }
        return copy;
    }

    // Drawing it back
    public void cover(GuiGraphics g, float alpha) {
        g.flush();
        if (copy == null || alpha <= 0f) {
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        float right = (float) (window.getWidth() / window.getGuiScale());
        float bottom = (float) (window.getHeight() / window.getGuiScale());
        try (GlScope scope = GlScope.captureOnScreen()) {
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            RenderSystem.setShaderColor(1f, 1f, 1f, Math.min(1f, alpha));
            Matrix4f pose = g.pose().last().pose();
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_TEX);
            quad.addVertex(pose, 0f, 0f, 0f).setUv(0f, 1f);
            quad.addVertex(pose, 0f, bottom, 0f).setUv(0f, 0f);
            quad.addVertex(pose, right, bottom, 0f).setUv(1f, 0f);
            quad.addVertex(pose, right, 0f, 0f).setUv(1f, 1f);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        }
    }
}
