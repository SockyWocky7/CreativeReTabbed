package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.GuiGraphics;

final class GlassArrow {

    // Constants
    static final int W = 14;
    static final int H = 26;
    static final int MARGIN = 2;
    private static final int PAD = 2;
    private static final int EDGE_HIT_W = 26;
    private static final float EDGE_HIT_HEIGHT = 0.7f;

    private static final float SECONDS = 0.16f;
    private static final float DRIFT = 4f;
    private static final float REST_ALPHA = 0.55f;
    private static final float HOVER_TINT = 0.4f;

    // State
    private static final float[] EDGE_EXPAND = new float[2];
    private float expand;

    // Placement
    static int top(int screenHeight) {
        return screenHeight / 2 - H / 2;
    }

    static int leftX() {
        return MARGIN;
    }

    static int rightX(int screenWidth) {
        return screenWidth - MARGIN - W;
    }

    private static int hitHeight(int screenHeight) {
        return Math.round(screenHeight * EDGE_HIT_HEIGHT);
    }

    static boolean containsEdge(double mouseX, double mouseY, boolean right, int screenWidth, int screenHeight) {
        int left = right ? screenWidth - EDGE_HIT_W : 0;
        int height = hitHeight(screenHeight);
        int top = (screenHeight - height) / 2;
        return mouseX >= left && mouseX < left + EDGE_HIT_W && mouseY >= top && mouseY < top + height;
    }

    static boolean containsBack(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x - PAD && mouseX < x + W + PAD && mouseY >= y - PAD && mouseY < y + H + PAD;
    }

    // Rendering
    static void renderEdge(GuiGraphics g, int x, int y, boolean right, boolean hovered, float delta, float hint) {
        int side = right ? 1 : 0;
        float at = approach(EDGE_EXPAND[side], hovered, delta);
        EDGE_EXPAND[side] = at;
        ScreenSwoosh.edgeArrow(g, right, (canvas, opacity) -> paint(canvas, x, y, right, at, hint, opacity, true));
    }

    void render(GuiGraphics g, int x, int y, boolean right, boolean hovered, float delta) {
        expand = approach(expand, hovered, delta);
        paint(g, x, y, right, expand, 0f, 1f, false);
    }

    private static float approach(float expand, boolean hovered, float delta) {
        float target = hovered ? 1f : 0f;
        if (!Config.ANIM_ENABLED.get()) {
            return target;
        }
        float step = delta / SECONDS;
        return expand < target ? Math.min(target, expand + step) : Math.max(target, expand - step);
    }

    private static void paint(GuiGraphics g, int x, int y, boolean right, float expand, float hint, float opacity,
            boolean tinted) {
        float eased = expand * expand * (3f - 2f * expand);
        float drift = eased * DRIFT;
        float alpha = REST_ALPHA + (1f - REST_ALPHA) * Math.max(eased, hint);
        int lit = tinted ? MenuSkin.mixColor(GlassSkin.titleTextColor(), GlassSkin.accent(), HOVER_TINT)
                : GlassSkin.titleTextColor();
        int color = MenuSkin.mixColor(GlassSkin.bodyTextColor(), lit, eased);
        if (hint > 0f) {
            color = MenuSkin.mixColor(color, GlassSkin.accentBright(), hint * 0.85f);
        }
        int shift = Math.round(right ? -drift : drift);
        ToolGlyph glyph = right ? ToolGlyph.CHEVRON_RIGHT : ToolGlyph.CHEVRON_LEFT;
        glyph.drawCentered(g, x + shift, y, W, H, MenuSkin.fade(color, alpha * opacity), GlassSkin.shadow());
    }
}
