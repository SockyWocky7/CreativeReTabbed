package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.sockywocky.creativeretabbed.client.CreditsCatalog.Entry;

import org.junit.jupiter.api.Test;

class CreditsSearchTest {

    private final Entry arthur = author("Arthur");
    private final Entry create = banner("Create1.png");
    private final Entry wire = banner("DriveByWire1.png");
    private final Entry sky = author("Sky_Builder");
    private final Entry create2 = banner("create2.png");
    private final Entry metal = banner("SNR_locometal1.png");
    private final List<Entry> all = List.of(arthur, create, wire, sky, create2, metal);

    @Test
    void authorMatchKeepsAllTheirBanners() {
        assertEquals(List.of(arthur, create, wire), search("ARTH"));
        assertEquals(List.of(sky, create2, metal), search("sky builder"));
    }

    @Test
    void bannerMatchKeepsItsAuthor() {
        assertEquals(List.of(arthur, create, sky, create2), search("create"));
        assertEquals(List.of(arthur, wire), search("drive by wire"));
        assertEquals(List.of(sky, metal), search("snr loco"));
    }

    @Test
    void extensionIsNotSearched() {
        assertEquals(List.of(), search("png"));
    }

    @Test
    void blankSearchShowsEverything() {
        assertEquals(all, search("  "));
        assertEquals(List.of(), search("nobody"));
    }

    private List<Entry> search(String query) {
        return CreditsCatalog.matching(all, query);
    }

    private static Entry author(String name) {
        return new Entry(true, name, 0, null, null);
    }

    private static Entry banner(String filename) {
        return new Entry(false, null, 0, null, filename);
    }
}
