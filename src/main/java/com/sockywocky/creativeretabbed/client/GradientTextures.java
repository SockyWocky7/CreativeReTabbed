package com.sockywocky.creativeretabbed.client;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

public final class GradientTextures {
    // Construction
    private GradientTextures() {}

    // Constants
    private static final int PALETTE_LIMIT = 96;
    private static final int TEXTURE_LIMIT = 160;

    // Caches
    private static final Map<GradientSpec, GradientPaint.Palette> PALETTES =
            new LinkedHashMap<>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<GradientSpec, GradientPaint.Palette> eldest) {
                    return size() > PALETTE_LIMIT;
                }
            };

    private static final Map<String, ResourceLocation> TEXTURES = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() > TEXTURE_LIMIT) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    // State
    private static long nextId;

    // Palette and pixel scale
    public static GradientPaint.Palette palette(GradientSpec spec) {
        return PALETTES.computeIfAbsent(spec, GradientPaint::palette);
    }

    public static int pixelScale() {
        return TwoToneText.pixelScale();
    }

    public static void invalidate() {
        PixelText.invalidate();
        TEXTURES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        TEXTURES.clear();
    }

    // Texture creation
    public static ResourceLocation fill(GradientSpec spec, int w, int h, int scale) {
        String key = "f|" + spec.encode() + "|" + w + "x" + h + "@" + scale;
        ResourceLocation cached = TEXTURES.get(key);
        if (cached != null) {
            return cached;
        }
        int tw = w * scale;
        int th = h * scale;
        NativeImage image = new NativeImage(tw, th, false);
        GradientPaint.Palette palette = palette(spec);
        for (int py = 0; py < th; py++) {
            float ny = (py + 0.5f) / th;
            for (int px = 0; px < tw; px++) {
                float nx = (px + 0.5f) / tw;
                int argb = GradientPaint.pick(palette, GradientPaint.t(spec, nx, ny), px, py);
                image.setPixelRGBA(px, py, FastColor.ABGR32.fromArgb32(argb));
            }
        }
        return register(key, image);
    }

    static ResourceLocation register(String key, NativeImage image) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "gradient_fill/" + Long.toHexString(nextId++));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        TEXTURES.put(key, id);
        return id;
    }

    static ResourceLocation cached(String key) {
        return TEXTURES.get(key);
    }
}
