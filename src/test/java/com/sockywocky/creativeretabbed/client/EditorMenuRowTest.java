package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EditorMenuRowTest {

    @Test
    void staysWhileMostOfTheRowShows() {
        assertTrue(new EditorMenu.Row(40, 18, 40, 200).inView());
        assertTrue(new EditorMenu.Row(32, 18, 40, 200).inView());
        assertTrue(new EditorMenu.Row(188, 18, 40, 200).inView());
    }

    @Test
    void fadesAsTheMenuRunsPastTheList() {
        EditorMenu.Row row = new EditorMenu.Row(100, 18, 40, 200);
        assertEquals(1f, row.visibility(60, 140));
        assertEquals(0.5f, row.visibility(28, 108));
        assertEquals(0.5f, row.visibility(132, 212));
        assertEquals(0f, row.visibility(16, 96));
        assertEquals(1f, row.visibility(40, 240));
    }

    @Test
    void leavesOnceTheRowIsMostlyGone() {
        assertFalse(new EditorMenu.Row(30, 18, 40, 200).inView());
        assertFalse(new EditorMenu.Row(192, 18, 40, 200).inView());
        assertFalse(new EditorMenu.Row(-300, 18, 40, 200).inView());
    }
}
