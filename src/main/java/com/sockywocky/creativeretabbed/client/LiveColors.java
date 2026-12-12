package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class LiveColors {
    // Construction
    private LiveColors() {}

    // Setters
    public static void apply(ResourceLocation id, ColorSpec spec) {
        replace(id, s -> s.withBanner(spec));
    }

    public static void applyTexture(ResourceLocation id, ResourceLocation texture) {
        replace(id, s -> s.withTexture(texture));
    }

    public static void applyTextColor(ResourceLocation id, ColorSpec spec) {
        replace(id, s -> s.withTextColor(spec));
    }

    public static void applyTitle(ResourceLocation id, Component title) {
        replace(id, s -> s.withTitle(title));
    }

    // Ordering
    public static void applyOrder(ResourceLocation parent, List<ResourceLocation> orderedAddonIds) {
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
        if (sections == null || sections.isEmpty()) {
            return;
        }
        Set<ResourceLocation> movable = new LinkedHashSet<>(orderedAddonIds);
        List<Integer> slots = new ArrayList<>();
        Map<ResourceLocation, Section<?>> byId = new LinkedHashMap<>();
        for (int i = 0; i < sections.size(); i++) {
            Section<?> section = sections.get(i);
            if (movable.contains(section.id())) {
                slots.add(i);
                byId.put(section.id(), section);
            }
        }
        if (slots.isEmpty()) {
            return;
        }
        List<Section<?>> ordered = new ArrayList<>(slots.size());
        for (ResourceLocation id : orderedAddonIds) {
            Section<?> section = byId.remove(id);
            if (section != null) {
                ordered.add(section);
            }
        }
        ordered.addAll(byId.values());
        List<Section<?>> rebuilt = new ArrayList<>(sections);
        for (int i = 0; i < slots.size(); i++) {
            rebuilt.set(slots.get(i), ordered.get(i));
        }
        FancyTabSections.REGISTERED_TABS.put(parent, rebuilt);
        CollapseSync.layoutChanged();
        ForeignSections.invalidate();
    }

    // Lookup
    public static ResourceLocation findParent(ResourceLocation id) {
        for (Map.Entry<ResourceLocation, List<Section<?>>> entry : FancyTabSections.REGISTERED_TABS.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            for (Section<?> section : entry.getValue()) {
                if (section.id().equals(id)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    // Removal
    public static Section<?> remove(ResourceLocation id) {
        Section<?> first = null;
        for (ResourceLocation parent : new ArrayList<>(FancyTabSections.REGISTERED_TABS.keySet())) {
            List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
            if (sections == null) {
                continue;
            }
            List<Section<?>> rebuilt = new ArrayList<>(sections.size());
            for (Section<?> section : sections) {
                if (section.id().equals(id)) {
                    if (first == null) {
                        first = section;
                    }
                } else {
                    rebuilt.add(section);
                }
            }
            if (rebuilt.isEmpty()) {
                FancyTabSections.REGISTERED_TABS.remove(parent);
            } else if (rebuilt.size() != sections.size()) {
                FancyTabSections.REGISTERED_TABS.put(parent, rebuilt);
            }
        }
        if (first != null) {
            CollapseSync.layoutChanged();
            ForeignSections.invalidate();
        }
        return first;
    }

    // Moving
    public static void moveToParent(ResourceLocation id, ResourceLocation newParent) {
        Section<?> section = ReTabbed.toCrtSection(remove(id));
        if (section != null && !section.items().getStacks().isEmpty()) {
            FancyTabSections.addSection(newParent, section);
            CollapseSync.layoutChanged();
            ForeignSections.invalidate();
        }
    }

    // Helpers
    private static void replace(ResourceLocation id, UnaryOperator<CrtSection> rebuild) {
        for (ResourceLocation parent : new ArrayList<>(FancyTabSections.REGISTERED_TABS.keySet())) {
            List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
            if (sections == null) {
                continue;
            }
            boolean changed = false;
            List<Section<?>> rebuilt = new ArrayList<>(sections.size());
            for (Section<?> section : sections) {
                if (section.id().equals(id) && section instanceof CrtSection crt) {
                    CrtSection replacement = rebuild.apply(crt);
                    CollapseSync.restore(replacement);
                    rebuilt.add(replacement);
                    changed = true;
                } else {
                    rebuilt.add(section);
                }
            }
            if (changed) {
                FancyTabSections.REGISTERED_TABS.put(parent, rebuilt);
                CollapseSync.layoutChanged();
                ForeignSections.invalidate();
            }
        }
    }
}

