package com.sockywocky.creativeretabbed.client;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;

public final class GlScope implements AutoCloseable {

    // State
    private final int framebuffer;
    private final int[] viewport = new int[4];
    private final float[] shaderColor;
    private final Matrix4f projection;
    private final VertexSorting sorting;
    private final boolean blend;
    private final int blendSrcRgb;
    private final int blendDstRgb;
    private final int blendSrcAlpha;
    private final int blendDstAlpha;
    private final boolean depthTest;
    private final boolean scissor;
    private final int[] scissorBox = new int[4];

    // Construction
    public static GlScope capture() {
        return new GlScope(true);
    }

    public static GlScope captureOnScreen() {
        return new GlScope(false);
    }

    private GlScope(boolean offScreen) {
        framebuffer = GlStateManager.getBoundFramebuffer();
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        shaderColor = RenderSystem.getShaderColor().clone();
        projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        sorting = RenderSystem.getVertexSorting();
        blend = GL11.glIsEnabled(GL11.GL_BLEND);
        blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
        if (offScreen) {
            GlStateManager._disableScissorTest();
        }
    }

    // Restoring state
    @Override
    public void close() {
        RenderSystem.setProjectionMatrix(projection, sorting);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        Lighting.setupFor3DItems();
        if (blend) {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        } else {
            RenderSystem.disableBlend();
        }
        if (depthTest) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }
        if (scissor) {
            GlStateManager._enableScissorTest();
            GlStateManager._scissorBox(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        } else {
            GlStateManager._disableScissorTest();
        }
    }
}
