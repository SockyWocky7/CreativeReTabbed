package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ThankYouPanelTest {

    private static float peak(long age) {
        float best = 0.01f;
        float where = -1f;
        for (float at = 0f; at <= 1f; at += 0.01f) {
            float value = GlassDropdown.bandAt(at, ThankYouPanel.shinePass(age));
            if (value > best) {
                best = value;
                where = at;
            }
        }
        return where;
    }

    @Test
    void theLightCrossesFromTheTopLeftToTheBottomRight() {
        assertTrue(peak(1300) < 0.1f);
        assertEquals(0.5f, peak(2550), 0.02f);
        assertTrue(peak(3800) > 0.9f);
    }

    @Test
    void theEdgeIsPlainWhenItOpensAndBetweenPasses() {
        assertEquals(-1f, peak(0));
        assertEquals(-1f, peak(5500));
        assertEquals(peak(2550), peak(2550 + 6500));
    }

    @Test
    void theHeartsLoopWithoutAJump() {
        for (int period : new int[] {ThankYouPanel.COLUMN, ThankYouPanel.ROW * 2}) {
            float last = 0f;
            for (long time = 0; time < 60_000; time += 16) {
                float now = ThankYouPanel.drift(time, period);
                float step = (now - last + period) % period;
                assertTrue(step < 0.2f, "step " + step + " at " + time);
                last = now;
            }
        }
    }
}
