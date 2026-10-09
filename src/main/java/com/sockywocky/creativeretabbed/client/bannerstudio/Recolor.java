package com.sockywocky.creativeretabbed.client.bannerstudio;

public final class Recolor {
    // Adjustment values
    public record Adjust(float hue, float saturation, float brightness, float contrast) {
        public static final Adjust NEUTRAL = new Adjust(0f, 1f, 0f, 1f);

        public boolean neutral() {
            return hue == 0f && saturation == 1f && brightness == 0f && contrast == 1f;
        }
    }

    // Constants
    private static final float MAX_CHROMA = 0.4f;

    // Construction
    private Recolor() {}

    // Applying adjustments
    public static int adjust(int argb, Adjust adjust) {
        if (adjust.neutral()) {
            return argb;
        }
        float[] p = Oklab.toLch(Oklab.toLab(argb));
        float h = p[2] + adjust.hue();
        float c = Math.max(0f, Math.min(MAX_CHROMA, p[1] * adjust.saturation()));
        float l = p[0] + adjust.brightness();
        l = 0.5f + (l - 0.5f) * adjust.contrast();
        l = Math.max(0f, Math.min(1f, l));
        float[] lab = Oklab.fromLch(l, c, h);
        return Oklab.toArgb(lab[0], lab[1], lab[2], argb >>> 24);
    }
}
