package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.sockywocky.creativeretabbed.Config.PageTransition;
import com.sockywocky.creativeretabbed.client.PageMotion.Pose;

class PageMotionTest {

    private static final int LENGTH = ScreenSwoosh.EXIT_MS + ScreenSwoosh.ENTER_MS;

    @Test
    void bothStylesStartOnTheOldPage() {
        for (PageTransition style : PageTransition.values()) {
            Pose first = PageMotion.at(style, 1, 0);
            assertEquals(1f, first.oldAlpha());
            assertEquals(0f, first.oldShift(), 0.001f);
            assertFalse(first.done());
        }
    }

    @Test
    void bothStylesEndOnTheNewPageInPlace() {
        for (PageTransition style : PageTransition.values()) {
            Pose last = PageMotion.at(style, 1, LENGTH);
            assertEquals(0f, last.oldAlpha());
            assertEquals(1f, last.newAlpha());
            assertEquals(0f, last.newShift(), 0.001f);
            assertTrue(last.done());
        }
    }

    @Test
    void fadingNeverMovesAnything() {
        for (long ms = 0; ms <= LENGTH; ms += 10) {
            Pose pose = PageMotion.at(PageTransition.FADE, 1, ms);
            assertEquals(0f, pose.oldShift(), 0.001f);
            assertEquals(0f, pose.newShift(), 0.001f);
        }
    }

    @Test
    void slidingNeverShowsBothPagesAtOnce() {
        for (long ms = 0; ms <= LENGTH; ms++) {
            Pose pose = PageMotion.at(PageTransition.SLIDE, 1, ms);
            assertTrue(pose.oldAlpha() == 0f || pose.newAlpha() == 0f, "both visible at " + ms);
        }
    }

    @Test
    void aLaterPageComesFromBelowAndAnEarlierOneFromAbove() {
        assertTrue(PageMotion.at(PageTransition.SLIDE, 1, 60).oldShift() < 0f);
        assertTrue(PageMotion.at(PageTransition.SLIDE, 1, 120).newShift() > 0f);
        assertTrue(PageMotion.at(PageTransition.SLIDE, -1, 60).oldShift() > 0f);
        assertTrue(PageMotion.at(PageTransition.SLIDE, -1, 120).newShift() < 0f);
    }
}
