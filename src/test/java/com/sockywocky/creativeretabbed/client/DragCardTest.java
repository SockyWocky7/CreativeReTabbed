package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DragCardTest {

    @Test
    void itemCardsShrinkToFit() {
        assertEquals(new DragCard.Size(1, 1, 0, 26, 26), DragCard.Size.of(1, false));
        assertEquals(new DragCard.Size(9, 2, 0, 170, 44), DragCard.Size.of(10, false));
    }

    @Test
    void longSelectionsCountWhatIsHidden() {
        assertEquals(new DragCard.Size(9, 3, 0, 170, 62), DragCard.Size.of(27, false));
        assertEquals(new DragCard.Size(9, 3, 13, 170, 73), DragCard.Size.of(40, false));
    }

    @Test
    void sectionCardsKeepBannerWidth() {
        assertEquals(new DragCard.Size(9, 0, 0, 170, 26), DragCard.Size.of(0, true));
        assertEquals(new DragCard.Size(9, 1, 0, 170, 44), DragCard.Size.of(2, true));
    }
}
