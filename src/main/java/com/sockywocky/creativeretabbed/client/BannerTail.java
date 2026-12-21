package com.sockywocky.creativeretabbed.client;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;

import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

final class BannerTail {

    private BannerTail() {}

    // Shape
    static final int LENGTH = 128;
    private static final int BLUR_X = 32;
    private static final int BLUR_X_STEP = 2;
    private static final int BLUR_Y = 2;
    private static final int BLUR_Y_STEP = 24;
    private static final float DIM = 0.45f;
    private static final int DIM_RUN = 64;

    private static final int W = SectionBanner.WIDTH;
    private static final int H = SectionBanner.HEIGHT;

    // Cache
    private static final int CACHE_LIMIT = 128;

    private record Frame(NativeImage image, int frame) {}

    private static long nextId;
    private static final Map<Object, ResourceLocation> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Object, ResourceLocation> eldest) {
            if (size() > CACHE_LIMIT) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    static void draw(GuiGraphics g, ResourceLocation id, Component title, int x, int y, int right) {
        if (right <= x + 1 + W) {
            return;
        }
        ResourceLocation texture = SectionArt.textureFor(id);
        if (texture == null) {
            Section<?> foreign = Config.hasStyleOverride(id) ? null : ForeignSections.find(id);
            if (foreign == null || !title.getString().equals(CrtSection.titleOf(foreign).getString())) {
                draw(g, Config.bannerColorFor(id), x, y, right);
            }
            return;
        }
        if (!(Minecraft.getInstance().getTextureManager().getTexture(texture, null) instanceof DynamicTexture art)
                || art.getPixels() == null) {
            return;
        }
        NativeImage image = art.getPixels();
        var anim = BannerAnimation.get(texture);
        int frame = anim.isPresent() ? BannerAnimation.currentFrame(texture, anim.get(),
                SectionBanner.forcedPlaying() || SectionBanner.isHoveredNow(x + 1, y + 1)) : 0;
        blit(g, tailFor(new Frame(image, frame), image, frame * BannerTextures.HEIGHT), x + 1 + W, y + 1, right);
    }

    static void draw(GuiGraphics g, ColorSpec color, int x, int y, int right) {
        if (right <= x + 1 + W) {
            return;
        }
        ResourceLocation tail = CACHE.get(color);
        if (tail == null) {
            tail = register(color, extend(pixelsOf(color), W, H, LENGTH));
        }
        blit(g, tail, x + 1 + W, y + 1, right);
    }

    private static void blit(GuiGraphics g, ResourceLocation tail, int left, int top, int right) {
        int width = right - left;
        int near = Math.min(width, LENGTH);
        g.blit(tail, left, top, near, H, 0f, 0f, near, H, LENGTH, H);
        if (width > LENGTH) {
            g.blit(tail, left + LENGTH, top, width - LENGTH, H, LENGTH - 1, 0f, 1, H, LENGTH, H);
        }
    }

    // Sources
    private static ResourceLocation tailFor(Object key, NativeImage image, int top) {
        ResourceLocation cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int[] src = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (x < image.getWidth() && top + y < image.getHeight()) {
                    src[y * W + x] = BannerTextures.argb(image.getPixelRGBA(x, top + y));
                }
            }
        }
        return register(key, extend(src, W, H, LENGTH));
    }

    private static int[] pixelsOf(ColorSpec color) {
        int[] out = new int[W * H];
        if (color.ext() != null) {
            ResourceLocation fill = GradientTextures.fill(color.ext(), W, H, 1);
            if (Minecraft.getInstance().getTextureManager().getTexture(fill, null) instanceof DynamicTexture art
                    && art.getPixels() != null) {
                for (int i = 0; i < out.length; i++) {
                    out[i] = BannerTextures.argb(art.getPixels().getPixelRGBA(i % W, i / W));
                }
            }
            return out;
        }
        for (int i = 0; i < out.length; i++) {
            out[i] = color.isGradient() ? ColorUtil.lerpArgb(
                    BannerFill.fraction(color.direction(), i % W, i / W, W, H), color.color1(), color.color2())
                    : color.color1();
        }
        return out;
    }

    private static ResourceLocation register(Object key, int[] pixels) {
        NativeImage image = new NativeImage(LENGTH, H, false);
        for (int i = 0; i < pixels.length; i++) {
            image.setPixelRGBA(i % LENGTH, i / LENGTH, FastColor.ABGR32.fromArgb32(pixels[i]));
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "banner_tail/" + Long.toHexString(nextId++));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        CACHE.put(key, id);
        return id;
    }

    static int[] extend(int[] src, int w, int h, int length) {
        int[] out = new int[length * h];
        for (int k = 0; k < length; k++) {
            int rx = Math.min(BLUR_X, k / BLUR_X_STEP);
            float ry = Math.min(BLUR_Y, k / (float) BLUR_Y_STEP);
            float shade = 1f - DIM * Math.min(1f, k / (float) DIM_RUN);
            for (int y = 0; y < h; y++) {
                float a = 0f;
                float r = 0f;
                float g = 0f;
                float b = 0f;
                float weights = 0f;
                for (int dy = -BLUR_Y; dy <= BLUR_Y; dy++) {
                    float weight = Math.clamp(ry + 1f - Math.abs(dy), 0f, 1f);
                    if (weight == 0f) {
                        continue;
                    }
                    weights += weight;
                    int row = Math.clamp(y + dy, 0, h - 1) * w;
                    for (int j = k - rx; j <= k + rx; j++) {
                        int argb = src[row + column(j, w)];
                        float alpha = (argb >>> 24) * weight;
                        a += alpha;
                        r += (argb >> 16 & 0xFF) * alpha;
                        g += (argb >> 8 & 0xFF) * alpha;
                        b += (argb & 0xFF) * alpha;
                    }
                }
                if (a == 0) {
                    continue;
                }
                out[y * length + k] = Math.round(a / ((2 * rx + 1) * weights)) << 24
                        | Math.round(r * shade / a) << 16
                        | Math.round(g * shade / a) << 8
                        | Math.round(b * shade / a);
            }
        }
        return out;
    }

    private static int column(int k, int w) {
        if (k < 0) {
            return Math.max(0, w + k);
        }
        int i = k % (2 * w);
        return i < w ? w - 1 - i : i - w;
    }
}
