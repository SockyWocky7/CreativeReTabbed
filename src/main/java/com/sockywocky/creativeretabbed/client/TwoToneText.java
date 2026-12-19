package com.sockywocky.creativeretabbed.client;

import java.util.ArrayDeque;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

public final class TwoToneText {

    // Constants
    private static final int SCROLL_CYCLE_MS = 300;

    private static final int VERTICAL_BANDS = 3;

    private static final float SHADOW_BRIGHTNESS = 0.20f;

    // Construction
    private TwoToneText() {}

    // Render target state
    record Clip(int left, int top, int right, int bottom) {
        Clip intersect(Clip other) {
            return new Clip(Math.max(left, other.left), Math.max(top, other.top),
                    Math.min(right, other.right), Math.min(bottom, other.bottom));
        }
    }

    private static final ArrayDeque<Clip> targetClips = new ArrayDeque<>();
    private static Integer targetHeight = null;
    private static Double targetScale = null;

    public static void setRenderTarget(int framebufferHeight, double pixelsPerUnit) {
        targetHeight = framebufferHeight;
        targetScale = pixelsPerUnit;
    }

    public static void clearRenderTarget() {
        targetClips.clear();
        targetHeight = null;
        targetScale = null;
    }

    public static boolean renderTargetActive() {
        return targetHeight != null;
    }

    // Plain drawing
    public static void draw(GuiGraphics g, Font font, Component text, int x, int y, int primaryArgb, int secondaryArgb) {
        draw(g, font, text, x, y, primaryArgb, secondaryArgb, 5f / 9f);
    }

    public static void draw(GuiGraphics g, Font font, Component text, int x, int y, int primaryArgb, int secondaryArgb,
            float splitFraction) {
        draw(g, font, text, x, y, primaryArgb, secondaryArgb, splitFraction, true);
    }

    public static void draw(GuiGraphics g, Font font, Component text, int x, int y, int primaryArgb, int secondaryArgb,
            float splitFraction, boolean shadow) {
        g.drawString(font, text, x, y, primaryArgb, shadow);
        int w = font.width(text);
        int splitY = y + Math.round(font.lineHeight * splitFraction);
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        beginScissor(g, x, splitY, x + w, y + font.lineHeight);
        g.drawString(font, text, x, y, secondaryArgb, false);
        endScissor(g);
        g.pose().popPose();
    }

    // Look record
    public record Look(ColorSpec primary, ColorSpec secondary, float split, boolean vanillaShadow,
            ColorSpec manualShadow, int shadowDx, int shadowDy, ColorSpec outline, boolean outlineSquare) {}

    // Outline offsets
    private static final int[][] OUTLINE_PLUS = {{0, -1}, {0, 1}, {1, 0}, {-1, 0}};
    private static final int[][] OUTLINE_CORNERS = {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    // Shadow and scissor state
    private static int shadowDx = 1;
    private static int shadowDy = 1;
    private static boolean poseScissor;

    // Pose aware scissor
    public static void setPoseAwareScissor(boolean value) {
        poseScissor = value;
    }

    // Color spec drawing
    public static void draw(GuiGraphics g, Font font, Component text, int x, int y, int maxX,
            ColorSpec primary, ColorSpec secondary, float splitFraction,
            boolean vanillaShadow, int manualShadowArgb, ColorSpec outline) {
        draw(g, font, text, x, y, maxX, new Look(primary, secondary, splitFraction, vanillaShadow,
                (manualShadowArgb >>> 24) != 0 ? ColorSpec.solid(manualShadowArgb) : null, 1, 1, outline, false));
    }

    // Look drawing
    public static void draw(GuiGraphics g, Font font, Component text, int x, int y, int maxX, Look look) {
        shadowDx = look.shadowDx();
        shadowDy = look.shadowDy();
        try {
            drawLook(g, font, text, x, y, maxX, look);
        } finally {
            shadowDx = 1;
            shadowDy = 1;
        }
    }

    // Look rendering
    private static void drawLook(GuiGraphics g, Font font, Component text, int x, int y, int maxX, Look look) {
        int available = Math.max(0, maxX - x);
        boolean scroll = !renderTargetActive() && font.width(text) > available;
        boolean vanillaShadow = look.vanillaShadow();
        ColorSpec primary = look.primary();
        ColorSpec secondary = look.secondary();
        ColorSpec outline = look.outline();
        float splitFraction = look.split();

        if (look.manualShadow() != null) {
            int dx = look.shadowDx();
            int dy = look.shadowDy();
            drawPass(g, font, text, x + dx, y + dy, maxX + dx, look.manualShadow(), false, scroll);
        }

        if (outline != null) {
            for (int[] o : OUTLINE_PLUS) {
                drawPass(g, font, text, x + o[0], y + o[1], maxX + o[0], outline,
                        vanillaShadow && (o[0] > 0 || o[1] > 0), scroll);
            }
            if (look.outlineSquare()) {
                for (int[] o : OUTLINE_CORNERS) {
                    drawPass(g, font, text, x + o[0], y + o[1], maxX + o[0], outline,
                            vanillaShadow && (o[0] > 0 || o[1] > 0), scroll);
                }
            }
        }

        drawPass(g, font, text, x, y, maxX, primary, vanillaShadow, scroll);

        if (secondary != null) {
            int w = scroll ? available : font.width(text);
            int splitY = y + Math.round(font.lineHeight * splitFraction);
            reportSecondaryOnce(text, x, y, splitY, w, font.lineHeight, scroll, secondary);
            g.pose().pushPose();
            g.pose().translate(0, 0, 1);
            beginScissor(g, x, splitY, x + w, y + font.lineHeight);
            drawPass(g, font, text, x, y, maxX, secondary, false, scroll);
            endScissor(g);
            g.pose().popPose();
        } else {
            reportNoSecondaryOnce(text);
        }
    }

    // Diagnostics
    private static final java.util.Set<String> SECONDARY_REPORTED = new java.util.HashSet<>();

    private static void reportSecondaryOnce(Component text, int x, int y, int splitY, int w, int lineHeight,
            boolean scroll, ColorSpec secondary) {
        if (!Config.bannerDrawDiagnostics() || !SECONDARY_REPORTED.add("2t:" + text.getString())) {
            return;
        }
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        ReTabbed.LOGGER.info("[CRT] twoTone \"{}\": scissor=({},{})-({},{}) lineHeight={} scroll={}"
                        + " gradient={} color={} window={}x{} scale={} target={}",
                text.getString(), x, splitY, x + w, y + lineHeight, lineHeight, scroll,
                secondary.isGradient(), Integer.toHexString(secondary.color1()),
                window.getWidth(), window.getHeight(), window.getGuiScale(), renderTargetActive());
    }

    private static void reportNoSecondaryOnce(Component text) {
        if (Config.bannerDrawDiagnostics() && SECONDARY_REPORTED.add("no2t:" + text.getString())) {
            ReTabbed.LOGGER.info("[CRT] twoTone \"{}\": no secondary color, drawing flat",
                    text.getString());
        }
    }

    // Pass drawing
    private static void drawPass(GuiGraphics g, Font font, Component text, int x, int y, int maxX, ColorSpec spec,
            boolean shadow, boolean scroll) {
        if (spec.ext() != null) {
            drawLayered(g, font, text, x, y, maxX, spec.ext(), shadow, scroll);
            return;
        }
        if (scroll) {
            drawScrolling(g, font, text, x, y, maxX, spec, shadow);
            return;
        }
        if (!spec.isGradient()) {
            drawWithShadow(g, font, text, x, y, spec.color1(), shadow);
            return;
        }
        drawGradientString(g, font, text, x, y, spec, shadow);
    }

    private static void drawWithShadow(GuiGraphics g, Font font, Component text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            g.drawString(font, text, x + shadowDx, y + shadowDy, darkenForShadow(color), false);
        }
        g.drawString(font, text, x, y, color, false);
    }

    private static int darkenForShadow(int argb) {
        int a = argb >>> 24;
        int r = Math.round(((argb >> 16) & 0xFF) * SHADOW_BRIGHTNESS);
        int gr = Math.round(((argb >> 8) & 0xFF) * SHADOW_BRIGHTNESS);
        int b = Math.round((argb & 0xFF) * SHADOW_BRIGHTNESS);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    // Scrolling text
    private static void drawScrolling(GuiGraphics g, Font font, Component text, int x, int y, int maxX,
            ColorSpec spec, boolean shadow) {
        int overflow = font.width(text) - (maxX - x);
        int drawX = x - scrollShift(overflow, Util.getMillis());

        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        beginScissor(g, x, y - 20, maxX, y + 20);
        if (spec.isGradient()) {
            drawGradientString(g, font, text, drawX, y, spec, shadow);
        } else {
            drawWithShadow(g, font, text, drawX, y, spec.color1(), shadow);
        }
        endScissor(g);
        g.pose().popPose();
    }

    static int scrollShift(int overflow, long millis) {
        if (overflow <= 0) {
            return 0;
        }
        double cyclePos = millis / (double) SCROLL_CYCLE_MS;
        double period = Math.max(overflow * 0.5, 3.0);
        double wave = Math.sin(Math.cos(cyclePos * Math.PI * 2 / period) * (Math.PI / 2)) / 2.0 + 0.5;
        return (int) Math.round(wave * overflow);
    }

    // Gradient text
    private static void drawGradientString(GuiGraphics g, Font font, Component text, int x, int y, ColorSpec spec,
            boolean shadow) {
        if (spec.direction() == ColorSpec.Direction.HORIZONTAL) {
            drawHorizontalBand(g, font, text, x, y, spec, shadow, null);
            return;
        }

        int lineHeight = font.lineHeight;
        int w = font.width(text);
        for (int band = 0; band < VERTICAL_BANDS; band++) {
            float fracY = (float) band / (VERTICAL_BANDS - 1);
            int bandTop = y + lineHeight * band / VERTICAL_BANDS;
            int bandBottom = y + lineHeight * (band + 1) / VERTICAL_BANDS;
            g.pose().pushPose();
            g.pose().translate(0, 0, 1);
            beginScissor(g, x, bandTop, x + w, bandBottom);
            if (spec.direction() == ColorSpec.Direction.VERTICAL) {
                int color = ColorUtil.lerpArgb(fracY, spec.color1(), spec.color2());
                drawWithShadow(g, font, text, x, y, color, shadow);
            } else {
                float vFrac = spec.direction() == ColorSpec.Direction.DIAGONAL_UP ? 1f - fracY : fracY;
                drawHorizontalBand(g, font, text, x, y, spec, shadow, vFrac);
            }
            endScissor(g);
            g.pose().popPose();
        }
    }

    private static void drawHorizontalBand(GuiGraphics g, Font font, Component text, int x, int y, ColorSpec spec,
            boolean shadow, Float vBlend) {
        String s = text.getString();
        Style style = text.getStyle();
        int total = Math.max(1, font.width(text));
        int cursorX = x;
        for (int i = 0; i < s.length(); i++) {
            Component ch = Component.literal(s.substring(i, i + 1)).setStyle(style);
            int w = font.width(ch);
            float fracX = (cursorX - x + w / 2f) / total;
            float frac = vBlend == null ? fracX : (fracX + vBlend) / 2f;
            int color = ColorUtil.lerpArgb(Mth.clamp(frac, 0f, 1f), spec.color1(), spec.color2());
            drawWithShadow(g, font, ch, cursorX, y, color, shadow);
            cursorX += w;
        }
    }

    // Layered gradients
    private static void drawLayered(GuiGraphics g, Font font, Component text, int x, int y, int maxX,
            GradientSpec ext, boolean shadow, boolean scroll) {
        if (!scroll) {
            drawLayeredAt(g, font, text, x, y, ext, shadow);
            return;
        }
        int overflow = font.width(text) - (maxX - x);
        int drawX = x - scrollShift(overflow, Util.getMillis());
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        beginScissor(g, x, y - 20, maxX, y + 20);
        drawLayeredAt(g, font, text, drawX, y, ext, shadow);
        endScissor(g);
        g.pose().popPose();
    }

    private static void drawLayeredAt(GuiGraphics g, Font font, Component text, int x, int y, GradientSpec ext,
            boolean shadow) {
        if (ext.needsPixelText() && PixelText.draw(g, font, text, x, y, ext, shadow, shadowDx, shadowDy,
                SHADOW_BRIGHTNESS)) {
            return;
        }
        GradientPaint.Palette palette = GradientTextures.palette(ext);
        String s = text.getString();
        Style style = text.getStyle();
        int total = Math.max(1, font.width(text));
        int bands = ext.variesVertically() ? VERTICAL_BANDS : 1;
        int lineHeight = font.lineHeight;
        for (int band = 0; band < bands; band++) {
            float ny = bands > 1 ? (float) band / (bands - 1) : 0.5f;
            if (bands > 1) {
                int bandTop = y + lineHeight * band / bands;
                int bandBottom = y + lineHeight * (band + 1) / bands;
                g.pose().pushPose();
                g.pose().translate(0, 0, 1);
                beginScissor(g, x - 2, bandTop, x + total + 3, bandBottom);
            }
            int cursorX = x;
            for (int i = 0; i < s.length(); i++) {
                Component ch = Component.literal(s.substring(i, i + 1)).setStyle(style);
                int w = font.width(ch);
                float nx = (cursorX - x + w / 2f) / total;
                int color = GradientPaint.pick(palette, GradientPaint.t(ext, nx, ny), i, band);
                drawWithShadow(g, font, ch, cursorX, y, color, shadow);
                cursorX += w;
            }
            if (bands > 1) {
                endScissor(g);
                g.pose().popPose();
            }
        }
    }

    // Scissor helpers
    public static void beginScissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.flush();
        if (TourMirror.poseScissor() && targetHeight == null) {
            g.enableScissor(x1, y1, x2, y2);
            return;
        }
        if (poseScissor && targetHeight == null) {
            org.joml.Matrix4f m = g.pose().last().pose();
            org.joml.Vector3f a = m.transformPosition(new org.joml.Vector3f(x1, y1, 0));
            org.joml.Vector3f b = m.transformPosition(new org.joml.Vector3f(x2, y2, 0));
            ScreenSwoosh.rawScissor(g, (int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)),
                    (int) Math.ceil(Math.max(a.x, b.x)), (int) Math.ceil(Math.max(a.y, b.y)));
            return;
        }
        if (targetHeight != null) {
            Clip clip = new Clip(x1, y1, x2, y2);
            targetClips.push(targetClips.isEmpty() ? clip : targetClips.peek().intersect(clip));
            enableTargetScissor(targetClips.peek());
        } else {
            g.enableScissor(x1, y1, x2, y2);
        }
    }

    public static void endScissor(GuiGraphics g) {
        g.flush();
        if (targetHeight != null) {
            targetClips.pop();
            if (targetClips.isEmpty()) {
                RenderSystem.disableScissor();
            } else {
                enableTargetScissor(targetClips.peek());
            }
        } else {
            g.disableScissor();
        }
    }

    // Target scale
    static int pixelScale() {
        if (targetScale != null) {
            return Math.max(1, (int) Math.round(targetScale));
        }
        return Math.max(1, (int) Math.round(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()));
    }

    private static void enableTargetScissor(Clip clip) {
        double scale = targetScale;
        double px = clip.left() * scale;
        double py = targetHeight - clip.bottom() * scale;
        double pw = (clip.right() - clip.left()) * scale;
        double ph = (clip.bottom() - clip.top()) * scale;
        RenderSystem.enableScissor((int) px, (int) py, Math.max(0, (int) pw), Math.max(0, (int) ph));
    }
}

