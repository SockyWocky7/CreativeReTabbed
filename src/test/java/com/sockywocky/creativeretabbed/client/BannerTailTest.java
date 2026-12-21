package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class BannerTailTest {

    @Test
    void startsAsTheMirrorOfTheRightEdge() {
        int[] src = {0xFF000000, 0xFF111111, 0xFF222222, 0xFF333333};
        int[] out = BannerTail.extend(src, 4, 1, 3);
        assertEquals(0xFF333333, out[0]);
    }

    @Test
    void dimsWithDistanceAndKeepsAlpha() {
        int[] src = new int[160 * 16];
        Arrays.fill(src, 0xFF808080);
        int[] out = BannerTail.extend(src, 160, 16, BannerTail.LENGTH);
        assertEquals(0xFF808080, out[0]);
        int far = out[BannerTail.LENGTH - 1];
        assertEquals(0xFF, far >>> 24);
        assertTrue((far & 0xFF) < 0x80);
    }

    @Test
    void clearArtStaysClear() {
        int[] out = BannerTail.extend(new int[8], 4, 2, 5);
        assertArrayEquals(new int[10], out);
    }
}
