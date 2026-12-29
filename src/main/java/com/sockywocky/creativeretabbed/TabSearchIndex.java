package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenCustomHashSet;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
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

    private record Visibility(Contents<ItemStack> contents, Set<ItemStack> searchOnly) {}

    record Contents<T>(Collection<T> shown, Set<T> searchable) {}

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
        Contents<ItemStack> contents = contentsOf(tab);
        Set<ItemStack> searchOnly = ItemStackLinkedSet.createTypeAndComponentsSet();
        searchOnly.addAll(contents.searchable());
        contents.shown().forEach(searchOnly::remove);
        visibility.put(tab, new Visibility(contents, searchOnly));
    }

    private static Contents<ItemStack> contentsOf(CreativeModeTab tab) {
        Set<ItemStack> searchable = ItemStackLinkedSet.createTypeAndComponentsSet();
        searchable.addAll(tab.getSearchTabDisplayItems());
        return new Contents<>(List.copyOf(tab.getDisplayItems()), searchable);
    }

    // Items their own tabs keep out of search
    static <T> Set<T> parentOnly(List<Contents<T>> sources, Supplier<Set<T>> empty) {
        Set<T> out = empty.get();
        for (Contents<T> source : sources) {
            for (T item : source.shown()) {
                if (!source.searchable().contains(item)) {
                    out.add(item);
                }
            }
        }
        for (Contents<T> source : sources) {
            source.searchable().forEach(out::remove);
        }
        return out;
    }

    private static List<Contents<ItemStack>> foldedInto(CreativeModeTab tab) {
        ResourceLocation parent = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        List<Contents<ItemStack>> out = new ArrayList<>();
        if (parent == null || AbsorbedTabs.IDS.contains(parent)) {
            return out;
        }
        for (ResourceLocation id : AbsorbedTabs.IDS) {
            CreativeModeTab folded = parent.equals(Config.parentFor(id))
                    ? BuiltInRegistries.CREATIVE_MODE_TAB.get(id) : null;
            if (folded != null && folded != tab) {
                out.add(contentsOf(folded));
            }
        }
        return out;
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
        List<Contents<ItemStack>> sources = foldedInto(tab);
        if (original != null) {
            sources.add(original.contents());
        }
        parentOnly(sources, ItemStackLinkedSet::createTypeAndComponentsSet).forEach(rebuilt::remove);
        if (original != null) {
            rebuilt.addAll(original.searchOnly());
        }
        accessor.setDisplayItemsSearchTab(rebuilt);
        if (repaired++ == 0) {
            ReTabbed.LOGGER.debug("[CRT] rebuilt a creative tab's search index with the vanilla "
                    + "item-and-components lookup, so \"is in group\" filters and tab search match it again");
        }
    }
}
