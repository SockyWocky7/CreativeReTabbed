package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ScreenSwooshTest {

    @Test
    void whatBothScreensHaveNeverFades() {
        for (float entered : new float[] {0f, 0.4f, 1f}) {
            assertEquals(1f, ScreenSwoosh.shown(true, true, false, entered));
        }
    }

    @Test
    void nothingFadesUntilTheNextScreenIsIn() {
        assertEquals(1f, ScreenSwoosh.shown(true, true, true, 0.3f));
        assertEquals(1f, ScreenSwoosh.shown(true, false, true, 0.3f));
    }

    @Test
    void whatOnlyOneScreenHasFades() {
        assertEquals(0.25f, ScreenSwoosh.shown(true, false, false, 0.25f));
        assertEquals(0.75f, ScreenSwoosh.shown(false, true, false, 0.25f));
        assertEquals(0f, ScreenSwoosh.shown(false, false, false, 0.25f));
    }
}
