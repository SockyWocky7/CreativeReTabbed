package com.sockywocky.creativeretabbed.client;

import java.util.Arrays;

import net.minecraft.util.Mth;

final class BannerTint {

    // Constants
    private static final int HUES = 12;
    private static final float MIN_CHROMA = 0.10f;
    private static final float MIN_SHARE = 0.03f;
    private static final float TRACE_SHARE = 0.002f;
    private static final float PEAK = 200f;
    private static final int RAINBOW_HUES = 8;
    private static final float RAINBOW_HUE_SHARE = 0.04f;
    private static final float RAINBOW_CHROMA = 0.15f;
    private static final float SHEEN_TURN = 0.35f;
    private static final float SHEEN_LIFT = 0.35f;

    private BannerTint() {}

    static int dominant(int[] pixels) {
        return strongest(pixels, MIN_SHARE);
    }

    static int trace(int[] pixels) {
        return strongest(pixels, TRACE_SHARE);
    }

    private static int strongest(int[] pixels, float share) {
        float[] weight = weights(pixels);
        int best = peak(weight, -1);
        if (pixels.length == 0 || around(weight, best) < share * pixels.length) {
            return 0;
        }
        return average(pixels, best, -1);
    }

    static int highlight(int[] pixels) {
        int[] byLight = Arrays.stream(pixels)
                .filter(argb -> argb >>> 24 > 127)
                .boxed()
                .sorted((a, b) -> Float.compare(light(b), light(a)))
                .mapToInt(Integer::intValue)
                .toArray();
        int count = (byLight.length + 3) / 4;
        if (count == 0) {
            return 0;
        }
        int r = 0;
        int g = 0;
        int b = 0;
        for (int i = 0; i < count; i++) {
            r += byLight[i] >> 16 & 0xFF;
            g += byLight[i] >> 8 & 0xFF;
            b += byLight[i] & 0xFF;
        }
        return 0xFF000000 | r / count << 16 | g / count << 8 | b / count;
    }

    static int accent(int[] pixels, int main) {
        float[] weight = weights(pixels);
        int best = peak(weight, -1);
        int second = peak(weight, best);
        if (second >= 0 && around(weight, second) >= MIN_SHARE * pixels.length) {
            return average(pixels, second, best);
        }
        int turned = 0xFF000000 | (main & 0xFF) << 16 | (main >> 16 & 0xFF) << 8 | (main >> 8 & 0xFF);
        return ColorUtil.lerpArgb(SHEEN_LIFT, ColorUtil.lerpArgb(SHEEN_TURN, main, turned), 0xFFFFFFFF);
    }

    static boolean isRainbow(int[] pixels) {
        float total = 0f;
        float[] weight = weights(pixels);
        for (float hue : weight) {
            total += hue;
        }
        if (pixels.length == 0 || total < RAINBOW_CHROMA * pixels.length) {
            return false;
        }
        int covered = 0;
        for (float hue : weight) {
            if (hue >= RAINBOW_HUE_SHARE * total) {
                covered++;
            }
        }
        return covered >= RAINBOW_HUES;
    }

    static int scaled(int argb, float factor) {
        return 0xFF000000 | Math.round((argb >> 16 & 0xFF) * factor) << 16
                | Math.round((argb >> 8 & 0xFF) * factor) << 8 | Math.round((argb & 0xFF) * factor);
    }

    // Color math
    private static float[] weights(int[] pixels) {
        float[] weight = new float[HUES];
        for (int argb : pixels) {
            float chroma = chroma(argb);
            if (chroma >= MIN_CHROMA) {
                weight[hueBin(argb)] += chroma;
            }
        }
        return weight;
    }

    private static int peak(float[] weight, int taken) {
        int best = -1;
        for (int i = 0; i < HUES; i++) {
            if (!near(i, taken) && (best < 0 || around(weight, i) > around(weight, best))) {
                best = i;
            }
        }
        return best;
    }

    private static boolean near(int hue, int of) {
        if (of < 0) {
            return false;
        }
        int off = Math.floorMod(hue - of, HUES);
        return off <= 1 || off == HUES - 1;
    }

    private static int average(int[] pixels, int hue, int taken) {
        float r = 0f;
        float g = 0f;
        float b = 0f;
        for (int argb : pixels) {
            float chroma = chroma(argb);
            if (chroma >= MIN_CHROMA && near(hueBin(argb), hue) && !near(hueBin(argb), taken)) {
                r += (argb >> 16 & 0xFF) * chroma;
                g += (argb >> 8 & 0xFF) * chroma;
                b += (argb & 0xFF) * chroma;
            }
        }
        float scale = PEAK / Math.max(1f, Math.max(r, Math.max(g, b)));
        return 0xFF000000 | Math.round(r * scale) << 16 | Math.round(g * scale) << 8 | Math.round(b * scale);
    }

    private static float light(int argb) {
        return 0.3f * (argb >> 16 & 0xFF) + 0.59f * (argb >> 8 & 0xFF) + 0.11f * (argb & 0xFF);
    }

    private static float around(float[] weight, int i) {
        return weight[i] + (weight[(i + 1) % HUES] + weight[(i + HUES - 1) % HUES]) / 2f;
    }

    private static float chroma(int argb) {
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        float alpha = (argb >>> 24) / 255f;
        return (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255f * alpha;
    }

    private static int hueBin(int argb) {
        float r = argb >> 16 & 0xFF;
        float g = argb >> 8 & 0xFF;
        float b = argb & 0xFF;
        float max = Math.max(r, Math.max(g, b));
        float span = max - Math.min(r, Math.min(g, b));
        if (span == 0f) {
            return 0;
        }
        float hue = max == r ? (g - b) / span : max == g ? 2f + (b - r) / span : 4f + (r - g) / span;
        return Math.floorMod(Mth.floor(hue * HUES / 6f + 0.5f), HUES);
    }
}
