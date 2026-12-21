package com.sockywocky.creativeretabbed.client;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

final class BannerGlow implements Supplier<GlassDropdown.Palette> {

    // Constants
    private static final float LIGHT_TINT = 0.75f;
    private static final float DARK_TINT = 0.65f;
    private static final float DARK_SHADE = 0.55f;
    private static final float NEUTRAL_SHADE = 0.5f;
    private static final float NEUTRAL_SHEEN = 0.35f;
    private static final float EASE_MS = 160f;
    private static final int SPEC_SAMPLES = 13;
    private static final int PIXEL_CHANGE = 24;
    private static final float REDRAWN_SHARE = 0.6f;

    private record Look(int light, int dark, int hint, boolean rainbow) {}

    // State
    private final ResourceLocation texture;
    private final Look still;
    private final Map<Integer, Look> looks = new HashMap<>();
    private int light;
    private int dark;
    private int hint;
    private long lastNanos;

    // Construction
    BannerGlow(ResourceLocation id) {
        ResourceLocation art = SectionArt.textureFor(id);
        NativeImage image = art == null ? null : image(art);
        if (image == null) {
            this.texture = null;
            this.still = restingLook(specPixels(id, art));
            return;
        }
        int[][] frames = new int[Math.max(1, image.getHeight() / BannerTextures.HEIGHT)][];
        for (int f = 0; f < frames.length; f++) {
            frames[f] = pixels(image, f);
        }
        var anim = BannerAnimation.get(art);
        boolean followed = anim.isPresent() && anim.get().cycles() && redrawn(frames);
        this.texture = followed ? art : null;
        this.still = followed ? null : restingLook(resting(frames));
    }

    // Current palette
    @Override
    public GlassDropdown.Palette get() {
        int frame = texture == null ? 0 : BannerAnimation.get(texture)
                .map(anim -> BannerAnimation.currentFrame(texture, anim, false))
                .orElse(0);
        Look look = texture == null ? still : looks.computeIfAbsent(frame, this::lookAt);
        boolean moving = Config.ANIM_ENABLED.get();
        long now = System.nanoTime();
        float k = moving && lastNanos != 0L
                ? (float) (1d - Math.exp(-(now - lastNanos) / 1_000_000d / EASE_MS)) : 1f;
        lastNanos = now;
        light = ease(light, look.light(), k);
        dark = ease(dark, look.dark(), k);
        hint = look.hint() == 0 ? 0 : ease(hint == 0 ? look.hint() : hint, look.hint(), k);

        return new GlassDropdown.Palette(light, dark, WhiteTooltip.BACKGROUND, look.rainbow(), hint);
    }

    static int ease(int from, int to, float k) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF;
            float step = ((to >>> shift & 0xFF) - a) * k;
            out |= a + (int) (step > 0f ? Math.ceil(step) : Math.floor(step)) << shift;
        }
        return out;
    }

    static boolean redrawn(int[][] frames) {
        for (int[] frame : frames) {
            int changed = 0;
            for (int i = 0; i < frame.length; i++) {
                if (differs(frame[i], frames[0][i])) {
                    changed++;
                }
            }
            if (changed >= REDRAWN_SHARE * frame.length) {
                return true;
            }
        }
        return false;
    }

    static int[] resting(int[][] frames) {
        int[] out = new int[frames[0].length];
        int[] seen = new int[frames.length];
        for (int i = 0; i < out.length; i++) {
            for (int f = 0; f < frames.length; f++) {
                seen[f] = frames[f][i];
            }
            Arrays.sort(seen);
            int longest = 0;
            int run = 0;
            for (int f = 0; f < seen.length; f++) {
                run = f > 0 && seen[f] == seen[f - 1] ? run + 1 : 1;
                if (run > longest) {
                    longest = run;
                    out[i] = seen[f];
                }
            }
        }
        return out;
    }

    private static boolean differs(int a, int b) {
        for (int shift = 0; shift < 32; shift += 8) {
            if (Math.abs((a >>> shift & 0xFF) - (b >>> shift & 0xFF)) > PIXEL_CHANGE) {
                return true;
            }
        }
        return false;
    }

    // Looks
    private Look lookAt(int frame) {
        NativeImage image = image(texture);
        int[] pixels = image == null ? new int[0] : pixels(image, frame);
        int main = BannerTint.dominant(pixels);
        return look(pixels, main, main == 0 ? 0 : BannerTint.accent(pixels, main));
    }

    private static Look restingLook(int[] pixels) {
        return look(pixels, BannerTint.trace(pixels), 0);
    }

    private static Look look(int[] pixels, int main, int hint) {
        if (BannerTint.isRainbow(pixels)) {
            return rainbow();
        }
        return main == 0 ? neutral(BannerTint.highlight(pixels)) : tinted(main, hint);
    }

    private static Look plain() {
        GlassDropdown.Palette plain = GlassDropdown.Palette.standard();
        return new Look(plain.light(), plain.dark(), 0, false);
    }

    private static Look rainbow() {
        GlassDropdown.Palette plain = GlassDropdown.Palette.standard();
        return new Look(plain.light(), plain.dark(), 0, true);
    }

    private static Look tinted(int main, int hint) {
        GlassDropdown.Palette plain = GlassDropdown.Palette.standard();
        return new Look(ColorUtil.lerpArgb(LIGHT_TINT, plain.light(), main),
                ColorUtil.lerpArgb(DARK_TINT, plain.dark(), BannerTint.scaled(main, DARK_SHADE)), hint, false);
    }

    private static Look neutral(int highlight) {
        GlassDropdown.Palette plain = GlassDropdown.Palette.standard();
        if ((highlight >> 8 & 0xFF) <= (plain.light() >> 8 & 0xFF)) {
            return plain();
        }
        return new Look(highlight, ColorUtil.lerpArgb(NEUTRAL_SHADE, plain.dark(), highlight),
                ColorUtil.lerpArgb(NEUTRAL_SHEEN, highlight, 0xFFFFFFFF), false);
    }

    // Pixels
    private static NativeImage image(ResourceLocation texture) {
        return Minecraft.getInstance().getTextureManager().getTexture(texture, null) instanceof DynamicTexture art
                ? art.getPixels() : null;
    }

    private static int[] pixels(NativeImage image, int frame) {
        int width = image.getWidth();
        int top = Math.min(frame * BannerTextures.HEIGHT, Math.max(0, image.getHeight() - SectionBanner.HEIGHT));
        int[] out = new int[width * Math.min(SectionBanner.HEIGHT, image.getHeight())];
        for (int i = 0; i < out.length; i++) {
            out[i] = BannerTextures.argb(image.getPixelRGBA(i % width, top + i / width));
        }
        return out;
    }

    private static int[] specPixels(ResourceLocation id, ResourceLocation art) {
        if (art != null || !Config.hasStyleOverride(id) && ForeignSections.find(id) != null) {
            return new int[0];
        }
        ColorSpec spec = Config.bannerColorFor(id);
        int[] out = new int[SPEC_SAMPLES];
        for (int i = 0; i < out.length; i++) {
            out[i] = WhiteTooltip.sample(spec, i / (out.length - 1f));
        }
        return out;
    }
}
