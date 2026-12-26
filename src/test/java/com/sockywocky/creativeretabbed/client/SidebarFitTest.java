package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SidebarFitTest {
    private static final int JUMP = 6;
    private static final int MAIN = 9;
    private static final int GAPS = 2;

    private static int room(int screenHeight) {
        return screenHeight - 16 - 39 - 30 - 5;
    }

    private static SidebarFit section(int screenHeight) {
        return SidebarFit.of(room(screenHeight), 0, JUMP, MAIN, GAPS);
    }

    @Test
    void roomyWhenTall() {
        SidebarFit fit = section(420);
        assertEquals(17, fit.rowH());
        assertEquals(11, fit.sepH());
        assertTrue(fit.version());
        assertFalse(fit.jumpCut() || fit.mainCut());
    }

    @Test
    void everythingFitsInAWindow() {
        for (int height : new int[] {335, 360}) {
            SidebarFit fit = section(height);
            assertFalse(fit.jumpCut() || fit.mainCut(), "cut at " + height);
            assertTrue(fit.rowH() >= 14, "cramped at " + height);
        }
    }

    @Test
    void neverSpillsOut() {
        for (int height = 200; height < 500; height++) {
            for (int jump = 0; jump < 20; jump++) {
                for (int extra = 0; extra <= 10; extra += 5) {
                    SidebarFit fit = SidebarFit.of(room(height), extra, jump, MAIN, GAPS);
                    int used = fit.jumpH() + fit.dividerH() + fit.mainH()
                            + (fit.mainCut() ? SidebarFit.CUE_H : 0) + SidebarFit.versionHeight(fit.version());
                    assertTrue(used <= room(height) - extra, height + " " + jump + " " + extra);
                    assertTrue(fit.rowH() >= 13);
                }
            }
        }
    }

    @Test
    void longTabListScrollsBeforeTheActionsDo() {
        SidebarFit fit = SidebarFit.of(room(335), 0, 20, MAIN, GAPS);
        assertTrue(fit.jumpCut());
        assertFalse(fit.mainCut());
        assertTrue(fit.jumpH() >= 4 * fit.rowH());
        assertTrue(fit.dividerH() >= SidebarFit.CUE_H);
    }

    @Test
    void headerGrowthKeepsTheVersion() {
        for (int height = 200; height < 500; height++) {
            assertEquals(section(height).version(),
                    SidebarFit.of(room(height), 10, JUMP, MAIN, GAPS).version());
        }
    }
}
