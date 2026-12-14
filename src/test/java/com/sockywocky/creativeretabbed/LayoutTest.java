package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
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

    @Test
    void repeatedSlotsRetainVariantsButDoNotRestoreFilteredItems() {
        var a = TabLayout.Entry.item("a");
        var b = TabLayout.Entry.item("b");
        var hidden = TabLayout.Entry.item("hidden");
        var tab = TabLayout.empty(TabLayout.idForSlot(1), null, null)
                .withEntries(List.of(a, hidden, b, a, hidden, b));
        var live = List.of("a1", "a2", "b1", "extra");
        var slots = List.copyOf(LayoutApplier.repeatSlots(tab, live, item -> item.substring(0, 1), String::new));
        assertEquals(List.of("a1", "a2", "b1", "a1", "a2", "b1", "extra"), slots);
        assertNotSame(slots.get(0), slots.get(3));
        assertSame(live, LayoutApplier.repeatSlots(tab.withEntries(List.of(a, b)), live, item -> item, String::new));
    }

    @Test
    void onlyInitialOrderUsesNamesAndFilteredMovesPreserveHiddenSlots() {
        var a = ResourceLocation.parse("test:a");
        var b = ResourceLocation.parse("test:b");
        var c = ResourceLocation.parse("test:c");
        var d = ResourceLocation.parse("test:d");
        var initial = TabOrder.sections(List.of(c, a, b), List.of(), ResourceLocation::getPath);
        assertEquals(List.of(a, b, c), initial);
        var saved = TabOrder.mergeVisible(List.of(), initial);
        var moved = TabOrder.mergeVisible(saved, List.of(c, a));
        assertEquals(List.of("test:c", "test:b", "test:a"), moved);
        assertEquals(List.of(c, b, a, d), TabOrder.sections(List.of(a, d, b, c), moved,
                id -> fail("A renamed section must not trigger a sort by name")));
        assertEquals(List.of(c, d, b), TabOrder.sections(List.of(d, c, b), List.of("test:c"),
                ResourceLocation::getPath));
    }
}
