package com.sockywocky.creativeretabbed;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenCustomHashSet;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;

public final class TabSearchIndex {

    // State
    private static int repaired;
    private static long revision;

    public static long revision() {
        return revision;
    }

    private TabSearchIndex() {}

    private record Visibility(Set<ItemStack> parentOnly, Set<ItemStack> searchOnly) {}
    private static final Map<CreativeModeTab, Visibility> visibility = new IdentityHashMap<>();

    static Runnable snapshotVisibility() {
        var saved = new IdentityHashMap<>(visibility);
        return () -> {
            visibility.clear();
            visibility.putAll(saved);
        };
    }

    static void clearVisibility() {
        visibility.clear();
    }

    static void rememberVisibility(CreativeModeTab tab) {
        Set<ItemStack> parent = ItemStackLinkedSet.createTypeAndComponentsSet();
        parent.addAll(tab.getDisplayItems());
        Set<ItemStack> searchOnly = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (ItemStack stack : tab.getSearchTabDisplayItems()) {
            if (!parent.remove(stack)) {
                searchOnly.add(stack);
            }
        }
        if (parent.isEmpty() && searchOnly.isEmpty()) {
            visibility.remove(tab);
        } else {
            visibility.put(tab, new Visibility(parent, searchOnly));
        }
    }

    // Repair
    public static void repair(CreativeModeTab tab) {
        if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
            revision++;
        }
        if (!(tab instanceof CreativeModeTabAccessor accessor)) {
            return;
        }
        Set<ItemStack> current;
        try {
            current = accessor.getDisplayItemsSearchTab();
        } catch (Throwable t) {
            return;
        }
        Visibility original = visibility.get(tab);
        if (current == null || (current.isEmpty() && original == null)
                || current instanceof ObjectLinkedOpenCustomHashSet) {
            return;
        }
        Set<ItemStack> rebuilt = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (ItemStack stack : current) {
            if (stack != null && !stack.isEmpty()) {
                rebuilt.add(stack);
            }
        }
        if (original != null) {
            rebuilt.removeAll(original.parentOnly());
            rebuilt.addAll(original.searchOnly());
        }
        accessor.setDisplayItemsSearchTab(rebuilt);
        if (repaired++ == 0) {
            ReTabbed.LOGGER.debug("[CRT] rebuilt a creative tab's search index with the vanilla "
                    + "item-and-components lookup, so \"is in group\" filters and tab search match it again");
        }
    }
}
