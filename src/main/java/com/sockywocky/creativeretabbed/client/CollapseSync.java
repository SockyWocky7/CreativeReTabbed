package com.sockywocky.creativeretabbed.client;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.Config;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.resources.ResourceLocation;

public final class CollapseSync {
    private static final Map<ResourceLocation, Boolean> pending = new LinkedHashMap<>();
    private static boolean prune;

    private CollapseSync() {}

    public static void changed(Section<?> section, boolean collapsed) {
        FastSectionRows.invalidate();
        recordState(section, collapsed);
    }

    static void recordState(Section<?> section, boolean collapsed) {
        if (section.id() != null && Config.spec().isLoaded() && Config.showCollapseToggle()) {
            pending.put(section.id(), collapsed);
        }
    }

    public static void restore(CrtSection section) {
        if (Config.showCollapseToggle() && (pending.containsKey(section.id())
                ? pending.get(section.id()) : Config.isSectionCollapsed(section.id()))) {
            FTSInternal.COLLAPSED.add(section);
            prune = true;
        }
    }

    public static void disconnect() {
        tick();
        FTSInternal.COLLAPSED.removeIf(s -> s instanceof CrtSection);
        FastSectionRows.invalidate();
    }

    public static void layoutChanged() {
        FastSectionRows.invalidate();
        prune = true;
    }

    public static void tick() {
        if (!pending.isEmpty()) {
            List<? extends String> old = Config.COLLAPSED_SECTIONS.get();
            Set<String> updated = new LinkedHashSet<>(old);
            pending.forEach((id, collapsed) -> {
                if (collapsed) {
                    updated.add(id.toString());
                } else {
                    updated.remove(id.toString());
                }
            });
            if (!old.equals(List.copyOf(updated))) {
                Config.COLLAPSED_SECTIONS.set(List.copyOf(updated));
                Config.save();
            }
            pending.clear();
        }
        if (prune) {
            prune = false;
            if (!FTSInternal.COLLAPSED.isEmpty()) {
                Set<Section<?>> active = new HashSet<>();
                FancyTabSections.REGISTERED_TABS.values().forEach(active::addAll);
                FTSInternal.COLLAPSED.removeIf(s -> s instanceof CrtSection && !active.contains(s));
            }
        }
    }
}
