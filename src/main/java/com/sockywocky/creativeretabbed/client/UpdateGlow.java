package com.sockywocky.creativeretabbed.client;

import java.util.function.IntBinaryOperator;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

final class UpdateGlow {

    // Constants
    private static final int LIGHT = 0xFF66DB6C;
    static final GlassDropdown.Palette EDGE = GlassDropdown.Palette.turning(LIGHT, 0xFF1C4A21);
    private static final GlassDropdown.Palette TEXT = GlassDropdown.Palette.turning(LIGHT, 0xFF46A04E);
    private static final int WASH_STEP = 4;
    private static final float HOVER_LIFT = 0.5f;

    // Construction
    private UpdateGlow() {}

    static IntBinaryOperator over(int x, int y, int width, int height) {
        return (px, py) -> TEXT.colorAt(px, py, x, y, width, height);
    }

    static IntBinaryOperator lit(IntBinaryOperator colors, boolean hovered) {
        return !hovered ? colors
                : (px, py) -> MenuSkin.mixColor(colors.applyAsInt(px, py), 0xFFFFFFFF, HOVER_LIFT);
    }

    static FormattedCharSequence tint(Font font, FormattedCharSequence line, int x, int y, IntBinaryOperator colors) {
        return sink -> {
            int[] at = {x};
            return line.accept((index, style, codePoint) -> {
                int w = font.width(FormattedCharSequence.codepoint(codePoint, style));
                int color = colors.applyAsInt(at[0] + w / 2, y + 4) & 0x00FFFFFF;
                at[0] += w;
                return sink.accept(index, style.withColor(TextColor.fromRgb(color)), codePoint);
            });
        };
    }

    // Row backing
    static void wash(GuiGraphics g, int x, int y, int width, int height, float alpha) {
        IntBinaryOperator colors = over(x, y, width, height);
        for (int left = x; left < x + width; left += WASH_STEP) {
            int right = Math.min(left + WASH_STEP, x + width);
            g.fill(left, y, right, y + height,
                    MenuSkin.fade(colors.applyAsInt((left + right) / 2, y + height / 2), alpha));
        }
    }
}
