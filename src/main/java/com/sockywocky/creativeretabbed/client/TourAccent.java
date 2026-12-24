package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

final class TourAccent {

    // Constants
    private static final float TEXT_LIFT = 0.5f;
    private static final float BAND_TINT = 0.65f;

    // Construction
    private TourAccent() {
    }

    // Colors
    static int color(Config.Tour tour) {
        AccentFade.Shade shade = MenuSection.of(tour).shade;
        return shifted(shade.hue(), shade.saturation(), shade.value());
    }

    static int text(Config.Tour tour) {
        return FastColor.ARGB32.lerp(TEXT_LIFT, color(tour), 0xFFFFFFFF);
    }

    static GlassDropdown.Palette edge(Config.Tour tour) {
        return swept(tour, 0xFF6A6A6A, 0xFF3C3C3C);
    }

    static GlassDropdown.Palette outline(Config.Tour tour) {
        return swept(tour, 0xFFC0C0C0, 0xFF707070);
    }

    private static GlassDropdown.Palette swept(Config.Tour tour, int lit, int shaded) {
        int band = FastColor.ARGB32.lerp(BAND_TINT, lit, color(tour));
        return new GlassDropdown.Palette(lit, shaded, WhiteTooltip.BACKGROUND, false, band, true);
    }

    private static int shifted(float degrees, float saturationScale, float valueScale) {
        float[] hsv = ColorUtil.rgbToHsv(MenuSkin.accentSwatch());
        float hue = (hsv[0] * 360f + degrees + 360f) % 360f;
        float rest = 1f - hsv[1];
        float saturation = Mth.clamp((1f - rest * rest * rest) * saturationScale, 0f, 1f);
        return MenuSkin.hsvToRgb(hue, saturation, Math.min(1f, hsv[2] * valueScale));
    }
}
