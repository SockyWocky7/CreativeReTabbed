package com.sockywocky.creativeretabbed.client.nativesections;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.ModernFixCompat;
import com.sockywocky.creativeretabbed.NativeHostHooks;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.ShippedBanners;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.GapRowParser;
import com.sockywocky.creativeretabbed.nativesections.SectionMatcher;
import com.sockywocky.creativeretabbed.nativesections.SyntheticSectionId;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;

public final class NativeRegistry {

    // Constants
    private static final int COLUMNS = 9;

    // Types
    public enum HostKind { SIMULATED_HUB, SELF_BUILT, FOREIGN }

    public record NativeSection(ResourceLocation id, int priority, List<ItemStack> items) {}

    public record NativeHost(ResourceLocation tabId, HostKind kind, List<NativeSection> sections) {}

    // State
    private static volatile Set<ResourceLocation> rowSprites = Set.of();
    private static volatile Map<ResourceLocation, DeclaredLook> rowLooks = Map.of();
    private static volatile List<NativeHost> hosts = List.of();
    private static volatile Map<ResourceLocation, List<ItemStack>> searchOnly = Map.of();
    private static volatile Set<ResourceLocation> sectionIds = Set.of();
    private static volatile Set<ResourceLocation> failed = Set.of();
    private static final Map<ResourceLocation, Optional<DeclaredLook>> LOOKS = new ConcurrentHashMap<>();

    // Construction
    private NativeRegistry() {}

    // Refreshing
    public static void refresh(CreativeModeTab.ItemDisplayParameters params) {
        Map<ResourceLocation, DeclaredLook> looks = new LinkedHashMap<>();
        List<NativeHost> found = new ArrayList<>();
        Map<ResourceLocation, List<ItemStack>> foundSearchOnly = new LinkedHashMap<>();
        Set<ResourceLocation> claimed = new HashSet<>();
        Set<ResourceLocation> failedNow = new HashSet<>();
        if (SimulatedSupport.isLoaded()) {
            try {
                NativeHost hub = captureSimulatedHub(foundSearchOnly);
                if (hub != null && hub.sections().isEmpty()) {
                    failedNow.add(hub.tabId());
                    foundSearchOnly.remove(hub.tabId());
                    GuardLog.report("native-empty|" + hub.tabId(), "Simulated's own creative tab " + hub.tabId()
                            + " reported no sections; leaving it as Simulated draws it this time");
                } else if (hub != null) {
                    found.add(hub);
                    hub.sections().forEach(s -> claimed.add(s.id()));
                }
            } catch (Throwable t) {
                GuardLog.report("reading Simulated's own creative tab sections failed; leaving that tab as Simulated "
                        + "draws it", t);
                ResourceLocation failedHub = simulatedHubId();
                if (failedHub != null) {
                    failedNow.add(failedHub);
                }
            }
        }
        ResourceLocation hubId = simulatedHubId();
        for (ResourceLocation tabId : ReTabbed.selfBuiltHubs()) {
            if (tabId.equals(hubId)) {
                continue;
            }
            try {
                NativeHost host = captureSelfBuilt(tabId, params, claimed, foundSearchOnly, looks);
                if (host == null) {
                    continue;
                }
                if (host.sections().isEmpty() || NativeHostHooks.buildFailed(tabId)) {
                    failedNow.add(tabId);
                    foundSearchOnly.remove(tabId);
                    GuardLog.report("native-empty|" + tabId, tabId + " could not build its own contents this time; "
                            + "leaving it as it is instead of taking it over");
                    continue;
                }
                found.add(host);
                host.sections().forEach(s -> claimed.add(s.id()));
            } catch (Throwable t) {
                GuardLog.report("reading the sections " + tabId + " builds for itself failed; leaving it as it is", t);
                failedNow.add(tabId);
                foundSearchOnly.remove(tabId);
            }
        }
        for (ResourceLocation tabId : ReTabbed.MANAGED_PARENTS) {
            if (failedNow.contains(tabId) || !ForeignSections.hasSnapshot(tabId)
                    || found.stream().anyMatch(host -> host.tabId().equals(tabId))) {
                continue;
            }
            NativeHost host = foreignHost(tabId);
            if (host != null) {
                found.add(host);
            }
        }
        Set<ResourceLocation> ids = new HashSet<>();
        for (NativeHost host : found) {
            for (NativeSection section : host.sections()) {
                ids.add(section.id());
            }
            ReTabbed.LOGGER.debug("[CRT] native host {} ({}) sections={}", host.tabId(), host.kind(),
                    host.sections().stream().map(s -> s.id() + "x" + s.items().size()).toList());
        }
        looks.keySet().retainAll(ids);
        rowLooks = Map.copyOf(looks);
        rowSprites = looks.values().stream().map(look -> BannerTextures.nativeSpriteOf(look.bannerRef()))
                .filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        hosts = List.copyOf(found);
        searchOnly = Map.copyOf(foundSearchOnly);
        sectionIds = Set.copyOf(ids);
        failed = Set.copyOf(failedNow);
        LOOKS.clear();
    }

    // Adding and dropping foreign hosts
    public static NativeHost adoptForeign(ResourceLocation tabId) {
        NativeHost existing = host(tabId);
        if (existing != null) {
            return existing;
        }
        NativeHost host = foreignHost(tabId);
        if (host == null) {
            return null;
        }
        List<NativeHost> updated = new ArrayList<>(hosts);
        updated.add(host);
        Set<ResourceLocation> ids = new HashSet<>(sectionIds);
        host.sections().forEach(section -> ids.add(section.id()));
        hosts = List.copyOf(updated);
        sectionIds = Set.copyOf(ids);
        LOOKS.clear();
        return host;
    }

    public static void dropForeign(ResourceLocation tabId) {
        NativeHost host = host(tabId);
        if (host == null || host.kind() != HostKind.FOREIGN) {
            return;
        }
        List<NativeHost> updated = new ArrayList<>(hosts);
        updated.remove(host);
        Set<ResourceLocation> ids = new HashSet<>();
        for (NativeHost kept : updated) {
            kept.sections().forEach(section -> ids.add(section.id()));
        }
        hosts = List.copyOf(updated);
        sectionIds = Set.copyOf(ids);
        LOOKS.clear();
    }

    private static NativeHost foreignHost(ResourceLocation tabId) {
        List<Section<?>> snapshot = ForeignSections.snapshot(tabId);
        if (snapshot == null) {
            return null;
        }
        List<NativeSection> sections = new ArrayList<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (int i = 0; i < snapshot.size(); i++) {
            Section<?> section = snapshot.get(i);
            List<ItemStack> items = ForeignSections.stacksOf(section);
            if (items.isEmpty() || !seen.add(section.id())) {
                continue;
            }
            sections.add(new NativeSection(section.id(), i, List.copyOf(items)));
        }
        return sections.isEmpty() ? null : new NativeHost(tabId, HostKind.FOREIGN, List.copyOf(sections));
    }

    // Section and host lookup
    public static NativeSection section(ResourceLocation sectionId) {
        if (sectionId == null || !sectionIds.contains(sectionId)) {
            return null;
        }
        for (NativeHost host : hosts) {
            for (NativeSection section : host.sections()) {
                if (section.id().equals(sectionId)) {
                    return section;
                }
            }
        }
        return null;
    }

    public static ResourceLocation hostOf(ResourceLocation sectionId) {
        if (sectionId == null || !sectionIds.contains(sectionId)) {
            return null;
        }
        for (NativeHost host : hosts) {
            for (NativeSection section : host.sections()) {
                if (section.id().equals(sectionId)) {
                    return host.tabId();
                }
            }
        }
        return null;
    }

    public static List<ItemStack> itemsOf(ResourceLocation sectionId) {
        NativeSection section = section(sectionId);
        return section == null ? List.of() : section.items();
    }

    // Capture failures
    public static void clearFailures() {
        failed = Set.of();
    }

    public static boolean captureFailed(ResourceLocation tabId) {
        return tabId != null && failed.contains(tabId);
    }

    public static Set<ResourceLocation> failedHosts() {
        return failed;
    }

    // Cached looks
    public static void invalidateLooks() {
        LOOKS.clear();
    }

    // Host queries
    public static List<NativeHost> hosts() {
        return hosts;
    }

    public static NativeHost host(ResourceLocation tabId) {
        for (NativeHost host : hosts) {
            if (host.tabId().equals(tabId)) {
                return host;
            }
        }
        return null;
    }

    public static boolean isConvertedHost(ResourceLocation tabId) {
        return tabId != null && host(tabId) != null && FancyTabSections.REGISTERED_TABS.containsKey(tabId);
    }

    public static boolean isBareForeignHost(ResourceLocation tabId) {
        NativeHost host = tabId == null ? null : host(tabId);
        return host != null && host.kind() == HostKind.FOREIGN && !FancyTabSections.REGISTERED_TABS.containsKey(tabId);
    }

    // Simulated hub
    public static ResourceLocation simulatedHubId() {
        if (!SimulatedSupport.isLoaded()) {
            return null;
        }
        try {
            return SimulatedSource.hubTabId();
        } catch (Throwable t) {
            GuardLog.report("could not read Simulated's own creative tab", t);
            return null;
        }
    }

    // Section queries
    public static boolean isHostWithoutOwnSection(ResourceLocation tabId) {
        NativeHost host = tabId == null ? null : host(tabId);
        return host != null && host.sections().stream().noneMatch(section -> section.id().equals(tabId));
    }

    public static boolean isNativeSection(ResourceLocation sectionId) {
        return sectionId != null && sectionIds.contains(sectionId);
    }

    // Search-only items
    public static List<ItemStack> searchOnly(ResourceLocation tabId) {
        List<ItemStack> captured = searchOnly.getOrDefault(tabId, List.of());
        NativeHost host = tabId == null ? null : host(tabId);
        if (host == null) {
            return captured;
        }
        List<ItemStack> out = null;
        for (NativeSection section : host.sections()) {
            if (Config.isForceExcluded(section.id())) {
                if (out == null) {
                    out = new ArrayList<>(captured);
                }
                out.addAll(section.items());
            }
        }
        return out == null ? captured : out;
    }

    // Looks
    public static DeclaredLook lookFor(ResourceLocation sectionId) {
        if (sectionId == null) {
            return null;
        }
        return LOOKS.computeIfAbsent(sectionId, id ->
                Optional.ofNullable(BannerTextures.withDetectedTitle(resolveLook(id)))).orElse(null);
    }

    private static DeclaredLook resolveLook(ResourceLocation id) {
        DeclaredLook captured = rowLooks.get(id);
        if (captured != null) {
            return captured;
        }
        boolean simulated = SimulatedSupport.isLoaded();
        if (simulated) {
            SimulatedSource.Declared declared = SimulatedSource.declared(id);
            if (declared != null) {
                return NativeLooks.of(declared);
            }
        }
        DeclaredLook foreign = foreignLook(id);
        if (foreign != null) {
            return foreign;
        }
        boolean tab = BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id);
        if (simulated && (tab || sectionIds.contains(id))) {
            SimulatedSource.Declared house = houseStyle(id.getNamespace());
            if (house != null) {
                return NativeLooks.untitled(NativeLooks.of(house));
            }
        }
        if (tab) {
            String shipped = ShippedBanners.shippedLookRef(id);
            if (shipped != null) {
                return NativeLooks.ofShipped(shipped);
            }
        }
        return null;
    }

    // Banner gallery and hover
    public static List<String> galleryRefs() {
        Set<String> refs = new java.util.LinkedHashSet<>();
        for (DeclaredLook look : rowLooks.values()) {
            if (BannerTextures.isNativeRef(look.bannerRef()) && BannerTextures.resolve(look.bannerRef()) != null) {
                refs.add(look.bannerRef());
            }
        }
        if (!SimulatedSupport.isLoaded()) {
            return List.copyOf(refs);
        }
        try {
            for (SimulatedSource.Declared declared : SimulatedSource.declared()) {
                if (declared.sprite() == null) {
                    continue;
                }
                String ref = BannerTextures.nativeRef(declared.sprite());
                if (!refs.contains(ref) && BannerTextures.resolve(ref) != null) {
                    refs.add(ref);
                }
            }
        } catch (Throwable t) {
            GuardLog.report("listing the banner sprites other mods draw failed", t);
        }
        return List.copyOf(refs);
    }

    public static boolean usesConvertedTexture(ResourceLocation sprite) {
        return rowSprites.contains(sprite);
    }

    public static boolean hoverOnlyFor(ResourceLocation sectionId, ResourceLocation sprite) {
        String ref = BannerTextures.nativeRef(sprite);
        DeclaredLook own = lookFor(sectionId);
        if (own != null && own.hoverOnly() != null && ref.equals(own.bannerRef())) {
            return own.hoverOnly();
        }
        if (SimulatedSupport.isLoaded()) {
            for (SimulatedSource.Declared declared : SimulatedSource.declared()) {
                if (sprite.equals(declared.sprite())) {
                    return declared.hoverOnly();
                }
            }
        }
        return own == null || own.hoverOnly() == null || own.hoverOnly();
    }

    // Look helpers
    private static DeclaredLook foreignLook(ResourceLocation id) {
        net.mcexpanded.fancytabsections.Section.Section<?> section = ForeignSections.find(id);
        return section == null ? null : ForeignSections.lookOf(section);
    }

    private static SimulatedSource.Declared houseStyle(String namespace) {
        SimulatedSource.Declared best = null;
        for (SimulatedSource.Declared declared : SimulatedSource.declared()) {
            if (declared.id().getNamespace().equals(namespace)
                    && (best == null || declared.priority() < best.priority())) {
                best = declared;
            }
        }
        return best;
    }

    // Capturing hosts
    private static NativeHost captureSimulatedHub(Map<ResourceLocation, List<ItemStack>> searchOnlyOut) {
        ResourceLocation hubId = SimulatedSource.hubTabId();
        if (hubId == null) {
            return null;
        }
        List<ItemStack> display = new ArrayList<>();
        List<ItemStack> search = new ArrayList<>();
        SimulatedSource.captureHub(display, search);

        List<GapRowParser.Segment> segments = populatedRows(display);
        List<List<String>> declaredIds = new ArrayList<>(segments.size());
        for (GapRowParser.Segment segment : segments) {
            List<String> ids = new ArrayList<>(segment.slots().size());
            for (int slot : segment.slots()) {
                ResourceLocation section = SimulatedSource.sectionOf(display.get(slot).getItem());
                ids.add(section == null ? null : section.toString());
            }
            declaredIds.add(ids);
        }
        Set<ResourceLocation> inUse = SimulatedSource.sectionsInUse();
        List<SectionMatcher.Candidate> candidates = new ArrayList<>();
        for (SimulatedSource.Declared declared : SimulatedSource.declared()) {
            if (inUse.contains(declared.id())) {
                candidates.add(new SectionMatcher.Candidate(declared.id().toString(), declared.priority()));
            }
        }
        List<String> matched = SectionMatcher.match(declaredIds, candidates);
        List<NativeSection> sections = toSections(hubId, display, segments, matched, Set.of());
        recordSearchOnly(hubId, display, search, searchOnlyOut);
        return new NativeHost(hubId, HostKind.SIMULATED_HUB, sections);
    }

    // Search-only recording
    private static void recordSearchOnly(ResourceLocation tabId, List<ItemStack> display, Collection<ItemStack> search,
            Map<ResourceLocation, List<ItemStack>> searchOnlyOut) {
        Set<ItemStack> shown = ItemStackLinkedSet.createTypeAndComponentsSet();
        for (ItemStack stack : display) {
            if (!stack.isEmpty()) {
                shown.add(stack);
            }
        }
        List<ItemStack> hidden = new ArrayList<>();
        for (ItemStack stack : search) {
            if (!stack.isEmpty() && !shown.contains(stack)) {
                hidden.add(stack);
            }
        }
        if (!hidden.isEmpty()) {
            searchOnlyOut.put(tabId, List.copyOf(hidden));
        }
    }

    // Snapshot of a built tab
    private record Snapshot(List<ItemStack> display, List<ItemStack> search) {}

    public static boolean hasSectionRows(ResourceLocation id) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null || tab.getType() != CreativeModeTab.Type.CATEGORY || id.getNamespace().equals("minecraft")
                || FancyTabSections.REGISTERED_TABS.containsKey(id) || NativeHostHooks.buildFailed(id)) {
            return false;
        }
        Collection<ItemStack> raw = ((CreativeModeTabAccessor) tab).creativeretabbed$rawDisplayItems();
        if (!(raw instanceof List<ItemStack> slots) || slots.size() < 2 * COLUMNS + 1) {
            return false;
        }
        return slots.stream().anyMatch(ItemStack::isEmpty) && GapRowParser.hasSections(populatedRows(slots));
    }

    private static List<GapRowParser.Segment> populatedRows(List<ItemStack> slots) {
        return GapRowParser.withItems(GapRowParser.parse(emptyFlags(slots), COLUMNS));
    }

    // Capture a self-built tab
    private static NativeHost captureSelfBuilt(ResourceLocation tabId, CreativeModeTab.ItemDisplayParameters params,
            Set<ResourceLocation> claimed, Map<ResourceLocation, List<ItemStack>> searchOnlyOut,
            Map<ResourceLocation, DeclaredLook> looks) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
        if (tab == null) {
            return null;
        }
        Snapshot snapshot = snapshotNative(tabId, tab, params);
        List<ItemStack> display = snapshot.display();
        recordSearchOnly(tabId, display, snapshot.search(), searchOnlyOut);
        List<SectionMatcher.Candidate> candidates = new ArrayList<>();
        if (SimulatedSupport.isLoaded()) {
            for (SimulatedSource.Declared declared : SimulatedSource.declared()) {
                if (declared.id().getNamespace().equals(tabId.getNamespace()) && !claimed.contains(declared.id())) {
                    candidates.add(new SectionMatcher.Candidate(declared.id().toString(), declared.priority()));
                }
            }
        }
        List<GapRowParser.Segment> segments = populatedRows(display);
        boolean hasGap = segments.stream().anyMatch(s -> s.bannerRow() >= 0);
        if (candidates.isEmpty() && hasGap) {
            Map<Integer, RowBanners.Banner> banners = RowBanners.read(tabId);
            if (!banners.isEmpty() || GapRowParser.hasSections(segments)) {
                return captureRows(tabId, display, segments, claimed, looks, banners);
            }
        }
        if (candidates.isEmpty() || !hasGap) {
            List<ItemStack> items = nonEmpty(display);
            List<NativeSection> sections = items.isEmpty() ? List.of() : List.of(new NativeSection(tabId, 0, items));
            return new NativeHost(tabId, HostKind.SELF_BUILT, sections);
        }
        List<List<String>> declaredIds = new ArrayList<>(segments.size());
        for (GapRowParser.Segment segment : segments) {
            List<String> ids = new ArrayList<>(segment.slots().size());
            for (int slot : segment.slots()) {
                ResourceLocation section = SimulatedSource.sectionOf(display.get(slot).getItem());
                ids.add(section == null || claimed.contains(section) ? null : section.toString());
            }
            declaredIds.add(ids);
        }
        List<String> matched = SectionMatcher.match(declaredIds, candidates);
        return new NativeHost(tabId, HostKind.SELF_BUILT, toSections(tabId, display, segments, matched, claimed));
    }

    private static NativeHost captureRows(ResourceLocation tabId, List<ItemStack> display,
            List<GapRowParser.Segment> segments, Set<ResourceLocation> claimed,
            Map<ResourceLocation, DeclaredLook> looks, Map<Integer, RowBanners.Banner> banners) {
        List<NativeSection> sections = new ArrayList<>();
        Set<ResourceLocation> used = new HashSet<>();
        for (GapRowParser.Segment segment : segments) {
            List<ItemStack> items = segment.slots().stream().map(display::get).toList();
            RowBanners.Banner banner = banners.get(segment.bannerRow());
            ResourceLocation id = banner != null ? banner.id() : sections.isEmpty() ? tabId : null;
            if (id == null || used.contains(id) || claimed.contains(id)
                    || (!id.equals(tabId) && BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id))) {
                id = syntheticId(tabId, items.getFirst(), used, claimed);
            }
            used.add(id);
            DeclaredLook look = banner != null ? banner.look() : RowBanners.match(tabId, items);
            if (look != null) {
                looks.put(id, look);
            }
            sections.add(new NativeSection(id, sections.size(), items));
        }
        return new NativeHost(tabId, HostKind.SELF_BUILT, List.copyOf(sections));
    }

    private static Snapshot snapshotOf(CreativeModeTab tab) {
        Collection<ItemStack> raw = ((CreativeModeTabAccessor) tab).creativeretabbed$rawDisplayItems();
        return new Snapshot(new ArrayList<>(raw instanceof List<?> ? raw : tab.getDisplayItems()),
                new ArrayList<>(tab.getSearchTabDisplayItems()));
    }

    // Rebuilding a native tab
    private static Snapshot snapshotNative(ResourceLocation tabId, CreativeModeTab tab,
            CreativeModeTab.ItemDisplayParameters params) {
        List<Section<?>> registered = FancyTabSections.REGISTERED_TABS.remove(tabId);
        if (registered == null) {
            return snapshotOf(tab);
        }
        try {
            ModernFixCompat.clearMemoizedParams(tab);
            tab.buildContents(params);
            return snapshotOf(tab);
        } finally {
            FancyTabSections.REGISTERED_TABS.put(tabId, registered);
            ModernFixCompat.clearMemoizedParams(tab);
            tab.buildContents(params);
        }
    }

    // Turning segments into sections
    private static List<NativeSection> toSections(ResourceLocation tabId, List<ItemStack> display,
            List<GapRowParser.Segment> segments, List<String> matched, Set<ResourceLocation> claimed) {
        List<NativeSection> out = new ArrayList<>();
        Set<ResourceLocation> used = new HashSet<>();
        boolean unmatched = false;
        long withItems = segments.stream()
                .filter(segment -> segment.slots().stream().anyMatch(slot -> !display.get(slot).isEmpty()))
                .count();
        for (int i = 0; i < segments.size(); i++) {
            List<ItemStack> items = new ArrayList<>();
            for (int slot : segments.get(i).slots()) {
                if (!display.get(slot).isEmpty()) {
                    items.add(display.get(slot));
                }
            }
            if (items.isEmpty()) {
                continue;
            }
            ResourceLocation id = matched.get(i) == null ? null : ResourceLocation.tryParse(matched.get(i));
            int priority = Integer.MAX_VALUE;
            if (id == null || used.contains(id) || claimed.contains(id)) {
                unmatched = true;
                id = withItems == 1 ? tabId : syntheticId(tabId, items.get(0), used, claimed);
            } else if (SimulatedSupport.isLoaded()) {
                SimulatedSource.Declared declared = SimulatedSource.declared(id);
                if (declared != null) {
                    priority = declared.priority();
                }
            }
            used.add(id);
            out.add(new NativeSection(id, priority, List.copyOf(items)));
        }
        if (unmatched) {
            GuardLog.report("native-unmatched|" + tabId, tabId + " draws a section CRT could not match to any section"
                    + " its mod declares; it keeps a plain CRT look");
        }
        return out;
    }

    // Section ids
    private static ResourceLocation syntheticId(ResourceLocation tabId, ItemStack first, Set<ResourceLocation> used,
            Set<ResourceLocation> claimed) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(first.getItem());
        String raw = SyntheticSectionId.of(tabId.toString(), itemId == null ? null : itemId.toString(), candidate -> {
            ResourceLocation id = ResourceLocation.tryParse(candidate);
            return id != null && (used.contains(id) || claimed.contains(id)
                    || (!id.equals(tabId) && BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)));
        });
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id != null ? id
                : ResourceLocation.fromNamespaceAndPath(tabId.getNamespace(), tabId.getPath() + "_" + used.size());
    }

    // Item helpers
    private static List<Boolean> emptyFlags(List<ItemStack> display) {
        List<Boolean> flags = new ArrayList<>(display.size());
        for (ItemStack stack : display) {
            flags.add(stack.isEmpty());
        }
        return flags;
    }

    private static List<ItemStack> nonEmpty(Collection<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }
}
