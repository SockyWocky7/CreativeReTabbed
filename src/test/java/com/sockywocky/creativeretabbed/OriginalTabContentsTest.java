package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class OriginalTabContentsTest {
    @Test
    void itemsAddedByALayoutAreLeftOut() {
        Set<String> built = new LinkedHashSet<>(List.of("stone", "dirt", "diamond"));
        assertEquals(Set.of("stone", "dirt"),
                OriginalTabContents.without(built, List.of("diamond"), LinkedHashSet::new));
        assertEquals(Set.of("stone", "dirt", "diamond"), built);
    }

    @Test
    void untouchedTabsAreNotCopied() {
        Set<String> built = new LinkedHashSet<>(List.of("stone"));
        assertSame(built, OriginalTabContents.without(built, List.of(), LinkedHashSet::new));
    }
}
