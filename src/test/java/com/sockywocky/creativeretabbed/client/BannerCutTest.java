package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import com.sockywocky.creativeretabbed.TabLayout;

import org.junit.jupiter.api.Test;

class BannerCutTest {

    private final TabLayout.Entry a = TabLayout.Entry.section(0, "A");
    private final TabLayout.Entry b = TabLayout.Entry.section(1, "B");
    private final List<TabLayout.Entry> source = new ArrayList<>();

    BannerCutTest() {
        source.add(a);
        for (int i = 0; i < 6; i++) {
            source.add(TabLayout.Entry.item("test:a" + i));
        }
        source.add(b);
        source.add(TabLayout.Entry.item("test:b0"));
        source.add(TabLayout.Entry.item("test:b1"));
    }

    private int at(TabLayout.Entry held, int bannerTop) {
        return BannerCut.indexAt(source, held, 4, 18, 17, bannerTop);
    }

    @Test
    void snapsToTheNearestRow() {
        assertEquals(1, at(b, 18));
        assertEquals(1, at(b, 26));
        assertEquals(5, at(b, 28));
        assertEquals(5, at(b, 36));
    }

    @Test
    void oldSpotStaysReachable() {
        assertEquals(7, at(b, 45));
        assertEquals(source.size(), at(b, 54));
    }

    @Test
    void cutsAroundOtherBanners() {
        assertEquals(0, at(a, 0));
        assertEquals(7, at(a, 36));
        assertEquals(8, at(a, 54));
    }

    @Test
    void outsideTheListIsTheNearestEnd() {
        assertEquals(0, at(b, -50));
        assertEquals(source.size(), at(b, 500));
    }
}
