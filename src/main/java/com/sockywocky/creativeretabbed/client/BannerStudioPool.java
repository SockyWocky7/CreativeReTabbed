package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.SectionCatalog;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

final class BannerStudioPool {

    // Construction
    private BannerStudioPool() {}

    // Label lists
    static List<String> labels(boolean onePerMod, boolean installedOnly) {
        Set<ResourceLocation> seen = new HashSet<>();
        Map<String, List<String>> byMod = new LinkedHashMap<>();
        for (SectionCatalog.Entry entry : SectionCatalog.colorables()) {
            if (entry.parent() || entry.group() == SectionCatalog.HostGroup.OTHER || (!installedOnly && entry.tabOwned())
                    || !seen.add(entry.id())) {
                continue;
            }
            byMod.computeIfAbsent(key(modNameFor(entry.id())), k -> new ArrayList<>()).add(entry.name().getString());
        }
        for (ModBannerCatalog.ModEntry mod : installedOnly ? List.<ModBannerCatalog.ModEntry>of()
                : ModBannerCatalog.entries()) {
            for (ModBannerCatalog.TabEntry tab : mod.tabs()) {
                if (seen.add(tab.id())) {
                    byMod.computeIfAbsent(key(mod.modName()), k -> new ArrayList<>()).add(tab.label());
                }
            }
        }
        List<String> out = new ArrayList<>();
        for (List<String> labels : byMod.values()) {
            if (onePerMod) {
                out.add(labels.get(0));
            } else {
                out.addAll(labels);
            }
        }
        return out;
    }

    // Helpers
    private static String key(String modName) {
        return modName.trim().toLowerCase(Locale.ROOT);
    }

    private static String modNameFor(ResourceLocation id) {
        return ModList.get().getModContainerById(id.getNamespace())
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(id.getNamespace());
    }
}
