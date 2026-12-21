package com.sockywocky.creativeretabbed.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

final class GlassDropdown {

    // Constants
    static final float Z = 200f;
    private static final int HOVER = 0x599A9A9A;
    private static final int EDGE_LIGHT = 0xFF5E5E5E;
    private static final int EDGE_DARK = 0xFF343434;
    private static final float TINT_DARK = 0.55f;
    private static final int HUE_SPAN = 160;
    private static final long HUE_TURN_MS = 90_000;
    private static final int HUE_STEP = 4;
    private static final int HINT_SPAN = 96;
    private static final long HINT_TURN_MS = 14_000;
    private static final float HINT_MAX = 0.9f;
    private static final long SWEEP_TURN_MS = 15_000;
    private static final float SWEEP_SHARE = 1f / 3f;
    private static final float SWEEP_HALF = 0.45f;
    private static final float SWEEP_NOTCH = SWEEP_SHARE / 8f;
    private static final float SWEEP_EASE_MS = 90f;
    private static final float SWEEP_GAP_SPEED = 4f;

    // Sweep state
    private static float sweepTurn;
    private static float sweepPush;
    private static long sweepStamp;

    record Palette(int light, int dark, int fill, boolean rainbow, int hint, boolean sweeping) {

        Palette(int light, int dark, int fill) {
            this(light, dark, fill, false, 0);
        }

        Palette(int light, int dark, int fill, boolean rainbow, int hint) {
            this(light, dark, fill, rainbow, hint, false);
        }

        private boolean varied() {
            return rainbow || hint != 0;
        }

        int colorAt(int px, int py, int x, int y, int width, int height) {
            int color;
            if (rainbow) {
                color = rainbowAt(px, py);
            } else {
                float at = (px - x + py - y) / (float) Math.max(1, width + height);
                color = FastColor.ARGB32.lerp(Mth.clamp(at, 0f, 1f), light, dark);
                if (hint != 0) {
                    color = FastColor.ARGB32.lerp(sweeping ? sweepAt(at) : patchAt(px, py), color, hint);
                }
            }
            return color;
        }

        static Palette standard() {
            return new Palette(EDGE_LIGHT, EDGE_DARK, WhiteTooltip.BACKGROUND);
        }

        static Palette of(int argb) {
            int dark = FastColor.ARGB32.lerp(TINT_DARK, argb, argb & 0xFF000000);
            return new Palette(argb, dark, WhiteTooltip.BACKGROUND);
        }
    }

    // Construction
    private GlassDropdown() {
    }

    // Frame
    static void begin(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0f, 0f, Z);
    }

    static void end(GuiGraphics g) {
        g.pose().popPose();
    }

    // Panels and rows
    static void panel(GuiGraphics g, int x, int y, int width, int height) {
        panel(g, x, y, width, height, Palette.standard());
    }

    static void panel(GuiGraphics g, int x, int y, int width, int height, Palette palette) {
        int right = x + width;
        int bottom = y + height;
        int fill = palette.fill();
        g.fill(x, y, right, bottom, fill);
        g.fill(x, y - 1, right, y, fill);
        g.fill(x, bottom, right, bottom + 1, fill);
        g.fill(x - 1, y, x, bottom, fill);
        g.fill(right, y, right + 1, bottom, fill);
        edge(g, x, y, width, height, palette);
    }

    static void outline(GuiGraphics g, int x, int y, int width, int height, Palette palette) {
        edge(g, x, y, width, height, palette);
    }

    static void row(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        if (hovered) {
            g.fill(x + 1, y, x + width - 1, y + height, HOVER);
        }
    }

    private static void edge(GuiGraphics g, int x, int y, int width, int height, Palette palette) {
        int right = x + width;
        int bottom = y + height;
        int step = palette.varied() ? HUE_STEP : Math.max(width, height);
        VertexConsumer buffer = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = g.pose().last().pose();
        for (int left = x; left < right; left += step) {
            int end = Math.min(left + step, right);
            for (int row : new int[] {y, bottom - 1}) {
                int from = palette.colorAt(left, row, x, y, width, height);
                int to = palette.colorAt(end, row, x, y, width, height);
                strip(buffer, pose, left, row, end, row + 1, from, from, to, to);
            }
        }
        for (int top = y + 1; top < bottom - 1; top += step) {
            int end = Math.min(top + step, bottom - 1);
            for (int column : new int[] {x, right - 1}) {
                int from = palette.colorAt(column, top, x, y, width, height);
                int to = palette.colorAt(column, end, x, y, width, height);
                strip(buffer, pose, column, top, column + 1, end, from, to, to, from);
            }
        }
        g.flush();
    }

    private static float drift(long turnMs) {
        return Config.ANIM_ENABLED.get() ? (System.currentTimeMillis() % turnMs) / (float) turnMs : 0f;
    }

    private static float patchAt(int x, int y) {
        float wave = Math.max(0f, Mth.sin(((x + y) / (float) HINT_SPAN - drift(HINT_TURN_MS)) * Mth.TWO_PI));
        return wave * wave * wave * HINT_MAX;
    }

    private static float sweepAt(float at) {
        float turn = Config.ANIM_ENABLED.get() ? sweepTurn() : SWEEP_SHARE / 2f;
        if (turn >= SWEEP_SHARE) {
            return 0f;
        }
        float center = Mth.lerp(turn / SWEEP_SHARE, -SWEEP_HALF, 1f + SWEEP_HALF);
        float off = Math.abs(at - center) / SWEEP_HALF;
        return off >= 1f ? 0f : 0.5f + 0.5f * Mth.cos(off * Mth.PI);
    }

    static void pushSweep(double notches) {
        sweepPush = Mth.clamp(sweepPush + (float) notches * SWEEP_NOTCH, -SWEEP_SHARE, SWEEP_SHARE);
    }

    private static float sweepTurn() {
        long now = Util.getMillis();
        long passed = now - sweepStamp;
        sweepStamp = now;
        sweepTurn = Mth.frac(sweepTurn + (passed % SWEEP_TURN_MS) / (float) SWEEP_TURN_MS);
        float step = sweepPush * (1f - (float) Math.exp(-passed / SWEEP_EASE_MS));
        if (Math.abs(sweepPush) > 0.0005f) {
            sweepTurn = scrolled(sweepTurn, step);
            sweepPush -= step;
        }
        return sweepTurn;
    }

    private static float scrolled(float turn, float step) {
        float length = SWEEP_SHARE + (1f - SWEEP_SHARE) / SWEEP_GAP_SPEED;
        float at = turn <= SWEEP_SHARE ? turn : SWEEP_SHARE + (turn - SWEEP_SHARE) / SWEEP_GAP_SPEED;
        at = Mth.positiveModulo(at + step, length);
        return at <= SWEEP_SHARE ? at : SWEEP_SHARE + (at - SWEEP_SHARE) * SWEEP_GAP_SPEED;
    }

    private static int rainbowAt(int x, int y) {
        float hue = (x + y) / (float) HUE_SPAN - drift(HUE_TURN_MS);
        return 0xFF000000 | Mth.hsvToRgb(hue - Mth.floor(hue), 0.6f, 0.95f);
    }

    static int pointerDepth(int i, int size) {
        return Math.min(i + 1, 2 * size - i);
    }

    static void arrow(GuiGraphics g, int edgeX, int midY, int dir, int length, int x, int y, int width, int height,
            Palette palette, boolean lit) {
        int base = 0xFF000000 | palette.fill();
        for (int i = 0; i < length * 2; i++) {
            int tip = pointerDepth(i, length);
            int py = midY - length + i;
            for (int k = 0; k < tip; k++) {
                g.fill(edgeX + k * dir, py, edgeX + k * dir + 1, py + 1, base);
                if (lit) {
                    g.fill(edgeX + k * dir, py, edgeX + k * dir + 1, py + 1, HOVER);
                }
            }
            int px = edgeX + tip * dir;
            g.fill(px, py, px + 1, py + 1, palette.colorAt(px, py, x, y, width, height));
            if (tip + 1 < length) {
                g.fill(px + dir, py, px + dir + 1, py + 1, palette.fill());
            }
        }
    }

    private static void strip(VertexConsumer buffer, Matrix4f pose, int x1, int y1, int x2, int y2, int topLeft,
            int bottomLeft, int bottomRight, int topRight) {
        buffer.addVertex(pose, x1, y1, 0f).setColor(topLeft);
        buffer.addVertex(pose, x1, y2, 0f).setColor(bottomLeft);
        buffer.addVertex(pose, x2, y2, 0f).setColor(bottomRight);
        buffer.addVertex(pose, x2, y1, 0f).setColor(topRight);
    }

    static int rowText(boolean current, boolean enabled) {
        if (!enabled) {
            return GlassSkin.disabledTextColor();
        }
        return current ? GlassSkin.accent() : GlassSkin.titleTextColor();
    }

    // Dropdown box
    static void box(GuiGraphics g, Font font, int x, int y, int width, int height, Component label,
            boolean hovered, boolean open) {
        GlassSkin.widgetBox(g, x, y, width, height, hovered || open);
        String text = font.plainSubstrByWidth(label.getString(), Math.max(0, width - 18));
        g.drawString(font, text, x + 5, y + (height - 8) / 2, GlassSkin.titleTextColor(), GlassSkin.shadow());
        ToolGlyph.DROPDOWN.draw(g, x + width - 10, y + (height - 3) / 2, GlassSkin.titleTextColor(), false);
    }
}
