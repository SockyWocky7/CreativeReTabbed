package com.sockywocky.creativeretabbed.client;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sockywocky.creativeretabbed.GuardLog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

final class PixelText {

    // Construction
    private PixelText() {}

    // Constants and caches
    private static final int MASK_LIMIT = 128;

    // Mask data
    private record Mask(int w, int h, boolean[] on) {}

    private static final Map<String, Mask> MASKS = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Mask> eldest) {
            return size() > MASK_LIMIT;
        }
    };

    private static final Set<String> FAILED = new HashSet<>();

    static void invalidate() {
        MASKS.clear();
        FAILED.clear();
    }

    // Drawing
    static boolean draw(GuiGraphics g, Font font, Component text, int x, int y, GradientSpec spec, boolean shadow,
            int shadowDx, int shadowDy, float shadowBrightness) {
        int width = font.width(text);
        if (width <= 0 || text.getString().isBlank()) {
            return true;
        }
        int scale = TwoToneText.pixelScale();
        String maskKey = scale + "|" + width + "|" + text.getStyle().hashCode() + "|" + text.getString();
        if (FAILED.contains(maskKey)) {
            return false;
        }
        ResourceLocation texture;
        int tw;
        int th;
        try {
            Mask mask = MASKS.get(maskKey);
            if (mask == null) {
                mask = renderMask(g, font, text, width, scale);
                if (mask == null) {
                    return false;
                }
                MASKS.put(maskKey, mask);
            }
            tw = mask.w();
            th = mask.h();
            texture = texture(maskKey, mask, spec, scale);
        } catch (RuntimeException e) {
            if (FAILED.size() >= MASK_LIMIT) {
                FAILED.clear();
            }
            FAILED.add(maskKey);
            GuardLog.report("per-pixel title text failed; falling back to per-letter colors", e);
            return false;
        }
        int h = font.lineHeight;
        g.flush();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            if (shadow) {
                RenderSystem.setShaderColor(shadowBrightness, shadowBrightness, shadowBrightness, 1f);
                g.blit(texture, x + shadowDx, y + shadowDy, width, h, 0f, 0f, tw, th, tw, th);
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            }
            g.blit(texture, x, y, width, h, 0f, 0f, tw, th, tw, th);
        } finally {
            if (!blend) {
                RenderSystem.disableBlend();
            }
        }
        return true;
    }

    // Gradient texture
    private static ResourceLocation texture(String maskKey, Mask mask, GradientSpec spec, int scale) {
        String key = "t|" + maskKey + "|" + spec.encode();
        ResourceLocation cached = GradientTextures.cached(key);
        if (cached != null) {
            return cached;
        }
        int cell = spec.fine() ? 1 : scale;
        int w = mask.w();
        int h = mask.h();
        NativeImage image = new NativeImage(w, h, true);
        GradientPaint.Palette palette = GradientTextures.palette(spec);
        for (int py = 0; py < h; py++) {
            int cy = py / cell;
            float ny = ((cy + 0.5f) * cell) / h;
            for (int px = 0; px < w; px++) {
                if (!mask.on()[py * w + px]) {
                    image.setPixelRGBA(px, py, 0);
                    continue;
                }
                int cx = px / cell;
                float nx = ((cx + 0.5f) * cell) / w;
                int argb = GradientPaint.pick(palette, GradientPaint.t(spec, nx, ny), cx, cy);
                image.setPixelRGBA(px, py, FastColor.ABGR32.fromArgb32(argb));
            }
        }
        return GradientTextures.register(key, image);
    }

    // Mask rendering
    private static Mask renderMask(GuiGraphics outer, Font font, Component text, int width, int scale) {
        Minecraft mc = Minecraft.getInstance();
        int w = width * scale;
        int h = font.lineHeight * scale;
        outer.flush();
        NativeImage image;
        try (GlScope scope = GlScope.capture()) {
            TextureTarget target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            Matrix4fStack modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            try {
                target.setClearColor(0f, 0f, 0f, 0f);
                target.clear(Minecraft.ON_OSX);
                target.bindWrite(true);
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0f, w, h, 0f, 1000f, 3000f),
                        VertexSorting.ORTHOGRAPHIC_Z);
                modelView.translation(0f, 0f, -2000f);
                RenderSystem.applyModelViewMatrix();
                GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
                g.pose().pushPose();
                g.pose().scale(scale, scale, 1f);
                g.drawString(font, text, 0, 0, 0xFFFFFFFF, false);
                g.pose().popPose();
                g.flush();
                target.unbindWrite();
                image = Screenshot.takeScreenshot(target);
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
                target.destroyBuffers();
            }
        }
        boolean[] on = new boolean[w * h];
        boolean visible = false;
        try {
            int iw = Math.min(w, image.getWidth());
            int ih = Math.min(h, image.getHeight());
            for (int py = 0; py < ih; py++) {
                for (int px = 0; px < iw; px++) {
                    int abgr = image.getPixelRGBA(px, py);
                    on[py * w + px] = (abgr & 0xFF) > 127;
                    visible |= on[py * w + px];
                }
            }
        } finally {
            image.close();
        }
        return visible ? new Mask(w, h, on) : null;
    }
}
