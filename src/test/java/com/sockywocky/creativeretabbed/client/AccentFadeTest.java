package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AccentFadeTest {

    private static final AccentFade.Shade BLUE = new AccentFade.Shade(0f, 1f, 1f);
    private static final AccentFade.Shade CYAN = new AccentFade.Shade(-20f, 1f, 1.04f);

    private static AccentFade openOnBlue() {
        AccentFade fade = new AccentFade();
        assertEquals(BLUE, fade.toward(BLUE, 5000, true));
        return fade;
    }

    @Test
    void switchingMenusEasesAndArrives() {
        AccentFade fade = openOnBlue();
        assertEquals(BLUE, fade.toward(CYAN, 5016, true));
        float last = 0f;
        for (long now = 5032; now < 5016 + AccentFade.FADE_MS; now += 16) {
            float hue = fade.toward(CYAN, now, true).hue();
            assertTrue(hue < last && hue > CYAN.hue());
            last = hue;
        }
        assertEquals(CYAN, fade.toward(CYAN, 5040 + AccentFade.FADE_MS, true));
    }

    @Test
    void aSlowFrameDoesNotSkipTheFade() {
        AccentFade fade = openOnBlue();
        fade.toward(CYAN, 5016, true);
        assertTrue(fade.toward(CYAN, 5616, true).hue() > CYAN.hue() / 2);
    }

    @Test
    void turningBackMidwayStartsFromTheShownColor() {
        AccentFade fade = openOnBlue();
        fade.toward(CYAN, 5016, true);
        AccentFade.Shade midway = null;
        for (long now = 5032; now < 5150; now += 16) {
            midway = fade.toward(CYAN, now, true);
        }
        assertEquals(midway, fade.toward(BLUE, 5150, true));
    }

    @Test
    void reopeningOrAnimationsOffSnaps() {
        AccentFade fade = openOnBlue();
        assertEquals(CYAN, fade.toward(CYAN, 5001 + AccentFade.CLOSED_MS, true));
        assertEquals(BLUE, fade.toward(BLUE, 5002 + AccentFade.CLOSED_MS, false));
    }
}
