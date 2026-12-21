package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;

import com.sockywocky.creativeretabbed.TabLayout.Entry;

import org.junit.jupiter.api.Test;

class SectionOrderTest {

    private final Entry loose = Entry.item("test:loose");
    private final Entry a = Entry.section(0, "A");
    private final Entry a1 = Entry.item("test:z");
    private final Entry a2 = Entry.item("test:m");
    private final Entry a3 = Entry.item("test:c");
    private final Entry b = Entry.section(1, "B");
    private final Entry b1 = Entry.item("test:b");
    private final Entry c = Entry.section(2, "C");
    private final List<Entry> source = List.of(loose, a, a1, a2, a3, b, b1, c);

    @Test
    void movesWholeSections() {
        assertEquals(List.of(loose, b, b1, a, a1, a2, a3, c), SectionOrder.moved(source, a, 1));
        assertEquals(List.of(loose, b, b1, c, a, a1, a2, a3), SectionOrder.moved(source, a, 2));
        assertEquals(List.of(loose, c, a, a1, a2, a3, b, b1), SectionOrder.moved(source, c, -2));
    }

    @Test
    void movesStopAtTheEnds() {
        assertFalse(SectionOrder.canMove(source, a, -1));
        assertFalse(SectionOrder.canMove(source, b, 2));
        assertTrue(SectionOrder.canMove(source, b, 1));
        assertEquals(source, SectionOrder.moved(source, b, -2));
    }

    @Test
    void sortsOnlyItsOwnItems() {
        assertEquals(List.of(loose, a, a3, a2, a1, b, b1, c),
                SectionOrder.sorted(source, a, Comparator.naturalOrder()));
        assertFalse(SectionOrder.canSort(source, b));
        assertFalse(SectionOrder.canSort(source, c));
    }
}
