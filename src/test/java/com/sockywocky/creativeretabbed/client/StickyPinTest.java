package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StickyPinTest {
    private static final int[] STARTS = {0, 4, 5, 6};
    private static final boolean[] ALL = {true, true, true, true};

    @Test
    void staysPutInsideASection() {
        assertEquals(new StickyPin(0, 0), StickyPin.at(STARTS, ALL, 0));
        assertEquals(new StickyPin(0, 0), StickyPin.at(STARTS, ALL, 25));
        assertEquals(new StickyPin(0, 0), StickyPin.at(STARTS, ALL, 3 * 18));
        assertEquals(new StickyPin(3, 0), StickyPin.at(STARTS, ALL, 500));
    }

    @Test
    void nextBannerPushesThePinnedOneOut() {
        assertEquals(new StickyPin(0, -1), StickyPin.at(STARTS, ALL, 3 * 18 + 1));
        assertEquals(new StickyPin(0, -17), StickyPin.at(STARTS, ALL, 4 * 18 - 1));
        assertEquals(new StickyPin(1, 0), StickyPin.at(STARTS, ALL, 4 * 18));
        assertEquals(new StickyPin(1, -9), StickyPin.at(STARTS, ALL, 4 * 18 + 9));
        assertEquals(new StickyPin(2, 0), StickyPin.at(STARTS, ALL, 5 * 18));
    }

    @Test
    void neverOverlapsOrJumps() {
        for (int top = 0; top < 8 * 18; top++) {
            StickyPin pin = StickyPin.at(STARTS, ALL, top);
            if (pin.index() + 1 < STARTS.length) {
                assertTrue(pin.cover() <= STARTS[pin.index() + 1] * 18 - top);
            }
            StickyPin next = StickyPin.at(STARTS, ALL, top + 1);
            if (next.index() == pin.index()) {
                assertTrue(Math.abs(next.y() - pin.y()) <= 1);
            } else {
                assertEquals(1, pin.cover());
                assertEquals(0, next.y());
            }
        }
    }

    @Test
    void ignoresNonStickyAndEmpty() {
        assertNull(StickyPin.at(STARTS, new boolean[] {false, true, true, true}, 10));
        assertNull(StickyPin.at(new int[0], new boolean[0], 10));
    }
}
