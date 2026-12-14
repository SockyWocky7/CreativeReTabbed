package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.client.CrtSection;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabDisplayNameAccessor;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

public final class SectionCatalog {
    private SectionCatalog() {}

    // Data types
    public enum HostGroup { CREATE, OTHER }

    public record Entry(ResourceLocation id, Component name, boolean parent, boolean tabOwned, HostGroup group) {
        public Entry(ResourceLocation id, Component name, boolean parent) {
            this(id, name, parent, false, HostGroup.CREATE);
        }

        public Entry withName(Component newName) {
            return new Entry(id, newName, parent, tabOwned, group);
        }
    }

    // Known hubs
    public static Set<ResourceLocation> knownHubs() {
        Set<ResourceLocation> raw = new HashSet<>();
        raw.add(ReTabbed.CREATE_BASE);
        raw.addAll(ReTabbed.MANAGED_PARENTS);
        raw.addAll(Config.allRouteTargets());
        raw.addAll(Config.extraMainSections());
        raw.addAll(AddonGroups.hubs());
        ResourceLocation simulatedHub = NativeRegistry.simulatedHubId();
        if (simulatedHub != null) {
            raw.add(simulatedHub);
        }
        Set<ResourceLocation> hubs = new HashSet<>();
        for (ResourceLocation id : raw) {
            hubs.add(HubHosts.resolve(id));
        }
        hubs.removeIf(Config::isForceExcluded);
        hubs.removeIf(AddonDetection::foldsOnRequest);
        hubs.removeIf(NativeRegistry::captureFailed);
        hubs.removeIf(id -> !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id));
        return hubs;
    }

    // Building the catalog entries
    public static List<Entry> colorables() {
        Map<ResourceLocation, Component> names = new HashMap<>();
        Map<ResourceLocation, List<ResourceLocation>> addonsByParent = new LinkedHashMap<>();
        Set<ResourceLocation> hubCandidates = knownHubs();
        for (ResourceLocation parent : hubCandidates) {
            addonsByParent.putIfAbsent(parent, new ArrayList<>());
        }

        for (Map.Entry<ResourceKey<CreativeModeTab>, CreativeModeTab> e : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
            ResourceLocation id = e.getKey().location();
            String nameOverride = Config.sectionNameOverride(id);
            names.put(id, nameOverride != null && !nameOverride.isBlank()
                    ? Component.literal(nameOverride) : ReTabbed.baseTitle(e.getValue(), id));
            if (AddonDetection.isOffered(id)) {
                ResourceLocation parent = Config.parentFor(id);
                if (parent != null && !parent.equals(id)) {
                    addonsByParent.computeIfAbsent(parent, k -> new ArrayList<>()).add(id);
                }
            }
        }

        Set<ResourceLocation> managed = addonsByParent.keySet();

        // Add Create-hosted sections
        List<Entry> out = new ArrayList<>();
        for (ResourceLocation parent : orderedParents(managed)) {
            out.add(new Entry(parent, tabName(parent), true, false, HostGroup.CREATE));
            for (Row row : sectionOrder(parent, addonsByParent.getOrDefault(parent, List.of()), names)) {
                out.add(new Entry(row.id(), row.name(), false, row.tabOwned(), HostGroup.CREATE));
            }
        }

        // Add sections from other hosts
        for (ResourceLocation host : ForeignSections.foreignHosts()) {
            if (managed.contains(host)) {
                continue;
            }
            out.add(new Entry(host, hubName(host), true, false, HostGroup.OTHER));
            for (Section<?> section : ForeignSections.sectionsOf(host)) {
                if (section.id() == null || section.id().equals(host)) {
                    continue;
                }
                String override = Config.sectionNameOverride(section.id());
                Component name = override != null && !override.isBlank() ? Component.literal(override)
                        : labelFor(section.id(), CrtSection.titleOf(section));
                out.add(new Entry(section.id(), name, false, false, HostGroup.OTHER));
            }
        }
        return out;
    }

    // Row type
    private record Row(ResourceLocation id, Component name, boolean tabOwned) {}

    // Ordering parents and sections
    private static List<ResourceLocation> orderedParents(Set<ResourceLocation> managed) {
        List<ResourceLocation> order = new ArrayList<>();
        for (CreativeModeTab tab : TabOrder.apply(CreativeModeTabRegistry.getSortedCreativeModeTabs())) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id != null && managed.contains(id) && !order.contains(id)) {
                order.add(id);
            }
        }
        for (ResourceLocation id : managed) {
            if (!order.contains(id)) {
                order.add(id);
            }
        }
        return order;
    }

    private static List<Row> sectionOrder(ResourceLocation parent, List<ResourceLocation> predictedAddons,
            Map<ResourceLocation, Component> names) {
        List<Section<?>> live = FancyTabSections.REGISTERED_TABS.get(parent);
        if (live != null && !live.isEmpty()) {
            List<Row> rows = new ArrayList<>(live.size());
            for (Section<?> section : live) {
                ResourceLocation id = section.id();
                rows.add(new Row(id, id.equals(parent) ? hubName(parent) : nameOf(id, section, names),
                        TabLayout.ownerOfSectionId(id) != null));
            }
            return rows;
        }
        List<ResourceLocation> ids = new ArrayList<>(predictedAddons);
        if (hasOwnSection(parent)) {
            ids.add(parent);
        }
        List<Row> rows = new ArrayList<>(ids.size());
        for (ResourceLocation id : HubHosts.order(parent, ids,
                id -> names.getOrDefault(id, Component.literal(id.toString())).getString())) {
            rows.add(new Row(id, id.equals(parent) ? hubName(parent) : nameOf(id, null, names), false));
        }
        return rows;
    }

    // Hub and tab names
    private static boolean hasOwnSection(ResourceLocation parent) {
        return BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(parent) && NativeRegistry.host(parent) == null
                && TabLayout.slotOf(parent) < 0 && !ForeignSections.hasSnapshot(parent);
    }

    public static Component tabName(ResourceLocation parent) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
        return tab != null ? tab.getDisplayName() : hubName(parent);
    }

    private static Component hubName(ResourceLocation parent) {
        String override = Config.sectionNameOverride(parent);
        return labelFor(parent, override == null ? null : Component.literal(override));
    }

    public static Component labelFor(ResourceLocation id, Component candidate) {
        if (candidate != null && !candidate.getString().isBlank()) {
            return candidate;
        }
        if (id == null) {
            return Component.empty();
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab instanceof CreativeModeTabDisplayNameAccessor accessor) {
            Component raw = accessor.creativeretabbed$rawDisplayName();
            if (raw != null && !raw.getString().isBlank()) {
                return raw;
            }
        }
        String modName = ModList.get().getModContainerById(id.getNamespace())
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(null);
        if (modName != null && !modName.isBlank()) {
            return Component.literal(modName);
        }
        return Component.literal(id.toString());
    }

    // Section name lookup
    private static Component nameOf(ResourceLocation id, Section<?> section, Map<ResourceLocation, Component> names) {
        if (section != null && (TabLayout.ownerOfSectionId(id) != null
                || !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id))) {
            return labelFor(id, CrtSection.titleOf(section));
        }
        Component registered = names.get(id);
        if (registered != null && !registered.getString().isBlank()) {
            return registered;
        }
        String override = Config.sectionNameOverride(id);
        return labelFor(id, override == null ? null : Component.literal(override));
    }
}

