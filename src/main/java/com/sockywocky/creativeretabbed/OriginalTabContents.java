package com.sockywocky.creativeretabbed;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class OriginalTabContents {

    // State
    private static final Map<CreativeModeTab, Set<ItemStack>> CONTENTS = new ConcurrentHashMap<>();
    private static final Map<CreativeModeTab, Additions> ADDITIONS = new ConcurrentHashMap<>();

    private record Additions(WeakReference<BuildCreativeModeTabContentsEvent> event, List<ItemStack> stacks) {}

    private OriginalTabContents() {}

    // Tracking what a layout adds
    static void beginLayout(BuildCreativeModeTabContentsEvent event) {
        Additions current = ADDITIONS.get(event.getTab());
        if (current == null || current.event().get() != event) {
            ADDITIONS.put(event.getTab(), new Additions(new WeakReference<>(event), new ArrayList<>()));
        }
    }

    static void addedByLayout(BuildCreativeModeTabContentsEvent event, ItemStack stack) {
        ADDITIONS.get(event.getTab()).stacks().add(stack);
    }

    // Recording
    public static void recordBuilt(CreativeModeTab tab) {
        if (isCustom(tab)) {
            return;
        }
        Set<ItemStack> built = ((CreativeModeTabAccessor) tab).getDisplayItemsSearchTab();
        Additions additions = ADDITIONS.get(tab);
        if (built != null) {
            CONTENTS.put(tab, without(built, additions == null ? List.of() : additions.stacks(),
                    ItemStackLinkedSet::createTypeAndComponentsSet));
        }
    }

    public static void recordSections(CreativeModeTab tab, List<Section<?>> sections) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Section<?> section : sections) {
            stacks.addAll(section.items().getStacks());
        }
        recordStacks(tab, stacks);
    }

    public static void recordStacks(CreativeModeTab tab, Collection<ItemStack> stacks) {
        Set<ItemStack> contents = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                contents.add(stack);
            }
        }
        if (!contents.isEmpty()) {
            CONTENTS.put(tab, contents);
        }
    }

    static <T> Set<T> without(Set<T> built, Collection<T> added, Supplier<Set<T>> empty) {
        if (added.isEmpty()) {
            return built;
        }
        Set<T> out = empty.get();
        out.addAll(built);
        added.forEach(out::remove);
        return out;
    }

    // Lookup
    public static boolean contains(CreativeModeTab tab, ItemStack stack, Supplier<Boolean> live) {
        Set<ItemStack> contents = CONTENTS.get(tab);
        return contents == null ? live.get() : contents.contains(stack);
    }

    public static List<CreativeModeTab> tabs(List<CreativeModeTab> shown) {
        List<CreativeModeTab> out = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (!isCustom(tab) && (shown.contains(tab) || emptiedByLayout(tab))) {
                out.add(tab);
            }
        }
        return out;
    }

    private static boolean emptiedByLayout(CreativeModeTab tab) {
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return !tab.hasAnyItems() && TabLayoutStore.hasLayout(id) && !CONTENTS.getOrDefault(tab, Set.of()).isEmpty();
    }

    private static boolean isCustom(CreativeModeTab tab) {
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return id == null || CustomTabRegistry.isCustomTab(id);
    }
}
