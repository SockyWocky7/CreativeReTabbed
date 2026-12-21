package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.util.List;

import org.junit.jupiter.api.Test;

class SectionDuplicateTest {

    @Test
    void copyLandsAfterTheOriginalWithAFreshId() {
        TabLayout.Entry first = TabLayout.Entry.section(0, "Wood", "minecraft:building_blocks");
        TabLayout.Entry log = TabLayout.Entry.item("minecraft:oak_log");
        TabLayout.Entry second = TabLayout.Entry.section(1, "Gems");
        TabLayout layout = new TabLayout("creativeretabbed:custom_0", null, null, 2,
                List.of(first, log, second), List.of(), true);

        List<TabLayout.Entry> out = layout.withSectionDuplicated(first, true).safeEntries();

        assertEquals(List.of(first, log, TabLayout.Entry.section(2, "Wood"), log, second), out);
        assertNotSame(out.get(1), out.get(3));
        assertEquals(List.of(first, log, TabLayout.Entry.section(2, "Wood"), second),
                layout.withSectionDuplicated(first, false).safeEntries());
    }
}
