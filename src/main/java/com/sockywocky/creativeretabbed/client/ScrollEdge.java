package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

final class ScrollEdge {

    // Constants
    static final int PAD = 4;
    private static final int FADE_H = 12;
    private static final int SHADE = 0x90000000;

    // Construction
    private ScrollEdge() {}

    // Line along an edge
    static void rule(GuiGraphics g, int x, int y, int width) {
        rule(g, x, y, width, 1f);
    }

    static void rule(GuiGraphics g, int x, int y, int width, float alpha) {
        g.fill(x, y, x + width, y + 1, MenuSkin.fade(GlassSkin.ruleColor(), alpha));
    }

    static void fades(GuiGraphics g, int x, int y, int width, int height, double above, double below) {
        int fadeH = Math.min(FADE_H, height / 3);
        int top = MenuSkin.fade(SHADE, strength(above));
        int bottom = MenuSkin.fade(SHADE, strength(below));
        if (top >>> 24 != 0) {
            g.fillGradient(RenderType.guiOverlay(), x, y, x + width, y + fadeH, top, 0x00000000, 0);
        }
        if (bottom >>> 24 != 0) {
            g.fillGradient(RenderType.guiOverlay(), x, y + height - fadeH, x + width, y + height,
                    0x00000000, bottom, 0);
        }
    }

    static float strength(double hidden) {
        return (float) Mth.clamp(hidden / FADE_H, 0d, 1d);
    }
}
