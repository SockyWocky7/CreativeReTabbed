package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class FormerName {

    // Constants
    static final int LINE_H = 10;
    private static final long REVEAL_MS = 180L;
    private static final int COLOR = 0x808080;
    private static final double SCROLL_SPEED = 1.5;
    private static final long HOVER_DELAY_MS = 1000L;

    // State
    private float progress;
    private long lastFrame;
    private long scrollStart;
    private long hoverSince;

    // Animation
    void update(boolean hovered) {
        long now = Util.getMillis();
        long dt = lastFrame == 0L ? 0L : Math.min(100L, now - lastFrame);
        lastFrame = now;
        if (!hovered) {
            hoverSince = 0L;
        } else if (hoverSince == 0L) {
            hoverSince = now;
        }
        hovered = hovered && (progress > 0f || now - hoverSince >= HOVER_DELAY_MS);
        if (hovered && progress == 0f) {
            scrollStart = now;
        }
        if (!Config.animOn(Config.ANIM_PANE_RESIZE)) {
            progress = hovered ? 1f : 0f;
            return;
        }
        float step = dt / (float) REVEAL_MS;
        progress = hovered ? Math.min(1f, progress + step) : Math.max(0f, progress - step);
    }

    // Layout
    float shown() {
        return progress * progress * (3f - 2f * progress);
    }

    int extraHeight() {
        return Math.round(shown() * LINE_H);
    }

    // Rendering
    void draw(GuiGraphics g, Font font, int x, int y, int maxX, boolean centered, boolean shadow) {
        float shown = shown();
        if (shown <= 0f || maxX <= x) {
            return;
        }
        Component text = Component.translatable("creativeretabbed.formerName");
        int overflow = font.width(text) - (maxX - x);
        int drawX;
        if (overflow > 0) {
            drawX = x - (overflow - TwoToneText.scrollShift(overflow,
                    Math.round((Util.getMillis() - scrollStart) * SCROLL_SPEED)));
        } else {
            drawX = centered ? x - overflow / 2 : x;
        }
        int alpha = Math.max(8, Math.round(shown * 255f));
        g.enableScissor(x - 1, y - 1, maxX + 1, y - 1 + Math.round(shown * LINE_H));
        g.drawString(font, text, drawX, y, (alpha << 24) | COLOR, shadow);
        g.disableScissor();
    }
}
