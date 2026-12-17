package com.sockywocky.creativeretabbed.client;

import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

final class HoverGlow {
    record Shape(Consumer<GuiGraphics> paint, int clipX1, int clipY1, int clipX2, int clipY2,
            Consumer<GuiGraphics> cover, boolean moving) {}

    // Constants
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "banner_editor/hover_glow");
    private static final long PERIOD_MS = 1200L;
    private static final float PEAK = 0.45f;
    private static final float STILL = 0.35f;
    private static final long REFRESH_MS = 80L;

    // Shared GPU resources
    private static TextureTarget target;
    private static DynamicTexture overlay;

    // Sample state
    private Object lastKey;
    private long refreshedAt;
    private long drawnAt;
    private long startedAt;
    private int w;
    private int h;
    private int scale;
    private boolean[] shape;
    private boolean[] cover;

    void draw(GuiGraphics g, Object key, Shape s, int x, int y, int bannerW, int bannerH, int guiPerPixel) {
        long now = Util.getMillis();
        boolean fresh = !key.equals(lastKey) || now - drawnAt > 100L;
        if (fresh) {
            startedAt = now;
            lastKey = key;
        }
        drawnAt = now;
        g.flush();
        if (fresh || s.moving() || now - refreshedAt >= REFRESH_MS) {
            refreshedAt = now;
            scale = guiPerPixel;
            w = bannerW * scale;
            h = bannerH * scale;
            shape = mask(s.paint());
            clip(shape, s);
            cover = s.cover() == null ? null : mask(s.cover());
        }
        compose(now - startedAt);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(ID, x, y, w, h, 0f, 0f, w, h, w, h);
    }

    // Offscreen silhouette
    private boolean[] mask(Consumer<GuiGraphics> paint) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null) {
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setClearColor(0f, 0f, 0f, 0f);
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
        }
        int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GlStateManager._disableScissorTest();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix();
        boolean[] out = new boolean[w * h];
        try (NativeImage image = new NativeImage(w, h, false)) {
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0f, w, h, 0f, 1000f, 3000f),
                    VertexSorting.ORTHOGRAPHIC_Z);
            modelView.translation(0f, 0f, -2000f);
            RenderSystem.applyModelViewMatrix();

            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            g.pose().scale(scale, scale, 1f);
            paint.accept(g);
            g.flush();

            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out[y * w + x] = (image.getPixelRGBA(x, h - 1 - y) >>> 24) > 10;
                }
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
            GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (scissor) {
                GlStateManager._enableScissorTest();
            }
        }
        return out;
    }

    private void clip(boolean[] m, Shape s) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (x < s.clipX1() * scale || x >= s.clipX2() * scale
                        || y < s.clipY1() * scale || y >= s.clipY2() * scale) {
                    m[y * w + x] = false;
                }
            }
        }
    }

    private void compose(long age) {
        boolean animate = Config.animOn(Config.ANIM_LAYER_HOVER);
        float wave = (float) Math.sin(age % PERIOD_MS / (double) PERIOD_MS * Math.PI * 2);
        int pulse = tint(wave > 0f, PEAK * Math.abs(wave));
        int light = tint(true, STILL);
        int dark = tint(false, STILL);

        upload();
        NativeImage pixels = overlay.getPixels();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int color = animate ? pulse : ((x + y) / (2 * scale) & 1) == 0 ? light : dark;
                pixels.setPixelRGBA(x, y, lit(y * w + x) ? color : 0);
            }
        }
        overlay.upload();
    }

    private boolean lit(int i) {
        return shape[i] && (cover == null || !cover[i]);
    }

    private static int tint(boolean white, float alpha) {
        return Math.round(255 * alpha) << 24 | (white ? 0xFFFFFF : 0);
    }

    private void upload() {
        if (overlay != null && overlay.getPixels() != null && overlay.getPixels().getWidth() == w
                && overlay.getPixels().getHeight() == h) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (overlay != null) {
            mc.getTextureManager().release(ID);
        }
        overlay = new DynamicTexture(new NativeImage(w, h, false));
        mc.getTextureManager().register(ID, overlay);
    }
}
