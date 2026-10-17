package com.sockywocky.creativeretabbed.client;

import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.GuardLog;

final class RecoloredSprite {

    // Sprite paths and size
    private final ResourceLocation source;
    private final ResourceLocation recolored;
    private final int width;
    private final int height;

    // Build state
    private boolean built;
    private boolean failed;
    private Boolean fromPack;
    private MenuPixels.Palette builtFor;

    // Construction
    RecoloredSprite(ResourceLocation source, String recoloredPath, int width, int height) {
        this.source = source;
        this.recolored = ResourceLocation.fromNamespaceAndPath(source.getNamespace(), recoloredPath);
        this.width = width;
        this.height = height;
    }

    // Texture lookup
    ResourceLocation texture(MenuPixels.Palette palette) {
        if (palette == null || failed) {
            return source;
        }
        if (fromPack == null) {
            fromPack = PackArt.fromPack(source);
        }
        if (fromPack) {
            return source;
        }
        if (!built || !palette.equals(builtFor)) {
            if (!build(palette)) {
                failed = true;
                return source;
            }
            built = true;
            builtFor = palette;
        }
        return recolored;
    }

    void invalidate() {
        built = false;
        failed = false;
        fromPack = null;
        builtFor = null;
        Minecraft.getInstance().getTextureManager().release(recolored);
    }

    // Building the recolored image
    private boolean build(MenuPixels.Palette colors) {
        int[] shades = {
                0,
                toAbgr(colors.shadow()),
                toAbgr(MenuSkin.mixColor(colors.shadow(), colors.slot(), 0.36f)),
                toAbgr(colors.slot()),
                toAbgr(colors.panel()),
                toAbgr(colors.highlight())
        };
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(source); NativeImage image = NativeImage.read(in)) {
            NativeImage out = new NativeImage(width, height, true);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int abgr = x < image.getWidth() && y < image.getHeight() ? image.getPixelRGBA(x, y) : 0;
                    if ((abgr >>> 24) == 0) {
                        out.setPixelRGBA(x, y, 0);
                        continue;
                    }
                    int gray = abgr & 0xFF;
                    out.setPixelRGBA(x, y, shades[gray < 70 ? 1 : gray < 110 ? 2 : gray < 170 ? 3 : gray < 225 ? 4 : 5]);
                }
            }
            mc.getTextureManager().register(recolored, new DynamicTexture(out));
            return true;
        } catch (Exception e) {
            GuardLog.report("Could not recolor " + source, e);
            return false;
        }
    }

    // Color conversion
    private static int toAbgr(int argb) {
        int a = argb >>> 24;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }
}
