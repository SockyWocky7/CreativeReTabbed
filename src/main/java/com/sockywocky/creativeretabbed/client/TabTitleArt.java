package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class TabTitleArt {

    private static final float TOP_WHITE = 0.48f;
    private static final float BOTTOM_SATURATION = 1.2f;
    private static final float BOTTOM_VALUE = 0.66f;
    private static final float SHADOW_SATURATION = 1.4f;
    private static final float SHADOW_VALUE = 0.22f;

    private static final float END_SATURATION = 1.3f;
    private static final float END_VALUE = 0.52f;
    private static final int START_ALPHA = 0xF0;
    private static final int END_ALPHA = 0xD0;

    static final int LINE_DROP = 10;

    private TabTitleArt() {}

    static void title(GuiGraphics g, Font font, Component name, int x, int y, int accent, float alpha) {
        TwoToneText.draw(g, font, name, x, y, x + font.width(name), new TwoToneText.Look(
                tone(MenuSkin.mixColor(accent, 0xFFFFFFFF, TOP_WHITE), alpha),
                tone(shade(accent, BOTTOM_SATURATION, BOTTOM_VALUE), alpha),
                5f / 9f, false, tone(shade(accent, SHADOW_SATURATION, SHADOW_VALUE), alpha), 1, 1, null, false));
    }

    private static ColorSpec tone(int color, float alpha) {
        return ColorSpec.solid(scaled(color, alpha));
    }

    private static int shade(int argb, float saturation, float value) {
        float[] hsv = ColorUtil.rgbToHsv(argb);
        return withAlpha(ColorUtil.hsvToRgb(Mth.positiveModulo(hsv[0], 1f),
                Math.min(1f, hsv[1] * saturation), hsv[2] * value), argb >>> 24);
    }

    static int lineColor(int accent, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int color = MenuSkin.mixColor(accent, shade(accent, END_SATURATION, END_VALUE), t);
        return withAlpha(color, Mth.lerpInt(t, START_ALPHA, END_ALPHA));
    }

    static void line(GuiGraphics g, int x, int top, int bottom, int accent, int from, int length, float alpha) {
        if (bottom <= top) {
            return;
        }
        float span = Math.max(1, length);
        g.fillGradient(x, top, x + 2, bottom, scaled(lineColor(accent, from / span), alpha),
                scaled(lineColor(accent, (from + bottom - top) / span), alpha));
    }

    static void lineEnd(GuiGraphics g, int x, int top, int bottom, int fade, int accent, int from, int length,
            float alpha) {
        int fadeStart = Math.max(top, bottom - fade);
        line(g, x, top, fadeStart, accent, from, length, alpha);
        float span = Math.max(1, length);
        g.fillGradient(x, fadeStart, x + 2, bottom,
                scaled(lineColor(accent, (from + fadeStart - top) / span), alpha),
                lineColor(accent, 1f) & 0x00FFFFFF);
    }

    private static int scaled(int argb, float alpha) {
        return withAlpha(argb, Math.round((argb >>> 24) * alpha));
    }

    private static int withAlpha(int argb, int a) {
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
