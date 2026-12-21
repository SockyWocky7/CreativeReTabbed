package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class BannerGlowTest {

    private static int[] frame(int fill, int otherFrom, int otherTo) {
        int[] out = new int[10];
        Arrays.fill(out, fill);
        Arrays.fill(out, otherFrom, otherTo, 0xFFFFFFFF);
        return out;
    }

    @Test
    void aMovingPartDoesNotRedrawTheBanner() {
        int[][] frames = {frame(0xFF202020, 0, 0), frame(0xFF202020, 1, 4), frame(0xFF202020, 6, 9)};
        assertFalse(BannerGlow.redrawn(frames));
    }

    @Test
    void aWholeBannerChangingColorDoes() {
        assertTrue(BannerGlow.redrawn(new int[][] {frame(0xFF202020, 0, 0), frame(0xFFE0E0E0, 0, 0)}));
    }

    @Test
    void passingThingsAreNotPartOfTheRestingArt() {
        int[][] frames = {frame(0xFF202020, 0, 0), frame(0xFF202020, 1, 4), frame(0xFF202020, 6, 9)};
        assertArrayEquals(frames[0], BannerGlow.resting(frames));
    }

    @Test
    void easingAlwaysArrives() {
        int color = 0xFF000000;
        for (int i = 0; i < 300; i++) {
            color = BannerGlow.ease(color, 0xFF030201, 0.05f);
        }
        assertEquals(0xFF030201, color);
        assertEquals(0xFF102030, BannerGlow.ease(0xFF000000, 0xFF102030, 1f));
    }
}
