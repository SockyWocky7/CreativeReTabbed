package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.ArrayList;
import java.util.List;

public final class StudioPresets {

    // Constants
    private static final float SPREAD = 0.3f;

    // Thumbnail positions and colors
    private static final float[][] THUMBNAIL_POSITIONS = {
            {0.083f, 0.125f},
            {0.250f, 0.125f},
            {0.417f, 0.125f},
            {0.583f, 0.125f},
            {0.750f, 0.125f},
            {0.917f, 0.125f},
            {0.083f, 0.375f},
            {0.250f, 0.375f},
            {0.417f, 0.375f},
            {0.583f, 0.375f},
            {0.750f, 0.375f},
            {0.917f, 0.375f},
            {0.083f, 0.625f},
            {0.250f, 0.625f},
            {0.417f, 0.625f},
            {0.583f, 0.625f},
            {0.750f, 0.625f},
            {0.917f, 0.625f},
            {0.083f, 0.875f},
            {0.250f, 0.875f},
            {0.417f, 0.875f},
            {0.583f, 0.875f},
            {0.750f, 0.875f},
            {0.917f, 0.875f},
    };

    private static final int[] THUMBNAIL_COLORS = {
            0xFF61141C, 0xFF7C1A25, 0xFF8F431D, 0xFFB38B22, 0xFFA19B23, 0xFF61CF3A,
            0xFFAD2A32, 0xFFB65B2C, 0xFFCAB022, 0xFF9CAD28, 0xFF6CBA35, 0xFF3BB048,
            0xFFAB1D52, 0xFFA92F5C, 0xFF612F99, 0xFF3634B4, 0xFF4F3BB8, 0xFF2E78A3,
            0xFF8D1E9D, 0xFF5D168F, 0xFF571D98, 0xFF611A8F, 0xFF4E288D, 0xFF3E2586,
    };

    // Construction
    private StudioPresets() {}

    // Thumbnail presets
    public static TileLook thumbnailLook() {
        return TileLook.DEFAULT.withFill(TileLook.Fill.TWO_TONE).withPattern(TileLook.Pattern.DITHER_4X4)
                .withShade(0.2f).withShadeHue(15f).withTextTint(0.45f).withTextBrightness(0.97f)
                .withLowerTint(0.75f).withLowerBrightness(0.78f);
    }

    public static StudioDoc thumbnail(long seed) {
        List<ColorField.Point> points = new ArrayList<>(THUMBNAIL_POSITIONS.length);
        for (int i = 0; i < THUMBNAIL_POSITIONS.length; i++) {
            points.add(new ColorField.Point(THUMBNAIL_POSITIONS[i][0], THUMBNAIL_POSITIONS[i][1], THUMBNAIL_COLORS[i],
                    SPREAD));
        }
        return StudioDoc.defaults(seed).withName("thumbnail").withCanvas(1920, 1080).withRotation(-14f).withScale(6.4f)
                .withGaps(0f, 0f).withStagger(0.6f).withLook(thumbnailLook()).withBlend(ColorField.Blend.HUE)
                .withPoints(points).withSmoothness(6f);
    }
}
