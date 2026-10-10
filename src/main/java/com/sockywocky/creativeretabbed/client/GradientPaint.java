package com.sockywocky.creativeretabbed.client;

import java.util.List;

public final class GradientPaint {

    // Construction
    private GradientPaint() {}

    // Dither matrices
    private static final int[][] BAYER_2 = {
            {0, 2},
            {3, 1},
    };

    private static final int[][] BAYER_4 = {
            {0, 8, 2, 10},
            {12, 4, 14, 6},
            {3, 11, 1, 9},
            {15, 7, 13, 5},
    };

    private static final int[][] BAYER_8 = buildBayer8();

    // Constants
    private static final int LUT_SIZE = 256;

    public static final class Palette {
        final GradientSpec spec;
        final float[] pos;
        final int[] cols;
        final int[] lut;
        final int[] tones;

        private Palette(GradientSpec spec) {
            this.spec = spec;
            List<GradientSpec.Stop> stops = spec.stops();
            pos = new float[stops.size()];
            cols = new int[stops.size()];
            for (int i = 0; i < stops.size(); i++) {
                pos[i] = stops.get(i).pos();
                cols[i] = stops.get(i).argb();
            }
            lut = new int[LUT_SIZE + 1];
            for (int i = 0; i <= LUT_SIZE; i++) {
                lut[i] = at((float) i / LUT_SIZE);
            }
            if (spec.tones() > 0) {
                tones = new int[spec.tones()];
                for (int k = 0; k < tones.length; k++) {
                    tones[k] = at((float) k / (tones.length - 1));
                }
            } else {
                tones = null;
            }
        }

        public int at(float t) {
            if (t <= pos[0]) {
                return cols[0];
            }
            for (int i = 0; i < pos.length - 1; i++) {
                if (t <= pos[i + 1]) {
                    float span = pos[i + 1] - pos[i];
                    float f = span > 0 ? (t - pos[i]) / span : 1f;
                    return mix(cols[i], cols[i + 1], f, spec.blend());
                }
            }
            return cols[cols.length - 1];
        }
    }

    // Building palettes and sampling
    public static Palette palette(GradientSpec spec) {
        return new Palette(spec);
    }

    public static float t(GradientSpec g, float nx, float ny) {
        float dx = g.bx() - g.ax();
        float dy = g.by() - g.ay();
        if (g.shape() == GradientSpec.Shape.RADIAL) {
            float r = (float) Math.hypot(dx, dy);
            return (float) Math.hypot(nx - g.ax(), ny - g.ay()) / (r > 1e-6f ? r : 1e-6f);
        }
        float dd = dx * dx + dy * dy;
        float t = ((nx - g.ax()) * dx + (ny - g.ay()) * dy) / (dd > 1e-9f ? dd : 1e-9f);
        return g.shape() == GradientSpec.Shape.MIRROR ? Math.abs(t) : t;
    }

    public static int pick(Palette p, float t, int cx, int cy) {
        GradientSpec g = p.spec;
        t = t < 0f ? 0f : Math.min(t, 1f);
        if (g.pattern() == GradientSpec.Pattern.SMOOTH) {
            return p.lut[Math.round(t * LUT_SIZE)];
        }
        int from;
        int to;
        float f;
        if (p.tones == null) {
            int n = p.pos.length;
            if (t <= p.pos[0]) {
                return p.cols[0];
            }
            if (t >= p.pos[n - 1]) {
                return p.cols[n - 1];
            }
            int i = 0;
            while (i < n - 2 && t > p.pos[i + 1]) {
                i++;
            }
            float span = p.pos[i + 1] - p.pos[i];
            f = span > 0 ? (t - p.pos[i]) / span : 1f;
            from = p.cols[i];
            to = p.cols[i + 1];
        } else {
            int n = p.tones.length;
            float scaled = t * (n - 1);
            int k = Math.min(n - 2, (int) Math.floor(scaled));
            f = scaled - k;
            from = p.tones[k];
            to = p.tones[k + 1];
        }
        if (g.pattern() == GradientSpec.Pattern.BANDS) {
            return f < 0.5f ? from : to;
        }
        return f > threshold(g.pattern(), cx, cy) ? to : from;
    }

    // Dither threshold
    public static float threshold(GradientSpec.Pattern pattern, int x, int y) {
        int[][] m = switch (pattern) {
            case BAYER_2 -> BAYER_2;
            case BAYER_8 -> BAYER_8;
            case NOISE -> null;
            default -> BAYER_4;
        };
        if (m == null) {
            double f = frac(0.06711056 * x + 0.00583715 * y);
            return (float) frac(52.9829189 * f);
        }
        int n = m.length;
        return (m[Math.floorMod(y, n)][Math.floorMod(x, n)] + 0.5f) / (n * n);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    // Color blending
    public static int mix(int a, int b, float f, GradientSpec.Blend blend) {
        int alpha = Math.round(((a >>> 24) & 0xFF) + ((((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * f));
        int rgb = switch (blend) {
            case OKLAB -> mixOklab(a, b, f);
            case HUE -> mixHue(a, b, f);
            default -> ColorUtil.lerpArgb(f, a, b) & 0xFFFFFF;
        };
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static int mixHue(int a, int b, float f) {
        float[] ha = ColorUtil.rgbToHsv(a);
        float[] hb = ColorUtil.rgbToHsv(b);
        if (ha[1] < 0.02f) {
            ha[0] = hb[0];
        }
        if (hb[1] < 0.02f) {
            hb[0] = ha[0];
        }
        float dh = hb[0] - ha[0];
        if (dh > 0.5f) {
            dh -= 1f;
        } else if (dh < -0.5f) {
            dh += 1f;
        }
        float h = ha[0] + dh * f;
        h -= (float) Math.floor(h);
        return ColorUtil.hsvToRgb(h, ha[1] + (hb[1] - ha[1]) * f, ha[2] + (hb[2] - ha[2]) * f);
    }

    private static int mixOklab(int a, int b, float f) {
        float[] la = toOklab(a);
        float[] lb = toOklab(b);
        return fromOklab(la[0] + (lb[0] - la[0]) * f, la[1] + (lb[1] - la[1]) * f, la[2] + (lb[2] - la[2]) * f);
    }

    // Oklab conversion
    private static float[] toOklab(int argb) {
        double r = toLinear((argb >> 16) & 0xFF);
        double g = toLinear((argb >> 8) & 0xFF);
        double b = toLinear(argb & 0xFF);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new float[] {
                (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s),
                (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s),
                (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)};
    }

    private static int fromOklab(float lightness, float a, float b) {
        double l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(lightness - 0.0894841775 * a - 1.2914855480 * b, 3);
        int r = toSrgb(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s);
        int g = toSrgb(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s);
        int bl = toSrgb(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
        return (r << 16) | (g << 8) | bl;
    }

    private static double toLinear(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static int toSrgb(double v) {
        double c = v <= 0.0031308 ? 12.92 * v : 1.055 * Math.pow(Math.max(v, 0), 1 / 2.4) - 0.055;
        return Math.max(0, Math.min(255, (int) Math.round(c * 255)));
    }

    // Table building
    private static int[][] buildBayer8() {
        int[][] m = new int[8][8];
        int[] quadrant = {0, 2, 3, 1};
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int q = (y < 4 ? 0 : 2) + (x < 4 ? 0 : 1);
                m[y][x] = 4 * BAYER_4[y % 4][x % 4] + quadrant[q];
            }
        }
        return m;
    }
}
