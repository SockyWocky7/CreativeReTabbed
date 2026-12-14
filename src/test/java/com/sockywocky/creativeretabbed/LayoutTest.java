package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import net.minecraft.world.item.CreativeModeTab.TabVisibility;

import org.junit.jupiter.api.Test;

class LayoutTest {
    @Test
    void bulkRemovalUsesIdentityAndOnlyTombstonesTheLastCopy() {
        var first = TabLayout.Entry.item("test:a");
        var second = TabLayout.Entry.item("test:a");
        var third = TabLayout.Entry.item("test:b");
        var tab = new TabLayout("test:tab", null, null, 0, List.of(first, second, third), List.of("test:c"), true);
        var changed = tab.withEntriesRemoved(List.of(first, third, TabLayout.Entry.item("test:a")));
        assertSame(second, changed.safeEntries().getFirst());
        assertEquals(List.of("test:c", "test:b"), changed.safeRemoved());
        assertEquals(List.of("test:c", "test:b", "test:a"), changed.withEntriesRemoved(List.of(second)).safeRemoved());
        var custom = TabLayout.empty(TabLayout.idForSlot(1), null, null).withEntries(tab.entries());
        assertTrue(custom.withEntriesRemoved(tab.entries()).safeRemoved().isEmpty());
    }

    @Test
    void layoutKeepsParentOnlyAndAvoidsReinsertingSearchEntries() {
        assertEquals(TabVisibility.PARENT_TAB_ONLY, LayoutApplier.visibility(false, false));
        assertEquals(TabVisibility.PARENT_TAB_ONLY, LayoutApplier.visibility(false, true));
        assertEquals(TabVisibility.PARENT_TAB_ONLY, LayoutApplier.visibility(true, true));
        assertEquals(TabVisibility.PARENT_AND_SEARCH_TABS, LayoutApplier.visibility(true, false));
    }
}
