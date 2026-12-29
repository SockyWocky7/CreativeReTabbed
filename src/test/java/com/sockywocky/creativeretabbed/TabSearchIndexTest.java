package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TabSearchIndexTest {

    private static TabSearchIndex.Contents<String> tab(List<String> shown, String... searchable) {
        return new TabSearchIndex.Contents<>(shown, Set.of(searchable));
    }

    @Test
    void foldedTabsKeepTheirItemsOutOfSearch() {
        var own = tab(List.of("cogwheel", "shaft"), "cogwheel", "shaft");
        var folded = tab(List.of("engine", "pipe"), "pipe");
        assertEquals(Set.of("engine"), TabSearchIndex.parentOnly(List.of(own, folded), LinkedHashSet::new));
    }

    @Test
    void anItemSearchableInAnyTabStaysSearchable() {
        var own = tab(List.of("engine"), "engine");
        var folded = tab(List.of("engine"));
        assertEquals(Set.of(), TabSearchIndex.parentOnly(List.of(folded, own), LinkedHashSet::new));
        assertEquals(Set.of(), TabSearchIndex.parentOnly(List.of(own, folded), LinkedHashSet::new));
    }
}
