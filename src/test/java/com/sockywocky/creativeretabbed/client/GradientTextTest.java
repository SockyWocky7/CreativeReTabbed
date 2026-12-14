package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GradientTextTest {
    @Test
    void bothTitleGradientsSurviveEncoding() {
        var upper = GradientSpec.fromLegacy(new ColorSpec(0xFFFFFFFF, 0xFFCCCCFF,
                ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.DITHER_TRICOLOR));
        var lower = GradientSpec.fromLegacy(new ColorSpec(0xFFAAFFFF, 0xFF6677DD,
                ColorSpec.Direction.DIAGONAL_DOWN, ColorSpec.Style.DITHER_2X2));
        assertEquals(upper, GradientSpec.decode(upper.encode()));
        assertEquals(lower, GradientSpec.decode(lower.encode()));
        assertNotEquals(upper.encode(), lower.encode());
        assertTrue(upper.needsPixelText() && lower.needsPixelText());
    }

    @Test
    void secondaryGradientBandsCannotOverwriteTheHighlight() {
        var bottom = new TwoToneText.Clip(10, 5, 30, 9);
        var topBand = bottom.intersect(new TwoToneText.Clip(8, 0, 33, 3));
        assertTrue(topBand.bottom() <= topBand.top());
        assertEquals(new TwoToneText.Clip(10, 5, 30, 6),
                bottom.intersect(new TwoToneText.Clip(8, 3, 33, 6)));
        assertEquals(new TwoToneText.Clip(10, 6, 30, 9),
                bottom.intersect(new TwoToneText.Clip(8, 6, 33, 9)));
    }
}
