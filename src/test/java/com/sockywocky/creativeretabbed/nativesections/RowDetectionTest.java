package com.sockywocky.creativeretabbed.nativesections;

import java.util.List;
import java.util.HashSet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RowDetectionTest {
    private static List<GapRowParser.Segment> rows(String... lines) {
        List<Boolean> empty = String.join("", lines).chars().mapToObj(c -> c == '.').toList();
        return GapRowParser.withItems(GapRowParser.parse(empty, 9));
    }

    @Test void keepsBannerRowsAndItemOrder() {
        var groups = rows(".........", "x.x......", ".........", "xxxx.....", ".........", "x");
        assertTrue(GapRowParser.hasSections(groups));
        assertEquals(List.of(0, 2, 4), groups.stream().map(GapRowParser.Segment::bannerRow).toList());
        assertEquals(List.of(9, 11, 27, 28, 29, 30, 45), groups.stream().flatMap(g -> g.slots().stream()).toList());
    }

    @Test void ignoresPaddingAndScatteredSpaces() {
        assertFalse(GapRowParser.hasSections(rows(".........", "xx.......", ".........")));
        assertFalse(GapRowParser.hasSections(rows("x........", "........x", "x..x.....", "....")));
        assertFalse(GapRowParser.hasSections(rows(".........", ".........")));
    }

    @Test void permitsUnlabelledFirstGroupAndSkipsEmptyGroups() {
        var groups = rows("x........", ".........", ".........", ".x");
        assertTrue(GapRowParser.hasSections(groups));
        assertEquals(List.of(-1, 2), groups.stream().map(GapRowParser.Segment::bannerRow).toList());
    }

    @Test void matchesOnlyUnambiguousBannerKeys() {
        String diesel = "textures/gui/sprites/section_banner_diesel.png";
        var paths = List.of(diesel, "banner.png", "steam_banner.png");
        assertEquals(new BannerMatcher.Match(diesel, "diesel"),
                BannerMatcher.unique(paths, List.of("diesel_engine", "diesel_pump")));
        assertNull(BannerMatcher.unique(paths, List.of("diesel_engine", "steam_engine")));
        assertNull(BannerMatcher.unique(paths, List.of("steampunk", "biodiesel")));
    }

    @Test void stableIdsSurviveReorderAndAvoidCollisions() {
        var used = new HashSet<String>();
        String a = SyntheticSectionId.of("test:main", "test:steam", used::contains);
        used.add(a);
        assertEquals(a + "_2", SyntheticSectionId.of("test:main", "test:steam", used::contains));
        used.clear();
        used.add(SyntheticSectionId.of("test:main", "test:diesel", used::contains));
        assertEquals(a, SyntheticSectionId.of("test:main", "test:steam", used::contains));
    }
}
