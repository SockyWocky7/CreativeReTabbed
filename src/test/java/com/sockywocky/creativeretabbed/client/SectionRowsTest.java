package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.sockywocky.creativeretabbed.grid.GridLayout;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.Section.StickySection;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SectionRowsTest {
    private static final ResourceLocation TAB = ResourceLocation.parse("test:rows");
    private final List<Section<?>> sections = new ArrayList<>();

    private record Sample(ResourceLocation id, ConglomerateOfItems items) implements Section<Sample>, StickySection {
        @Override public boolean isSticky() { return true; }
        @Override public void render(GuiGraphics g, Font font, int x, int y) {}
    }

    private Sample sample(String name, int size) {
        var items = ConglomerateOfItems.create();
        items.getStacks().addAll(Collections.nCopies(size, null));
        return new Sample(ResourceLocation.parse("test:" + name), items);
    }

    @AfterEach
    void release() {
        FastSectionRows.endFrame();
        FastSectionRows.invalidate();
        FancyTabSections.REGISTERED_TABS.remove(TAB);
        FTSInternal.COLLAPSED.clear();
        BannerRenderer.CURRENT_ROW = 0;
    }

    @Test
    void handlesEmptyStickyCollapsedAndReorderedSections() {
        var empty = sample("empty", 0);
        var multi = sample("multi", 10);
        var last = sample("last", 2);
        sections.addAll(List.of(empty, multi, last));
        FancyTabSections.REGISTERED_TABS.put(TAB, sections);
        var shapes = List.of(new GridLayout.SectionShape("empty", 0, false),
                new GridLayout.SectionShape("multi", 10, false), new GridLayout.SectionShape("last", 2, false));
        assertArrayEquals(new int[] {0, 1, 4}, GridLayout.bannerRows(shapes, 9));
        FastSectionRows.beginFrame(TAB);
        assertEquals(1, FastSectionRows.rowFor(multi));
        assertEquals(4, FastSectionRows.rowFor(last));
        BannerRenderer.CURRENT_ROW = 3;
        assertEquals(3, FastSectionRows.rowFor(multi));
        assertFalse(FastSectionRows.isBannerRow(TAB, 1));
        assertTrue(FastSectionRows.isBannerRow(TAB, 3));
        FastSectionRows.endFrame();

        BannerRenderer.CURRENT_ROW = 0;
        FTSInternal.COLLAPSED.add(multi);
        FastSectionRows.beginFrame(TAB);
        assertEquals(2, FastSectionRows.rowFor(last));
        FastSectionRows.endFrame();
        Collections.swap(sections, 0, 2);
        FastSectionRows.beginFrame(TAB);
        assertEquals(3, FastSectionRows.rowFor(empty));
        FastSectionRows.endFrame();
        last.items().getStacks().clear();
        FastSectionRows.beginFrame(TAB);
        assertEquals(2, FastSectionRows.rowFor(empty));
    }

    @Test
    void pruningRetainsForeignSectionsAndOnlyCurrentCrtContainer() {
        var other = sample("other", 2);
        FTSInternal.COLLAPSED.add(other);
        FancyTabSections.REGISTERED_TABS.put(TAB, sections);
        for (int i = 0; i < 100; i++) {
            var replacement = new CrtSection(TAB, null, null, null, ConglomerateOfItems.create());
            sections.clear();
            sections.add(replacement);
            FTSInternal.COLLAPSED.add(replacement);
            CollapseSync.layoutChanged();
            CollapseSync.tick();
            assertEquals(2, FTSInternal.COLLAPSED.size());
            assertTrue(FTSInternal.COLLAPSED.contains(replacement));
        }
        CollapseSync.disconnect();
        assertEquals(java.util.Set.of(other), FTSInternal.COLLAPSED);
    }
}
