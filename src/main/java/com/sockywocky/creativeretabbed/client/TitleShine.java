package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;

final class TitleShine {

    // Constants
    private static final long PERIOD_MS = 5000L;
    private static final long SWEEP_MS = 650L;
    private static final int SLICES = 7;
    private static final float SLANT = 6f;
    private static final float BAND = 0.12f;
    private static final float BAND_PAD = 3f;
    private static final float HALO_ALPHA = 56.1f;
    private static final float CORE_ALPHA = 229.5f;
    private static final float WHITE_MIX = 0.65f;
    private static final float HALO_ACCENT = 0.5f;
    private static final int MIN_ALPHA = 8;

    // Construction
    private TitleShine() {}

    // Glyph record
    private record Letter(FormattedCharSequence glyph, int width, int tint) {}

    // Drawing lines
    static void draw(GuiGraphics g, Font font, List<FormattedCharSequence> lines, int x, int y, int lineGap,
            int color, boolean shadow) {
        int textY = y;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x, textY, color, shadow);
            glint(g, font, line, x, textY, color);
            textY += lineGap;
        }
    }

    // Sweep rendering
    static void glint(GuiGraphics g, Font font, FormattedCharSequence line, int x, int y, int color) {
        if (!Config.animOn(Config.ANIM_TITLE_GLINT)) {
            return;
        }
        long phase = System.currentTimeMillis() % PERIOD_MS;
        if (phase >= SWEEP_MS) {
            return;
        }
        List<Letter> letters = letters(font, line, color);
        if (letters.isEmpty()) {
            return;
        }
        int textW = 0;
        for (Letter letter : letters) {
            textW += letter.width();
        }
        float travel = phase / (float) SWEEP_MS;
        float half = textW * BAND;
        float pad = half + BAND_PAD;
        float center = -pad + (textW + 2f * pad) * travel + x;
        int top = y - 1;
        int bottom = y + font.lineHeight + 1;

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 1f);
        for (int slice = 0; slice < SLICES; slice++) {
            int from = top + (bottom - top) * slice / SLICES;
            int to = top + (bottom - top) * (slice + 1) / SLICES;
            float lean = center + SLANT * (0.5f - (slice + 0.5f) / SLICES);
            g.enableScissor(0, from, g.guiWidth(), to);
            sweep(g, font, letters, x, y, lean, half);
            g.disableScissor();
        }
        g.pose().popPose();
    }

    private static void sweep(GuiGraphics g, Font font, List<Letter> letters, int x, int y, float center,
            float half) {
        int cursor = x;
        int accent = GlassSkin.accent();
        for (Letter letter : letters) {
            int w = letter.width();
            float distance = Math.abs(cursor + w / 2f - center) / half;
            if (distance < 1f) {
                float strength = (float) Math.pow(Math.cos(distance * Math.PI / 2.0), 4.0);
                int halo = Math.round(HALO_ALPHA * strength);
                if (halo >= MIN_ALPHA) {
                    int edge = FastColor.ARGB32.lerp(HALO_ACCENT, 0xFF000000 | letter.tint(), 0xFF000000 | accent);
                    int haloColor = (halo << 24) | (edge & 0xFFFFFF);
                    g.drawString(font, letter.glyph(), cursor - 1, y, haloColor, false);
                    g.drawString(font, letter.glyph(), cursor + 1, y, haloColor, false);
                    g.drawString(font, letter.glyph(), cursor, y - 1, haloColor, false);
                    g.drawString(font, letter.glyph(), cursor, y + 1, haloColor, false);
                }
                int core = Math.round(CORE_ALPHA * strength);
                if (core >= MIN_ALPHA) {
                    g.drawString(font, letter.glyph(), cursor, y, (core << 24) | letter.tint(), false);
                }
            }
            cursor += w;
        }
    }

    // Helpers
    private static List<Letter> letters(Font font, FormattedCharSequence line, int color) {
        List<Letter> out = new ArrayList<>();
        line.accept((index, style, codePoint) -> {
            FormattedCharSequence glyph = FormattedCharSequence.codepoint(codePoint,
                    style.withColor((TextColor) null));
            TextColor own = style.getColor();
            int rgb = own != null ? own.getValue() : color & 0xFFFFFF;
            out.add(new Letter(glyph, font.width(glyph), tint(rgb)));
            return true;
        });
        return out;
    }

    private static int tint(int rgb) {
        int r = mix((rgb >> 16) & 0xFF);
        int gr = mix((rgb >> 8) & 0xFF);
        int b = mix(rgb & 0xFF);
        return (r << 16) | (gr << 8) | b;
    }

    private static int mix(int channel) {
        return Math.round(channel + (255 - channel) * WHITE_MIX);
    }
}
