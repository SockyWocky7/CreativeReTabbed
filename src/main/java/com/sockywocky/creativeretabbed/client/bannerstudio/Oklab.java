package com.sockywocky.creativeretabbed.client.bannerstudio;

public final class Oklab {

    // Constants
    private static final float[] TO_LINEAR = new float[256];

    // Lookup table
    static {
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            TO_LINEAR[i] = (float) (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
        }
    }

    // Construction
    private Oklab() {}

    // sRGB and linear light
    public static float srgbToLinear(int c8) {
        return TO_LINEAR[c8 & 0xFF];
    }

    public static int linearToSrgb(float v) {
        if (!(v > 0f)) {
            return 0;
        }
        if (v >= 1f) {
            return 255;
        }
        double c = v <= 0.0031308 ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055;
        return (int) Math.round(c * 255.0);
    }

    // OKLab conversions
    public static float[] toLab(int argb) {
        return linearToLab(srgbToLinear(argb >> 16), srgbToLinear(argb >> 8), srgbToLinear(argb));
    }

    public static float[] linearToLab(float r, float g, float b) {
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new float[] {
                (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s),
                (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s),
                (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)};
    }

    public static float[] toLinear(float lightness, float a, float b) {
        double l = lightness + 0.3963377774 * a + 0.2158037573 * b;
        double m = lightness - 0.1055613458 * a - 0.0638541728 * b;
        double s = lightness - 0.0894841775 * a - 1.2914855480 * b;
        l = l * l * l;
        m = m * m * m;
        s = s * s * s;
        return new float[] {
                (float) (4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
                (float) (-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
                (float) (-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s)};
    }

    public static int toArgb(float lightness, float a, float b, int alpha) {
        float[] lin = toLinear(lightness, a, b);
        return ((alpha & 0xFF) << 24) | (linearToSrgb(lin[0]) << 16) | (linearToSrgb(lin[1]) << 8)
                | linearToSrgb(lin[2]);
    }

    // Polar form
    public static float[] toLch(float[] lab) {
        float c = (float) Math.hypot(lab[1], lab[2]);
        float h = (float) Math.toDegrees(Math.atan2(lab[2], lab[1]));
        if (h < 0f) {
            h += 360f;
        }
        return new float[] {lab[0], c, h};
    }

    public static float[] fromLch(float lightness, float chroma, float hueDeg) {
        double rad = Math.toRadians(hueDeg);
        return new float[] {lightness, (float) (chroma * Math.cos(rad)), (float) (chroma * Math.sin(rad))};
    }
}
