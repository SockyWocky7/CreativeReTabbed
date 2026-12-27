package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TurningEdgeTest {

    private static float at(int px, int py, float turn) {
        return GlassDropdown.turnedAt(px, py, 10, 20, 200, 100, turn);
    }

    @Test
    void startsLightAtTheTopLeft() {
        assertEquals(0f, at(10, 20, 0f), 0.001f);
        assertEquals(1f, at(210, 120, 0f), 0.001f);
    }

    @Test
    void theLightGoesClockwiseAlongTheEdge() {
        assertEquals(0f, at(110, 20, 1f / 6f), 0.001f);
        assertEquals(0f, at(210, 20, 1f / 3f), 0.001f);
        assertEquals(0f, at(210, 70, 5f / 12f), 0.001f);
        assertEquals(0f, at(210, 120, 0.5f), 0.001f);
        assertEquals(0f, at(110, 120, 2f / 3f), 0.001f);
        assertEquals(0f, at(10, 120, 5f / 6f), 0.001f);
        assertEquals(0f, at(10, 70, 11f / 12f), 0.001f);
    }

    @Test
    void mostOfTheEdgeStaysDark() {
        int lit = 0;
        for (int px = 10; px < 210; px++) {
            lit += (at(px, 20, 0f) < 0.5f ? 1 : 0) + (at(px, 120, 0f) < 0.5f ? 1 : 0);
        }
        assertTrue(lit > 20 && lit < 120, "lit pixels: " + lit);
    }

    @Test
    void aFullTurnLoopsWithoutAJump() {
        for (int px = 10; px <= 210; px += 20) {
            assertEquals(at(px, 20, 0f), at(px, 20, 1f), 0.01f);
        }
    }

    @Test
    void staysInRange() {
        for (float turn = 0f; turn < 1f; turn += 0.05f) {
            for (int px = 10; px <= 210; px += 10) {
                float value = at(px, 120, turn);
                assertTrue(value >= -0.001f && value <= 1.001f);
            }
        }
    }
}
