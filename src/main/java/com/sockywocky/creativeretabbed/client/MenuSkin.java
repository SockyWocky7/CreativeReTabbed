package com.sockywocky.creativeretabbed.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public final class MenuSkin {

    // Constants
    private static final String OWN_SCREEN_PACKAGE = "com.sockywocky.creativeretabbed.";

    private static final ResourceLocation MENU_LIST_BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/menu_list_background.png");
    private static final ResourceLocation INWORLD_MENU_LIST_BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");

    // Accent hue and tint cache
    private static final int BASE_HUE = 205;
    private static final Map<Integer, Integer> TINT_CACHE = new HashMap<>();
    private static int tintedHue = Integer.MIN_VALUE;
    private static int tintedSaturation = Integer.MIN_VALUE;
    private static int tintedColor = Integer.MIN_VALUE;
    private static final float[] BASE_HSV = ColorUtil.rgbToHsv(GlassSkin.DEFAULT_ACCENT);
    private static final float[] SHOWN_HSV = ColorUtil.rgbToHsv(0xFF77BDEF);

    // Own screen state
    private static Screen cachedScreen;
    private static boolean cachedOwnScreen;
    private static boolean previousWasOwn;

    // Construction
    private MenuSkin() {}

    public static int tint(int argb) {
        return shaded(argb, MenuSection.shown());
    }

    private static int shaded(int argb, AccentFade.Shade shade) {
        int base = baseTint(argb);
        return shade.equals(MenuSection.BLUE.shade) ? base
                : regrade(base, shade.hue(), shade.saturation(), shade.value());
    }

    private static int baseTint(int argb) {
        int hue = Config.menuAccentHue();
        int saturation = Config.menuAccentSaturation();
        int color = Config.menuAccentColor();
        if (hue != tintedHue || saturation != tintedSaturation || color != tintedColor) {
            TINT_CACHE.clear();
            tintedHue = hue;
            tintedSaturation = saturation;
            tintedColor = color;
        }
        Integer cached = TINT_CACHE.get(argb);
        if (cached != null) {
            return cached;
        }
        int shifted;
        if (color != Config.MENU_ACCENT_UNSET) {
            float[] picked = ColorUtil.rgbToHsv(color);
            shifted = regrade(argb, (picked[0] - BASE_HSV[0]) * 360f, picked[1] / BASE_HSV[1],
                    picked[2] / BASE_HSV[2]);
        } else if (hue == Config.MENU_ACCENT_NEUTRAL) {
            shifted = desaturate(argb);
        } else {
            shifted = regrade(argb, hue - BASE_HUE, saturation / 100f * SHOWN_HSV[1] / BASE_HSV[1],
                    SHOWN_HSV[2] / BASE_HSV[2]);
        }
        TINT_CACHE.put(argb, shifted);
        return shifted;
    }

    private static int desaturate(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        int value = Math.max(r, Math.max(g, b));
        return (argb & 0xFF000000) | (value << 16) | (value << 8) | value;
    }

    private static int regrade(int argb, float degrees, float saturationScale, float valueScale) {
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        if (delta <= 0.0001f) {
            return argb;
        }
        float h;
        if (max == r) {
            h = ((g - b) / delta) % 6f;
        } else if (max == g) {
            h = (b - r) / delta + 2f;
        } else {
            h = (r - g) / delta + 4f;
        }
        h = (h * 60f + degrees) % 360f;
        if (h < 0f) {
            h += 360f;
        }
        float s = Mth.clamp(delta / max * saturationScale, 0f, 1f);
        return (argb & 0xFF000000) | (hsvToRgb(h, s, Math.min(1f, max * valueScale)) & 0x00FFFFFF);
    }

    public static int hsvToRgb(float hue, float saturation, float value) {
        float c = value * saturation;
        float x = c * (1f - Math.abs((hue / 60f) % 2f - 1f));
        float m = value - c;
        float r;
        float g;
        float b;
        int segment = (int) (hue / 60f) % 6;
        switch (segment) {
            case 0 -> { r = c; g = x; b = 0f; }
            case 1 -> { r = x; g = c; b = 0f; }
            case 2 -> { r = 0f; g = c; b = x; }
            case 3 -> { r = 0f; g = x; b = c; }
            case 4 -> { r = x; g = 0f; b = c; }
            default -> { r = c; g = 0f; b = x; }
        }
        return 0xFF000000 | (Math.round((r + m) * 255f) << 16)
                | (Math.round((g + m) * 255f) << 8) | Math.round((b + m) * 255f);
    }

    // Color helpers
    public static int mixColor(int from, int to, float f) {
        int a = Mth.lerpInt(f, (from >>> 24) & 0xFF, (to >>> 24) & 0xFF);
        int r = Mth.lerpInt(f, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int gr = Mth.lerpInt(f, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = Mth.lerpInt(f, from & 0xFF, to & 0xFF);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    public static int fade(int argb, float alpha) {
        if (alpha >= 1f) {
            return argb;
        }
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, alpha));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public static int accent(int fallback) {
        return tint(fallback);
    }

    static int accentIn(MenuSection section) {
        return shaded(GlassSkin.DEFAULT_ACCENT, section.shade);
    }

    public static int accentSwatch() {
        return baseTint(GlassSkin.DEFAULT_ACCENT);
    }

    public static int buttonTextColor(boolean enabled, boolean hovered) {
        return !enabled ? 0xFFA0A0A0 : 0xFFFFFFFF;
    }

    // Drawing helpers
    public static void gradientOutline(GuiGraphics g, int x, int y, int width, int height,
            int top, int bottom) {
        g.fill(x, y, x + width, y + 1, top);
        g.fill(x, y + height - 1, x + width, y + height, bottom);
        g.fillGradient(x, y + 1, x + 1, y + height - 1, top, bottom);
        g.fillGradient(x + width - 1, y + 1, x + width, y + height - 1, top, bottom);
    }

    public static void contrastArea(GuiGraphics g, int x, int y, int width, int height) {
        Screen.renderMenuBackgroundTexture(g, Minecraft.getInstance().level == null
                ? MENU_LIST_BACKGROUND : INWORLD_MENU_LIST_BACKGROUND, x, y, 0f, 0f, width, height);
    }

    // Own screen detection
    public static boolean ownScreen(Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen != cachedScreen) {
            cachedScreen = screen;
            cachedOwnScreen = isOwnScreen(screen);
            previousWasOwn = cachedOwnScreen;
        }
        return cachedOwnScreen;
    }

    private static boolean isOwnScreen(Screen screen) {
        if (screen.getClass().getName().startsWith(OWN_SCREEN_PACKAGE)) {
            return true;
        }
        if (DevMode.isOurScreen(screen)) {
            return true;
        }
        return previousWasOwn && screen instanceof ConfirmScreen;
    }

    public static boolean isModConfigScreen(Screen screen) {
        return DevMode.isOurScreen(screen);
    }
}
