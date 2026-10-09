package com.sockywocky.creativeretabbed.client.bannerstudio;

public final class TileRaster {

    // Layout constants
    public static final int TEXT_X = 5;
    public static final int TEXT_Y = 4;
    public static final int CROP_EXTRA = 9;
    public static final int SPLIT_ROWS = Math.round(9 * 0.55f);
    private static final float SHADOW_BRIGHTNESS = 0.20f;

    // Dither matrices
    private static final int[][] BAYER_2X2 = {
            {0, 2},
            {3, 1},
    };

    private static final int[][] BAYER_4X4 = {
            {0, 8, 2, 10},
            {12, 4, 14, 6},
            {3, 11, 1, 9},
            {15, 7, 13, 5},
    };

    // Construction
    private TileRaster() {}

    // Pixel color
    public static int pixel(TileLook look, TileSet.Tile mask, int x, int y, int field) {
        int w = mask == null ? 1 : mask.w();
        int h = WallLayout.ROW_H;
        int color = fill(look, field, x, y, w, h);
        if (look.box() && x >= 1 && x < w - 1 && y >= 1 && y < h - 1) {
            color = blend(color, look.boxColor(), look.boxOpacity());
        }
        if (mask == null) {
            return color;
        }
        boolean on = mask.text(x, y);
        if (!on) {
            if (look.shadow() && mask.text(x - 1, y - 1)) {
                return shadowOf(primary(look, field));
            }
            return color;
        }
        if (look.lowerText() && y >= TEXT_Y + SPLIT_ROWS) {
            return lower(look, field);
        }
        return primary(look, field);
    }

    public static int fill(TileLook look, int field, int x, int y, int w, int h) {
        if (look.fill() == TileLook.Fill.FLAT) {
            return field | 0xFF000000;
        }
        float[] f = Hsv.of(field);
        int c1 = field | 0xFF000000;
        int c2 = Hsv.toArgb(f[0] + look.shadeHue() / 360f, f[1], f[2] * (1f - look.shade()));
        float frac = w <= 1 ? 0f : (float) x / (w - 1);
        int[][] matrix = switch (look.pattern()) {
            case SMOOTH -> null;
            case DITHER_2X2 -> BAYER_2X2;
            default -> BAYER_4X4;
        };
        if (matrix == null) {
            return lerp(frac, c1, c2);
        }
        int bands = switch (look.pattern()) {
            case TRICOLOR -> 2;
            case QUADCOLOR -> 3;
            default -> 1;
        };
        int n = matrix.length;
        float threshold = (matrix[y % n][x % n] + 0.5f) / (n * n);
        if (bands > 1) {
            float scaled = frac * bands;
            int band = Math.min(bands - 1, (int) scaled);
            float local = scaled - band;
            int from = lerp((float) band / bands, c1, c2);
            int to = lerp((float) (band + 1) / bands, c1, c2);
            return local > threshold ? to : from;
        }
        return frac > threshold ? c2 : c1;
    }

    // Text colors
    public static int primary(TileLook look, int field) {
        if (look.textMode() == TileLook.TextMode.FIXED) {
            return look.textColor();
        }
        float[] f = Hsv.of(field);
        return Hsv.toArgb(f[0], f[1] * look.textTint(), look.textBrightness());
    }

    public static int lower(TileLook look, int field) {
        if (look.lowerMode() == TileLook.TextMode.FIXED) {
            return look.lowerColor();
        }
        float[] f = Hsv.of(field);
        return Hsv.toArgb(f[0], f[1] * look.lowerTint(), look.lowerBrightness());
    }

    // Color helpers
    public static int shadowOf(int argb) {
        int r = Math.round(((argb >> 16) & 0xFF) * SHADOW_BRIGHTNESS);
        int g = Math.round(((argb >> 8) & 0xFF) * SHADOW_BRIGHTNESS);
        int b = Math.round((argb & 0xFF) * SHADOW_BRIGHTNESS);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static int blend(int dst, int src, float alpha) {
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) {
            int d = (dst >> s) & 0xFF;
            int c = (src >> s) & 0xFF;
            out |= Math.round(c * alpha + d * (1f - alpha)) << s;
        }
        return out;
    }

    private static int lerp(float t, int a, int b) {
        float d = Math.max(0f, Math.min(1f, t));
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) {
            int ca = (a >> s) & 0xFF;
            int cb = (b >> s) & 0xFF;
            out |= Math.round(ca + (cb - ca) * d) << s;
        }
        return out;
    }
}
