package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class LayoutApplier {

    // State
    private static final Map<BuildCreativeModeTabContentsEvent, FirstPass> FIRST_PASS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private record FirstPass(List<ItemStack> input, Set<ItemStack> shown) {}

    // Construction
    private LayoutApplier() {}

    // Item id listing
    public static List<String> producedIds(Iterable<ItemStack> stacks) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ItemStack stack : stacks) {
            String id = idOf(stack);
            if (id != null && seen.add(id)) {
                out.add(id);
            }
        }
        return out;
    }

    public static Collection<ItemStack> displaySlots(ResourceLocation id, Collection<ItemStack> live) {
        TabLayout layout = id == null ? null : TabLayoutStore.byId(id);
        if (layout == null || layout.sectionCount() != 0 || (!layout.isCustom() && !layout.seeded())) {
            return live;
        }
        return repeatSlots(layout, live, LayoutApplier::idOf, ItemStack::copy);
    }

    static <T> Collection<T> repeatSlots(TabLayout layout, Collection<T> live,
            Function<T, String> key, UnaryOperator<T> copy) {
        Set<String> placed = new HashSet<>();
        boolean repeated = false;
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isItem() && !placed.add(entry.item())) {
                repeated = true;
                break;
            }
        }
        if (!repeated) {
            return live;
        }
        Map<String, List<T>> variants = new LinkedHashMap<>();
        for (T stack : live) {
            variants.computeIfAbsent(key.apply(stack), ignored -> new ArrayList<>()).add(stack);
        }
        List<T> slots = new ArrayList<>();
        placed.clear();
        for (TabLayout.Entry entry : layout.safeEntries()) {
            List<T> stacks = variants.get(entry.item());
            if (!entry.isItem() || stacks == null) {
                continue;
            }
            if (placed.add(entry.item())) {
                slots.addAll(stacks);
            } else {
                for (T stack : stacks) {
                    slots.add(copy.apply(stack));
                }
            }
        }
        for (T stack : live) {
            if (!placed.contains(key.apply(stack))) {
                slots.add(stack);
            }
        }
        return slots;
    }

    // Applying a layout
    public static void apply(BuildCreativeModeTabContentsEvent event, ResourceLocation tabId) {
        OriginalTabContents.beginLayout(event);
        TabLayout layout = TabLayoutStore.byId(tabId);
        if (layout == null || layout.isCustom() || !layout.seeded()) {
            return;
        }
        if (layout.hasSourcedSections()) {
            applyRemovals(event, layout);
            return;
        }
        List<ItemStack> current = new ArrayList<>(event.getParentEntries());
        List<ItemStack> parent = inputFor(event, current);
        if (parent.isEmpty() && layout.safeEntries().isEmpty()) {
            return;
        }
        Map<String, List<ItemStack>> byId = new LinkedHashMap<>();
        for (ItemStack stack : parent) {
            String id = idOf(stack);
            if (id != null) {
                byId.computeIfAbsent(id, k -> new ArrayList<>()).add(stack);
            }
        }
        Set<String> removed = layout.removedSet();
        Set<String> placed = new HashSet<>();
        List<ItemStack> ordered = new ArrayList<>(parent.size());
        Set<ItemStack> inserted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (!entry.isItem() || removed.contains(entry.item()) || !placed.add(entry.item())) {
                continue;
            }
            List<ItemStack> existing = byId.get(entry.item());
            if (existing != null) {
                ordered.addAll(existing);
                continue;
            }
            ItemStack added = stackOf(entry.item());
            if (!added.isEmpty()) {
                ordered.add(added);
                inserted.add(added);
            }
        }

        // Append items the layout leaves out
        for (Map.Entry<String, List<ItemStack>> e : byId.entrySet()) {
            if (!placed.contains(e.getKey()) && !removed.contains(e.getKey())) {
                ordered.addAll(e.getValue());
            }
        }
        for (ItemStack stack : current) {
            event.remove(stack, CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
        }
        FIRST_PASS.put(event, new FirstPass(List.copyOf(parent), identitySet(ordered)));
        for (ItemStack stack : ordered) {
            boolean added = inserted.contains(stack);
            CreativeModeTab.TabVisibility visibility = visibility(added, added && event.getSearchEntries().contains(stack));
            try {
                event.accept(stack, visibility);
                if (visibility == CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS) {
                    OriginalTabContents.addedByLayout(event, stack);
                }
            } catch (IllegalArgumentException e) {
                ReTabbed.LOGGER.debug("[CRT] could not re-add {} to {}", stack, tabId);
            }
        }
    }

    static CreativeModeTab.TabVisibility visibility(boolean inserted, boolean alreadySearchable) {
        return inserted && !alreadySearchable ? CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS
                : CreativeModeTab.TabVisibility.PARENT_TAB_ONLY;
    }

    // First pass input
    private static List<ItemStack> inputFor(BuildCreativeModeTabContentsEvent event, List<ItemStack> current) {
        FirstPass previous = FIRST_PASS.get(event);
        if (previous == null) {
            return current;
        }
        Set<ItemStack> live = identitySet(current);
        List<ItemStack> out = new ArrayList<>(previous.input().size() + current.size());
        for (ItemStack stack : previous.input()) {
            if (!previous.shown().contains(stack) || live.contains(stack)) {
                out.add(stack);
            }
        }
        for (ItemStack stack : current) {
            if (!previous.shown().contains(stack)) {
                out.add(stack);
            }
        }
        return out;
    }

    // Identity sets
    private static Set<ItemStack> identitySet(List<ItemStack> stacks) {
        Set<ItemStack> out = Collections.newSetFromMap(new IdentityHashMap<>());
        out.addAll(stacks);
        return out;
    }

    // Removals only
    private static void applyRemovals(BuildCreativeModeTabContentsEvent event, TabLayout layout) {
        Set<String> removed = layout.removedSet();
        if (removed.isEmpty()) {
            return;
        }
        for (ItemStack stack : new ArrayList<>(event.getParentEntries())) {
            String id = idOf(stack);
            if (id != null && removed.contains(id)) {
                event.remove(stack, CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
            }
        }
    }

    // Grouping items for sections
    public static List<TabLayout.Group> groupsOf(TabLayout layout, Iterable<ItemStack> realEntries,
            String ownTitle) {
        return groupsOf(layout, realEntries, ownTitle, List.of());
    }

    public static List<TabLayout.Group> groupsOf(TabLayout layout, Iterable<ItemStack> realEntries,
            String ownTitle, Iterable<ItemStack> lookupOnly) {
        Map<String, List<ItemStack>> byId = new LinkedHashMap<>();
        for (ItemStack stack : realEntries) {
            String id = idOf(stack);
            if (id != null) {
                byId.computeIfAbsent(id, k -> new ArrayList<>()).add(stack);
            }
        }
        Map<String, List<ItemStack>> borrowed = new LinkedHashMap<>();
        for (ItemStack stack : lookupOnly) {
            String id = idOf(stack);
            if (id != null && !byId.containsKey(id)) {
                borrowed.computeIfAbsent(id, k -> new ArrayList<>()).add(stack);
            }
        }
        List<TabLayout.Group> out = new ArrayList<>();
        Integer currentId = null;
        String currentSource = null;
        String currentTitle = ownTitle;
        List<ItemStack> current = new ArrayList<>();
        Set<String> dropped = layout.removedSet();
        Set<String> consumed = new HashSet<>(dropped);
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isSection()) {
                if (!current.isEmpty() || isOwnHeader(layout, currentId, currentSource)) {
                    out.add(new TabLayout.Group(currentId, currentSource, currentTitle, List.copyOf(current)));
                }
                current = new ArrayList<>();
                currentId = entry.section();
                currentSource = entry.source();
                currentTitle = entry.title() == null || entry.title().isBlank() ? "Section" : entry.title();
            } else if (entry.isItem() && !dropped.contains(entry.item())) {
                boolean firstCopy = consumed.add(entry.item());
                List<ItemStack> stacks = byId.get(entry.item());
                if (stacks == null) {
                    stacks = borrowed.get(entry.item());
                }
                if (stacks == null) {
                    ItemStack resolved = stackOf(entry.item());
                    stacks = resolved.isEmpty() ? List.of() : List.of(resolved);
                }
                current.addAll(firstCopy ? stacks : freshCopies(stacks));
            }
        }
        if (!current.isEmpty() || out.isEmpty() || isOwnHeader(layout, currentId, currentSource)) {
            out.add(new TabLayout.Group(currentId, currentSource, currentTitle, List.copyOf(current)));
        }

        // Collect items no entry claimed
        List<ItemStack> unclaimed = new ArrayList<>();
        for (Map.Entry<String, List<ItemStack>> e : byId.entrySet()) {
            if (!consumed.contains(e.getKey())) {
                unclaimed.addAll(e.getValue());
            }
        }
        return withUnclaimed(layout, out, unclaimed, ownTitle);
    }

    // Helpers
    private static List<ItemStack> freshCopies(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            out.add(stack.copy());
        }
        return out;
    }

    private static boolean isOwnHeader(TabLayout layout, Integer sectionId, String source) {
        if (sectionId == null && (source == null || source.isBlank())) {
            return false;
        }
        return layout.id().equals(layout.idForGroup(
                new TabLayout.Group(sectionId, source, "", List.of())));
    }

    private static List<TabLayout.Group> withUnclaimed(TabLayout layout, List<TabLayout.Group> groups,
            List<ItemStack> unclaimed, String ownTitle) {
        if (unclaimed.isEmpty()) {
            return groups;
        }
        ResourceLocation tabId = layout.id();
        for (int i = 0; i < groups.size(); i++) {
            TabLayout.Group group = groups.get(i);
            if (tabId.equals(layout.idForGroup(group))) {
                List<ItemStack> merged = new ArrayList<>(group.items());
                merged.addAll(unclaimed);
                groups.set(i, new TabLayout.Group(group.sectionId(), group.source(), group.title(),
                        List.copyOf(merged)));
                return groups;
            }
        }
        List<TabLayout.Group> out = new ArrayList<>(groups.size() + 1);
        out.add(new TabLayout.Group(null, null, ownTitle, List.copyOf(unclaimed)));
        out.addAll(groups);
        return out;
    }

    // Item stack lookups
    public static List<ItemStack> stacksOf(List<String> itemIds) {
        List<ItemStack> out = new ArrayList<>(itemIds.size());
        for (String id : itemIds) {
            ItemStack stack = stackOf(id);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    private static ItemStack stackOf(String itemId) {
        ResourceLocation parsed = ResourceLocation.tryParse(itemId);
        if (parsed == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(parsed);
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? null : key.toString();
    }
}
