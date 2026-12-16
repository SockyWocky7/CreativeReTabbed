package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class HubHosts {
    // Construction
    private HubHosts() {}

    // Constants
    private static final int MAX_HOPS = 16;

    // Data types
    private record Parsed(List<? extends String> source, Map<ResourceLocation, ResourceLocation> moves) {}

    // State
    private static volatile Parsed parsed = new Parsed(null, Map.of());

    // Reading saved moves
    private static Map<ResourceLocation, ResourceLocation> moves() {
        List<? extends String> raw = Config.HUB_MOVES.get();
        Parsed current = parsed;
        if (current.source() == raw) {
            return current.moves();
        }
        Map<ResourceLocation, ResourceLocation> built = new LinkedHashMap<>();
        for (String entry : raw) {
            String[] parts = entry.split(">", 2);
            if (parts.length != 2) {
                continue;
            }
            ResourceLocation from = ResourceLocation.tryParse(parts[0].trim());
            ResourceLocation to = ResourceLocation.tryParse(parts[1].trim());
            if (from != null && to != null && !from.equals(to)) {
                built.putIfAbsent(from, to);
            }
        }
        parsed = new Parsed(raw, built);
        return built;
    }

    // Resolving moves
    public static ResourceLocation resolve(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        Map<ResourceLocation, ResourceLocation> moves = moves();
        if (moves.isEmpty()) {
            return id;
        }
        ResourceLocation current = id;
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        seen.add(id);
        for (int i = 0; i < MAX_HOPS; i++) {
            ResourceLocation next = moves.get(current);
            if (next == null || !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(next)) {
                return current;
            }
            if (!seen.add(next)) {
                return id;
            }
            current = next;
        }
        return current;
    }

    // Move queries
    public static boolean isMovedKey(ResourceLocation id) {
        return id != null && moves().containsKey(id) && !resolve(id).equals(id);
    }

    // Releasing a move
    public static void release(ResourceLocation id) {
        if (id == null || !moves().containsKey(id)) {
            return;
        }
        List<String> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ResourceLocation> e : moves().entrySet()) {
            if (!e.getKey().equals(id)) {
                out.add(e.getKey() + " > " + e.getValue());
            }
        }
        Config.applyHubMoves(out);
    }

    // Attached key and move checks
    public static boolean isAttachedKey(ResourceLocation id) {
        return isMovedKey(id) && !Config.isForceExcluded(id) && !Config.hasUserRoute(id);
    }

    public static boolean hasMoves() {
        return !moves().isEmpty();
    }

    // Hub ids and origins
    public static List<ResourceLocation> hubIdsOf(ResourceLocation host) {
        List<ResourceLocation> out = new ArrayList<>();
        if (host == null) {
            return out;
        }
        out.add(host);
        for (ResourceLocation key : moves().keySet()) {
            if (!key.equals(host) && isMovedKey(key) && host.equals(resolve(key))) {
                out.add(key);
            }
        }
        return out;
    }

    public static boolean isGroupOwnId(ResourceLocation host, ResourceLocation id) {
        return host != null && id != null && (host.equals(id) || (isMovedKey(id) && host.equals(resolve(id))));
    }

    public static ResourceLocation origin(ResourceLocation host) {
        ResourceLocation first = null;
        for (ResourceLocation key : moves().keySet()) {
            if (!isMovedKey(key) || !host.equals(resolve(key))) {
                continue;
            }
            if (isAnchor(key)) {
                return key;
            }
            if (first == null) {
                first = key;
            }
        }
        return first;
    }

    private static boolean isAnchor(ResourceLocation id) {
        return Config.isBuiltinHub(id) || Config.extraMainSections().contains(id) || AddonGroups.hubs().contains(id)
                || Config.allRouteTargetsRaw().contains(id) || AutoCombines.autoHubTabs().contains(id);
    }

    // Host eligibility
    public static boolean canHost(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null || tab.getType() != CreativeModeTab.Type.CATEGORY) {
            return false;
        }
        if (TabLayout.slotOf(id) >= 0 || id.equals(NativeRegistry.simulatedHubId()) || NativeRegistry.host(id) != null
                || NativeRegistry.captureFailed(id) || ForeignSections.hasSnapshot(id)
                || ReTabbed.isForeignFtsTab(id) || ReTabbed.buildsItsOwnContents(id)) {
            return false;
        }
        TabLayout layout = TabLayoutStore.byId(id);
        return layout == null || layout.sectionCount() == 0;
    }

    // Labels and ordering
    public static String label(ResourceLocation id) {
        String override = Config.sectionNameOverride(id);
        if (override != null && !override.isBlank()) {
            return override;
        }
        return SectionCatalog.labelFor(id, null).getString();
    }

    public static List<ResourceLocation> order(ResourceLocation host, Collection<ResourceLocation> ids,
            Function<ResourceLocation, String> nameOf) {
        List<ResourceLocation> rest = new ArrayList<>(ids.size());
        boolean hasHost = false;
        for (ResourceLocation id : ids) {
            if (id.equals(host)) {
                hasHost = true;
            } else {
                rest.add(id);
            }
        }
        if (hasHost && !Config.sectionOrderContains(host)) {
            List<ResourceLocation> out = new ArrayList<>(ids.size());
            out.add(host);
            out.addAll(Config.applyOrder(rest, nameOf));
            return out;
        }
        if (hasHost) {
            rest.add(host);
        }
        return Config.applyOrder(rest, nameOf);
    }

    // Predicted group members
    public static Map<ResourceLocation, List<ResourceLocation>> predictedMembers() {
        Map<ResourceLocation, List<ResourceLocation>> out = new LinkedHashMap<>();
        for (Map.Entry<ResourceKey<CreativeModeTab>, CreativeModeTab> e : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
            if (e.getValue().getType() != CreativeModeTab.Type.CATEGORY) {
                continue;
            }
            ResourceLocation id = e.getKey().location();
            if (!AddonDetection.isAbsorbTarget(id)) {
                continue;
            }
            ResourceLocation parent = Config.parentFor(id);
            if (parent != null && !parent.equals(id)) {
                out.computeIfAbsent(parent, k -> new ArrayList<>()).add(id);
            }
        }
        for (String entry : Config.ROUTES.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length != 2) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(parts[0].trim());
            ResourceLocation target = resolve(ResourceLocation.tryParse(parts[1].trim()));
            if (id == null || target == null || BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)
                    || Config.isForceExcluded(id)) {
                continue;
            }
            List<ResourceLocation> members = out.computeIfAbsent(target, k -> new ArrayList<>());
            if (!members.contains(id)) {
                members.add(id);
            }
        }
        return out;
    }

    // Keeping the top section as host
    public static boolean settle() {
        if (!Config.SPEC.isLoaded() || !Config.TAB_GROUPS_MIGRATED.get()
                || (AutoCombines.passPlan() == null && !AutoCombines.isPublished())) {
            return false;
        }
        boolean changed = releaseLoconautics();
        try {
            for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : predictedMembers().entrySet()) {
                ResourceLocation host = e.getKey();
                if (!canHost(host)) {
                    continue;
                }
                List<ResourceLocation> ids = new ArrayList<>(e.getValue());
                ids.add(host);
                ResourceLocation top = order(host, ids, HubHosts::label).get(0);
                if (!top.equals(host) && canHost(top)) {
                    ReTabbed.LOGGER.debug("[CRT] {} is now on top of {}'s tab, so that tab moves to it",
                            top, host);
                    move(host, top);
                    changed = true;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("could not check which tab each group lives in; leaving them where they are", e);
        }
        return changed;
    }

    private static boolean releaseLoconautics() {
        ResourceLocation tab = LoconauticsSupport.TAB;
        if (Config.isAskedForByNameRaw(tab) || hubIdsOf(tab).size() < 2) {
            return false;
        }
        ReTabbed.LOGGER.info("[CRT] moving {} back off Loconautics' tab", origin(tab));
        unwind(tab);
        return true;
    }

    // One-time migration
    public static void migrateOnce() {
        if (!Config.SPEC.isLoaded() || Config.TAB_GROUPS_MIGRATED.get()) {
            return;
        }
        List<String> order = new ArrayList<>(Config.SECTION_ORDER.get());
        boolean changed = false;
        try {
            for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : predictedMembers().entrySet()) {
                changed |= putOnTop(order, e.getKey(), e.getValue());
            }

            // Put native host sections on top
            for (NativeRegistry.NativeHost host : NativeRegistry.hosts()) {
                List<NativeRegistry.NativeSection> natives = new ArrayList<>(host.sections());
                if (natives.size() < 2) {
                    continue;
                }
                natives.sort(java.util.Comparator.comparingInt(NativeRegistry.NativeSection::priority)
                        .thenComparing(section -> section.id().toString()));
                List<ResourceLocation> siblings = new ArrayList<>();
                for (NativeRegistry.NativeSection section : natives.subList(1, natives.size())) {
                    siblings.add(section.id());
                }
                changed |= putOnTop(order, natives.get(0).id(), siblings);
            }
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("could not check the saved section order for tab groups; leaving it as it is", e);
            return;
        }
        List<String> finalOrder = order;
        boolean write = changed;
        Config.batch(() -> {
            if (write) {
                Config.SECTION_ORDER.set(finalOrder);
            }
            Config.TAB_GROUPS_MIGRATED.set(true);
            Config.save();
        });
        if (changed) {
            ReTabbed.LOGGER.info("[CRT] moved each tab's own section back on top of its saved order, "
                    + "so no tab changes name after the update");
        }
    }

    // Order helper
    private static boolean putOnTop(List<String> order, ResourceLocation top, List<ResourceLocation> others) {
        int first = Integer.MAX_VALUE;
        for (ResourceLocation other : others) {
            int at = order.indexOf(other.toString());
            if (at >= 0 && at < first) {
                first = at;
            }
        }
        String id = top.toString();
        int topAt = order.indexOf(id);
        if (first == Integer.MAX_VALUE || (topAt >= 0 && topAt < first)) {
            return false;
        }
        if (topAt >= 0) {
            order.remove(topAt);
        }
        order.add(first, id);
        return true;
    }

    // Choosing and changing hosts
    public static ResourceLocation nextHost(ResourceLocation host) {
        List<ResourceLocation> ids = new ArrayList<>(predictedMembers().getOrDefault(host, List.of()));
        ids.add(host);
        for (ResourceLocation id : order(host, ids, HubHosts::label)) {
            if (!id.equals(host) && canHost(id)) {
                return id;
            }
        }
        return null;
    }

    public static void move(ResourceLocation from, ResourceLocation to) {
        if (from == null || to == null || from.equals(to)) {
            return;
        }
        Config.batch(() -> {
            List<String> out = new ArrayList<>();
            for (Map.Entry<ResourceLocation, ResourceLocation> e : moves().entrySet()) {
                ResourceLocation key = e.getKey();
                ResourceLocation target = resolve(key);
                if (key.equals(to) || key.equals(from) || key.equals(target)) {
                    continue;
                }
                if (target.equals(from)) {
                    target = to;
                }
                if (!key.equals(target)) {
                    out.add(key + " > " + target);
                }
            }
            out.add(from + " > " + to);
            Config.applyHubMoves(out);
            transferState(from, to);
        });
    }

    // Unwinding moves
    public static List<ResourceLocation> unwind(ResourceLocation host) {
        List<ResourceLocation> ids = hubIdsOf(host);
        if (ids.size() < 2) {
            return ids;
        }
        ResourceLocation origin = isAnchor(host) ? null : origin(host);
        Config.batch(() -> {
            if (origin != null) {
                transferState(host, origin);
            }
            List<String> out = new ArrayList<>();
            for (Map.Entry<ResourceLocation, ResourceLocation> e : moves().entrySet()) {
                if (!ids.contains(e.getKey())) {
                    out.add(e.getKey() + " > " + e.getValue());
                }
            }
            Config.applyHubMoves(out);
        });
        return ids;
    }

    // Carrying state to a new host
    private static void transferState(ResourceLocation from, ResourceLocation to) {
        Integer highlight = Config.highlightColorFor(from);
        if (highlight != null) {
            Config.setHighlightColor(to, highlight);
            Config.clearHighlightColor(from);
        }
        TabLayout fromLayout = TabLayoutStore.byId(from);
        if (fromLayout != null && !fromLayout.isCustom() && fromLayout.nameOverride() != null) {
            TabLayout toLayout = TabLayoutStore.byId(to);
            if (toLayout == null) {
                toLayout = TabLayout.empty(to, null, null);
            }
            TabLayoutStore.put(toLayout.withName(fromLayout.nameOverride()));
            TabLayout cleared = fromLayout.withName(null);
            if (cleared.isEmptyOverride()) {
                TabLayoutStore.delete(from);
            } else {
                TabLayoutStore.put(cleared);
            }
        }
        List<ResourceLocation> order = new ArrayList<>(Config.tabOrder());
        if (!order.contains(from)) {
            Set<ResourceLocation> known = new LinkedHashSet<>(order);
            for (CreativeModeTab tab : CreativeModeTabRegistry.getSortedCreativeModeTabs()) {
                ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                if (id != null && known.add(id)) {
                    order.add(id);
                }
            }
        }
        if (order.contains(from)) {
            order.remove(to);
            order.add(order.indexOf(from), to);
            Config.setTabOrder(order);
        }
    }

    // Config snapshots
    public static Snapshot snapshot(Collection<ResourceLocation> layoutIds) {
        return new Snapshot(layoutIds);
    }

    public static final class Snapshot {
        private static final List<ModConfigSpec.ConfigValue<List<? extends String>>> LISTS = List.of(
                Config.ROUTES, Config.FORCE_EXCLUDE, Config.FORCE_INCLUDE, Config.EXTRA_MAIN_SECTIONS,
                Config.HUB_MOVES, Config.HIGHLIGHT_COLORS, Config.TAB_ORDER, Config.SECTION_ORDER, Config.HUBS_OFF,
                Config.HUBS_ON);

        private final Map<ModConfigSpec.ConfigValue<List<? extends String>>, List<String>> lists =
                new LinkedHashMap<>();
        private final Map<ResourceLocation, TabLayout> layouts = new LinkedHashMap<>();

        private Snapshot(Collection<ResourceLocation> layoutIds) {
            for (ModConfigSpec.ConfigValue<List<? extends String>> value : LISTS) {
                lists.put(value, new ArrayList<>(value.get()));
            }
            Set<ResourceLocation> ids = new LinkedHashSet<>(layoutIds);
            for (ResourceLocation id : ids) {
                layouts.put(id, TabLayoutStore.byId(id));
            }
        }

        public void restore() {
            Config.batch(() -> {
                for (Map.Entry<ModConfigSpec.ConfigValue<List<? extends String>>, List<String>> e : lists.entrySet()) {
                    e.getKey().set(e.getValue());
                }
                Config.save();
            });
            for (Map.Entry<ResourceLocation, TabLayout> e : layouts.entrySet()) {
                if (e.getValue() == null) {
                    TabLayoutStore.delete(e.getKey());
                } else {
                    TabLayoutStore.put(e.getValue());
                }
            }
        }
    }
}
