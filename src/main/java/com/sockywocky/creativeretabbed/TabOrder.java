package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;

public final class TabOrder {

    // Constants
    public static final int PER_PAGE = 10;

    private TabOrder() {}

    static List<ResourceLocation> sections(List<ResourceLocation> ids, List<? extends String> saved,
            Function<ResourceLocation, String> nameOf) {
        List<ResourceLocation> out = new ArrayList<>(ids);
        if (saved.isEmpty() && nameOf != null) {
            out.sort(Comparator.comparing(nameOf, String.CASE_INSENSITIVE_ORDER));
        } else {
            Map<String, Integer> rank = new HashMap<>();
            for (int i = 0; i < saved.size(); i++) {
                rank.put(saved.get(i), i);
            }
            out.sort(Comparator.comparingInt(id -> rank.getOrDefault(id.toString(), Integer.MAX_VALUE)));
        }
        return out;
    }

    static List<String> mergeVisible(List<? extends String> saved, List<ResourceLocation> ids) {
        var visible = new LinkedHashSet<String>();
        ids.forEach(id -> visible.add(id.toString()));
        var next = visible.iterator();
        List<String> out = new ArrayList<>();
        for (String id : new LinkedHashSet<>(saved)) {
            out.add(visible.contains(id) ? next.next() : id);
        }
        next.forEachRemaining(out::add);
        return out;
    }

    // Ordered tab lists
    public static List<CreativeModeTab> apply(List<CreativeModeTab> registryOrder) {
        List<CreativeModeTab> out = new ArrayList<>(registryOrder.size());
        for (CreativeModeTab tab : applyWithGaps(registryOrder)) {
            if (tab != null && !GapTabs.is(tab)) {
                out.add(tab);
            }
        }
        return out;
    }

    public static List<CreativeModeTab> applyWithGaps(List<CreativeModeTab> registryOrder) {
        List<ResourceLocation> saved = Config.tabOrder();
        if (saved.isEmpty()) {
            return registryOrder;
        }
        Map<ResourceLocation, CreativeModeTab> remaining = new LinkedHashMap<>();
        for (CreativeModeTab tab : registryOrder) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id != null) {
                remaining.put(id, tab);
            }
        }
        List<CreativeModeTab> out = new ArrayList<>(registryOrder.size() + 10);
        for (ResourceLocation id : saved) {
            if (GapTabs.ID.equals(id)) {
                out.add(GapTabs.tab());
                continue;
            }
            CreativeModeTab tab = remaining.remove(id);
            if (tab != null) {
                out.add(tab);
            }
        }
        while (!out.isEmpty() && GapTabs.is(out.get(out.size() - 1)) && !remaining.isEmpty()) {
            out.remove(out.size() - 1);
        }
        out.addAll(remaining.values());
        while (!out.isEmpty() && GapTabs.is(out.get(out.size() - 1))) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    // Paging with gaps
    public static List<List<CreativeModeTab>> pagesWithGaps(List<CreativeModeTab> shown) {
        List<CreativeModeTab> slotted = applyWithGaps(shown);
        boolean gaps = false;
        for (CreativeModeTab tab : slotted) {
            if (GapTabs.is(tab)) {
                gaps = true;
                break;
            }
        }
        if (!gaps) {
            return null;
        }
        List<List<CreativeModeTab>> pages = new ArrayList<>();
        for (int i = 0; i < slotted.size(); i += PER_PAGE) {
            pages.add(new ArrayList<>(slotted.subList(i, Math.min(slotted.size(), i + PER_PAGE))));
        }
        return pages;
    }

    // Slots and padding
    public static List<CreativeModeTab> slots(List<CreativeModeTab> registryOrder) {
        List<CreativeModeTab> out = new ArrayList<>();
        for (CreativeModeTab tab : applyWithGaps(registryOrder)) {
            out.add(GapTabs.is(tab) ? null : tab);
        }
        return padded(out);
    }

    public static List<CreativeModeTab> padded(List<CreativeModeTab> slots) {
        List<CreativeModeTab> out = new ArrayList<>(slots);
        while (out.size() < PER_PAGE || out.size() % PER_PAGE != 0) {
            out.add(null);
        }
        return out;
    }

    // Saving the order
    public static List<ResourceLocation> toIds(List<CreativeModeTab> slots) {
        List<ResourceLocation> ids = new ArrayList<>(slots.size());
        for (CreativeModeTab tab : slots) {
            if (tab == null) {
                ids.add(GapTabs.ID);
                continue;
            }
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id != null) {
                ids.add(id);
            }
        }
        while (!ids.isEmpty() && GapTabs.ID.equals(ids.get(ids.size() - 1))) {
            ids.remove(ids.size() - 1);
        }
        return ids;
    }

    // Moving a tab between slots
    public static List<CreativeModeTab> move(List<CreativeModeTab> slots, int from, int to) {
        List<CreativeModeTab> out = new ArrayList<>(slots);
        if (from == to || from < 0 || to < 0 || from >= out.size() || to >= out.size()) {
            return out;
        }
        CreativeModeTab moved = out.get(from);
        out.set(from, null);
        if (out.get(to) == null) {
            out.set(to, moved);
            return out;
        }
        int hole = -1;
        for (int i = to; i < out.size(); i++) {
            if (out.get(i) == null) {
                hole = i;
                break;
            }
        }
        if (hole >= 0) {
            for (int j = hole; j > to; j--) {
                out.set(j, out.get(j - 1));
            }
            out.set(to, moved);
            return out;
        }
        for (int i = to; i >= 0; i--) {
            if (out.get(i) == null) {
                hole = i;
                break;
            }
        }
        for (int j = hole; j < to; j++) {
            out.set(j, out.get(j + 1));
        }
        out.set(to, moved);
        return out;
    }
}
