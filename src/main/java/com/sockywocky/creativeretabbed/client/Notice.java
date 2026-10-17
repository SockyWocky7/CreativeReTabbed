package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class Notice {
    // Colors
    public static final int RED = 0xFF5555;
    public static final int GREEN = 0x55FF55;

    // Timing constants
    private static final long VISIBLE_MS = 700;
    private static final long FADE_MS = 300;
    private static final long TOTAL_MS = VISIBLE_MS + FADE_MS;
    private static final long FLASH_MS = 220;

    // State
    private static Component message;
    private static int rgb;
    private static long shownAtMillis;
    private static boolean drawnInline;

    // Construction
    private Notice() {}

    // Expiry check
    private static boolean expired() {
        if (message == null) {
            return true;
        }
        if (System.currentTimeMillis() - shownAtMillis >= TOTAL_MS) {
            message = null;
            return true;
        }
        return false;
    }

    private static float alpha() {
        long elapsed = System.currentTimeMillis() - shownAtMillis;
        return elapsed <= VISIBLE_MS ? 1f : 1f - (float) (elapsed - VISIBLE_MS) / FADE_MS;
    }

    private static int flashed() {
        long elapsed = System.currentTimeMillis() - shownAtMillis;
        if (elapsed >= FLASH_MS) {
            return rgb;
        }
        return MenuSkin.mixColor(0xFFFFFF, rgb, (float) elapsed / FLASH_MS) & 0xFFFFFF;
    }

    // Inline display
    public static Component inlineMessage() {
        return expired() ? null : message;
    }

    public static boolean drawInline(GuiGraphics g, Font font, int x, int y) {
        if (expired()) {
            return false;
        }
        drawnInline = true;
        g.drawString(font, message, x, y, (Math.round(alpha() * 255) << 24) | flashed());
        return true;
    }

    // Showing messages
    public static void show(Component message, int rgb) {
        Notice.message = message;
        Notice.rgb = rgb;
        Notice.shownAtMillis = System.currentTimeMillis();
    }

    // Floating render
    public static void render(GuiGraphics g, Minecraft mc) {
        boolean handledInline = drawnInline;
        drawnInline = false;
        if (expired() || handledInline) {
            return;
        }
        int argb = (Math.round(alpha() * 255) << 24) | flashed();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        g.drawCenteredString(mc.font, message, width / 2, height - 55, argb);
    }
}
