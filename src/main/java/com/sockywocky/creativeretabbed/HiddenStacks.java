package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class HiddenStacks {
    // State
    private static final Set<String> LOGGED = new HashSet<>();

    private HiddenStacks() {}

    // Pruning sections
    public static void pruneSections(CreativeModeTab tab) {
        List<Section<?>> sections = FancyTabSections.getSections(tab);
        if (sections.isEmpty()) {
            return;
        }
        List<ItemStack> all = new ArrayList<>();
        for (Section<?> section : sections) {
            for (ItemStack stack : section.items().getStacks()) {
                if (stack != null && !stack.isEmpty()) {
                    all.add(stack);
                }
            }
        }
        if (all.isEmpty()) {
            return;
        }
        Collection<ItemStack> shown = shownBy(tab, all);
        if (shown == null || shown == all || shown.size() >= all.size()) {
            return;
        }
        Set<ItemStack> hidden = hiddenOf(all, shown);
        if (hidden.isEmpty()) {
            return;
        }
        List<ResourceLocation> dropped = new ArrayList<>();
        for (Section<?> section : sections) {
            List<ItemStack> stacks = section.items().getStacks();
            List<Integer> removed = new ArrayList<>();
            for (int i = 0; i < stacks.size(); i++) {
                ItemStack stack = stacks.get(i);
                if (stack != null && !stack.isEmpty() && hidden.contains(stack)) {
                    removed.add(i);
                }
            }
            if (removed.isEmpty()) {
                continue;
            }
            stacks.removeIf(stack -> stack != null && !stack.isEmpty() && hidden.contains(stack));
            int sourced = 0;
            for (Object entry : section.items().conglomerate) {
                if (entry instanceof ItemStack stack && hidden.contains(stack)) {
                    sourced++;
                }
            }
            if (sourced == removed.size()) {
                section.items().conglomerate.removeIf(entry -> entry instanceof ItemStack stack
                        && hidden.contains(stack));
            }
            if (stacks.isEmpty()) {
                dropped.add(section.id());
            }
        }
        if (!dropped.isEmpty()) {
            sections.removeIf(section -> dropped.contains(section.id()) && section.items().getStacks().isEmpty());
        }
        note(tab, hidden, dropped);
    }

    // Finding hidden stacks
    private static Collection<ItemStack> shownBy(CreativeModeTab tab, List<ItemStack> candidates) {
        CreativeModeTabAccessor accessor = (CreativeModeTabAccessor) tab;
        Collection<ItemStack> saved = accessor.creativeretabbed$rawDisplayItems();
        accessor.creativeretabbed$setRawDisplayItems(candidates);
        try {
            return tab.getDisplayItems();
        } catch (Throwable t) {
            GuardLog.report("another mod's creative tab item filter threw while CRT checked what it hides", t);
            return null;
        } finally {
            accessor.creativeretabbed$setRawDisplayItems(saved);
        }
    }

    private static Set<ItemStack> hiddenOf(List<ItemStack> all, Collection<ItemStack> shown) {
        Set<ItemStack> visible = Collections.newSetFromMap(new IdentityHashMap<>());
        visible.addAll(shown);
        int matched = 0;
        for (ItemStack stack : all) {
            if (visible.contains(stack)) {
                matched++;
            }
        }
        Set<ItemStack> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
        if (matched == shown.size()) {
            for (ItemStack stack : all) {
                if (!visible.contains(stack)) {
                    hidden.add(stack);
                }
            }
            return hidden;
        }
        Map<StackKey, Integer> remaining = new HashMap<>();
        for (ItemStack stack : shown) {
            if (stack != null && !stack.isEmpty()) {
                remaining.merge(StackKey.of(stack), 1, Integer::sum);
            }
        }
        for (ItemStack stack : all) {
            StackKey key = StackKey.of(stack);
            int left = remaining.getOrDefault(key, 0);
            if (left > 0) {
                remaining.put(key, left - 1);
            } else {
                hidden.add(stack);
            }
        }
        return hidden;
    }

    // Logging
    private static void note(CreativeModeTab tab, Set<ItemStack> hidden, List<ResourceLocation> dropped) {
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (!LOGGED.add(id + "|" + hidden.size() + "|" + dropped.size())) {
            return;
        }
        List<String> examples = new ArrayList<>();
        for (ItemStack stack : hidden) {
            if (examples.size() >= 6) {
                break;
            }
            examples.add(String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem())));
        }
        ReTabbed.LOGGER.debug("[CRT] another mod hides {} item(s) of {} from the creative screen; left "
                + "them out of its sections so banner rows stay aligned (e.g. {}){}", hidden.size(), id, examples,
                dropped.isEmpty() ? "" : "; sections with nothing left were dropped: " + dropped);
    }
}
