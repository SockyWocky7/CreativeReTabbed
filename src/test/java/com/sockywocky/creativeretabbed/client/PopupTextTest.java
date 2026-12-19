package com.sockywocky.creativeretabbed.client;

import static com.sockywocky.creativeretabbed.client.PopupText.Style.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.sockywocky.creativeretabbed.client.PopupText.Line;

import org.junit.jupiter.api.Test;

class PopupTextTest {

    @Test
    void readsHeadingsBulletsAndGaps() {
        assertEquals(List.of(new Line(HEADING, "Added"), new Line(BULLET, "One"), new Line(BULLET, "Two"),
                new Line(GAP, ""), new Line(TEXT, "Bye")),
                PopupText.parse("### Added\r\n- One\n*   Two\n\n\n---\nBye\n\n"));
    }

    @Test
    void stripsMarkupButKeepsPlainSymbols() {
        assertEquals("Thank you! <3   |   see some_mod_id and Ctrl+Z",
                PopupText.parse("**Thank you! <3   |   see some_mod_id and `Ctrl+Z`**").getFirst().text());
        assertEquals("the wiki now",
                PopupText.parse("[the wiki](https://a.b/c) *now* ![x](y.png)<br>").getFirst().text());
        assertEquals("2 * 3 * 4", PopupText.parse("2 * 3 * 4").getFirst().text());
    }

    @Test
    void blankTextHasNoLines() {
        assertTrue(PopupText.parse(null).isEmpty());
        assertTrue(PopupText.parse(" \n\n").isEmpty());
    }

    @Test
    void longTextNeverPushesButtonsOffScreen() {
        assertEquals(60, MenuPopup.bodyHeight(60, 70, 480));
        assertEquals(150, MenuPopup.bodyHeight(5000, 70, 480));
        assertEquals(132, MenuPopup.bodyHeight(5000, 100, 240));
        assertEquals(20, MenuPopup.bodyHeight(5000, 230, 240));
    }
}
