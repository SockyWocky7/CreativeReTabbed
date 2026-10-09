package com.sockywocky.creativeretabbed.client.bannerstudio;

public record TileLook(Fill fill, Pattern pattern, float shade, float shadeHue, boolean box, int boxColor,
        float boxOpacity, TextMode textMode, float textTint, float textBrightness, int textColor, boolean lowerText,
        TextMode lowerMode, float lowerTint, float lowerBrightness, int lowerColor, boolean shadow) {

    // Types
    public enum Fill { FLAT, TWO_TONE }

    public enum Pattern { SMOOTH, DITHER_2X2, DITHER_4X4, TRICOLOR, QUADCOLOR }

    public enum TextMode { FOLLOW, FIXED }

    // Defaults
    public static final TileLook DEFAULT = new TileLook(Fill.FLAT, Pattern.TRICOLOR, 0.3f, 0f, true, 0xFF000000,
            100f / 255f, TextMode.FOLLOW, 0.25f / 0.65f, 1f, 0xFFFFFFFF, true, TextMode.FOLLOW, 0.75f / 0.65f,
            0.75f, 0xFFCCCCCC, true);

    // Clamping
    private static float clamp(float v, float min, float max, float fallback) {
        if (!Float.isFinite(v)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, v));
    }

    public TileLook clamped() {
        return new TileLook(fill == null ? DEFAULT.fill : fill, pattern == null ? DEFAULT.pattern : pattern,
                clamp(shade, 0f, 1f, DEFAULT.shade), clamp(shadeHue, -180f, 180f, 0f), box, boxColor | 0xFF000000,
                clamp(boxOpacity, 0f, 1f, DEFAULT.boxOpacity), textMode == null ? DEFAULT.textMode : textMode,
                clamp(textTint, 0f, 3f, DEFAULT.textTint), clamp(textBrightness, 0f, 1f, DEFAULT.textBrightness),
                textColor | 0xFF000000, lowerText, lowerMode == null ? DEFAULT.lowerMode : lowerMode,
                clamp(lowerTint, 0f, 3f, DEFAULT.lowerTint), clamp(lowerBrightness, 0f, 1f, DEFAULT.lowerBrightness),
                lowerColor | 0xFF000000, shadow);
    }

    // Copy-with setters
    public TileLook withFill(Fill v) {
        return new TileLook(v, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withPattern(Pattern v) {
        return new TileLook(fill, v, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withShade(float v) {
        return new TileLook(fill, pattern, v, shadeHue, box, boxColor, boxOpacity, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withShadeHue(float v) {
        return new TileLook(fill, pattern, shade, v, box, boxColor, boxOpacity, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withBox(boolean v) {
        return new TileLook(fill, pattern, shade, shadeHue, v, boxColor, boxOpacity, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withBoxColor(int v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, v | 0xFF000000, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withBoxOpacity(float v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, v, textMode, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withTextMode(TextMode v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, v, textTint, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withTextTint(float v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, v, textBrightness,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withTextBrightness(float v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint, v,
                textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withTextColor(int v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, v | 0xFF000000, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withLowerText(boolean v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, v, lowerMode, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withLowerMode(TextMode v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, v, lowerTint, lowerBrightness, lowerColor, shadow);
    }

    public TileLook withLowerTint(float v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, lowerMode, v, lowerBrightness, lowerColor, shadow).clamped();
    }

    public TileLook withLowerBrightness(float v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, lowerMode, lowerTint, v, lowerColor, shadow).clamped();
    }

    public TileLook withLowerColor(int v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, lowerMode, lowerTint, lowerBrightness, v | 0xFF000000, shadow);
    }

    public TileLook withShadow(boolean v) {
        return new TileLook(fill, pattern, shade, shadeHue, box, boxColor, boxOpacity, textMode, textTint,
                textBrightness, textColor, lowerText, lowerMode, lowerTint, lowerBrightness, lowerColor, v);
    }
}
