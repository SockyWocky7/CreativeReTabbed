package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BannerTintTest {

    @Test
    void picksTheMostCommonHue() {
        int color = BannerTint.dominant(new int[] {0xFF1030A0, 0xFF2040B0, 0xFF1030A0, 0xFFB02020, 0xFF808080});
        assertEquals(200, color & 0xFF);
        assertTrue((color >> 16 & 0xFF) < 60);
    }

    @Test
    void darkArtStillGivesAVisibleColor() {
        assertEquals(200, BannerTint.dominant(new int[] {0xFF083008, 0xFF0A380A}) >> 8 & 0xFF);
    }

    @Test
    void onlyArtAcrossTheColorWheelIsRainbow() {
        int[] rainbow = {0xFFFF0000, 0xFFFF8000, 0xFFFFFF00, 0xFF80FF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF,
                0xFF8000FF, 0xFFFF00FF};
        assertTrue(BannerTint.isRainbow(rainbow));
        assertFalse(BannerTint.isRainbow(new int[] {0xFFFF0000, 0xFF00FF00, 0xFF0000FF}));
        assertFalse(BannerTint.isRainbow(new int[0]));
    }

    @Test
    void accentIsTheSecondHueInTheArt() {
        int[] art = {0xFF1030A0, 0xFF1030A0, 0xFF1030A0, 0xFFC08010};
        int accent = BannerTint.accent(art, BannerTint.dominant(art));
        assertEquals(200, accent >> 16 & 0xFF);
        assertTrue((accent & 0xFF) < 60);
    }

    @Test
    void oneHueArtStillGetsADifferentSheen() {
        int[] art = {0xFF1030A0, 0xFF1030A0};
        int main = BannerTint.dominant(art);
        assertNotEquals(main, BannerTint.accent(art, main));
    }

    @Test
    void highlightIsAsBrightAsTheArtsBrightestQuarter() {
        assertEquals(0xFFE0E0E0, BannerTint.highlight(new int[] {0xFF404040, 0xFFE0E0E0, 0xFF808080, 0x00FFFFFF}));
        assertEquals(0, BannerTint.highlight(new int[0]));
    }

    @Test
    void aSmallDetailColorsGreyArtOnlyAsATrace() {
        int[] art = new int[200];
        java.util.Arrays.fill(art, 0xFF808080);
        art[0] = art[1] = 0xFFC08010;
        assertEquals(0, BannerTint.dominant(art));
        assertEquals(200, BannerTint.trace(art) >> 16 & 0xFF);
    }

    @Test
    void greyAndClearArtHasNoTint() {
        assertEquals(0, BannerTint.dominant(new int[] {0xFF606060, 0xFFFFFFFF, 0x00FF0000}));
        assertEquals(0, BannerTint.dominant(new int[0]));
    }
}
