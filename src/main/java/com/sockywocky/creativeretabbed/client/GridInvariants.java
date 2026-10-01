package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenCustomHashSet;

import com.sockywocky.creativeretabbed.CustomTabRegistry;
import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.grid.GridLayout;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;

public final class GridInvariants {

    // Constants
    private static final boolean ENABLED = Boolean.getBoolean("creativeretabbed.debugGrid");
    private static final int COLUMNS = 9;
    private static final int SEARCH_CHECK_LIMIT = 20_000;
    private static final int DUMP_SECTIONS = 40;

    // State
    private static boolean searchSkipNoted;

    // Construction
    private GridInvariants() {}

    // Entry point
    public static void check(String caller) {
        if (!ENABLED) {
            return;
        }
        try {
            for (Map.Entry<ResourceLocation, List<Section<?>>> entry : FancyTabSections.REGISTERED_TABS.entrySet()) {
                ResourceLocation id = entry.getKey();
                if (!ReTabbed.MANAGED_PARENTS.contains(id) && !CustomTabRegistry.isCustomTab(id)) {
                    continue;
                }
                CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
                if (tab != null) {
                    checkTab(id, tab, entry.getValue(), caller);
                }
            }
        } catch (Throwable t) {
            GuardLog.report("grid integrity check after " + caller + " failed", t);
        }
    }

    // Per tab checks
    private static void checkTab(ResourceLocation id, CreativeModeTab tab, List<Section<?>> sections, String caller) {
        Collection<ItemStack> display = tab.getDisplayItems();
        if (display == null || sections == null || sections.isEmpty()) {
            return;
        }
        List<GridLayout.SectionShape> shapes = new ArrayList<>(sections.size());
        for (Section<?> section : sections) {
            List<ItemStack> stacks = section.items().getStacks();
            shapes.add(new GridLayout.SectionShape(String.valueOf(section.id()), stacks == null ? 0 : stacks.size(),
                    FTSInternal.isCollapsed(section)));
        }
        List<Boolean> empty = new ArrayList<>(display.size());
        for (ItemStack stack : display) {
            empty.add(stack == null || stack.isEmpty());
        }

        List<GridLayout.Violation> violations = GridLayout.verify(empty, shapes, COLUMNS);
        Set<GridLayout.Kind> reported = EnumSet.noneOf(GridLayout.Kind.class);
        for (GridLayout.Violation violation : violations) {
            if (reported.add(violation.kind())) {
                GuardLog.report("grid|" + id + "|" + violation.kind(),
                        "grid check after " + caller + ": " + id + " " + violation.kind()
                                + (violation.sectionId() == null ? "" : " in " + violation.sectionId())
                                + " expected " + violation.expected() + " actual " + violation.actual()
                                + " first row " + violation.row() + " (" + count(violations, violation.kind())
                                + " of this kind); display " + display.size() + " slots, sections "
                                + describe(shapes));
            }
        }
        checkSearchSet(id, tab, display, caller);
    }

    // Search set comparison
    private static void checkSearchSet(ResourceLocation id, CreativeModeTab tab, Collection<ItemStack> display,
            String caller) {
        if (display.size() > SEARCH_CHECK_LIMIT) {
            if (!searchSkipNoted) {
                searchSkipNoted = true;
                ReTabbed.LOGGER.debug("[CRT] grid check skips the search-set comparison on tabs over "
                        + "{} slots ({} has {})", SEARCH_CHECK_LIMIT, id, display.size());
            }
            return;
        }
        if (!(tab instanceof CreativeModeTabAccessor accessor)) {
            return;
        }
        Set<ItemStack> search = accessor.getDisplayItemsSearchTab();
        if (search == null) {
            return;
        }
        if (!search.isEmpty() && !(search instanceof ObjectLinkedOpenCustomHashSet)) {
            GuardLog.report("grid|" + id + "|SEARCH_SET_TYPE", "grid check after " + caller + ": " + id
                    + " search set is a " + search.getClass().getSimpleName()
                    + ", so contains() matches nothing");
        }
        Set<ItemStack> lookup = ItemStackLinkedSet.createTypeAndComponentsSet();
        lookup.addAll(search);
        int missing = 0;
        int firstSlot = -1;
        String firstItem = null;
        int slot = 0;
        for (ItemStack stack : display) {
            if (stack != null && !stack.isEmpty() && !lookup.contains(stack)) {
                if (missing++ == 0) {
                    firstSlot = slot;
                    firstItem = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                }
            }
            slot++;
        }
        if (missing > 0) {
            GuardLog.report("grid|" + id + "|SEARCH_MISSING", "grid check after " + caller + ": " + id + " has "
                    + missing + " displayed item(s) not in its search set, first " + firstItem + " at row "
                    + (firstSlot / COLUMNS));
        }
    }

    // Report helpers
    private static int count(List<GridLayout.Violation> violations, GridLayout.Kind kind) {
        int n = 0;
        for (GridLayout.Violation violation : violations) {
            if (violation.kind() == kind) {
                n++;
            }
        }
        return n;
    }

    private static String describe(List<GridLayout.SectionShape> shapes) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < shapes.size() && i < DUMP_SECTIONS; i++) {
            GridLayout.SectionShape shape = shapes.get(i);
            if (i > 0) {
                out.append(", ");
            }
            out.append(shape.id()).append('=').append(shape.itemCount());
            if (shape.collapsed()) {
                out.append('c');
            }
        }
        if (shapes.size() > DUMP_SECTIONS) {
            out.append(", +").append(shapes.size() - DUMP_SECTIONS).append(" more");
        }
        return out.append(']').toString();
    }
}
