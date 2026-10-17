package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.autocombine.AutoPlanBuilder;
import com.sockywocky.creativeretabbed.autocombine.ProfileSet;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IConfigurable;
import net.neoforged.neoforgespi.language.IModInfo;

public final class AutoCombines {
    // Constants
    private static final int HUB_LOG_CAP = 30;

    // State
    private static volatile AutoPlan current = AutoPlan.EMPTY;
    private static volatile boolean published;
    private static AutoPlan pass;
    private static boolean hidden;
    private static final Set<String> DEAD_HUBS = new LinkedHashSet<>();
    private static RegistryAccess deadHubsFor;
    private static boolean hubsLogged;
    private static boolean staleIdsReported;

    // Construction
    private AutoCombines() {}

    // Plan access
    public static AutoPlan current() {
        return current;
    }

    public static AutoPlan view() {
        if (hidden) {
            return AutoPlan.EMPTY;
        }
        AutoPlan inPass = pass;
        return inPass != null ? inPass : current;
    }

    public static AutoPlan.Verdict verdict(ResourceLocation id) {
        return id == null ? null : view().verdict(id.toString());
    }

    public static boolean isPublished() {
        return published;
    }

    // Hiding the plan
    public static void hiddenDuring(Runnable work) {
        boolean outer = hidden;
        hidden = true;
        try {
            work.run();
        } finally {
            hidden = outer;
        }
    }

    // Planning pass
    static void beginPass() {
        LegacyLane.forget();
        noteWorld();
        AutoPlan built;
        try {
            built = AutoPlanBuilder.build(new Snapshot());
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("auto-combines could not be planned this time; only Create add-ons are combined", e);
            built = AutoPlan.EMPTY;
        }
        pass = built.withMeta(fingerprintFor(built), Minecraft.getInstance().level != null);
    }

    static AutoPlan passPlan() {
        return pass;
    }

    static void replacePass(AutoPlan plan) {
        if (pass != null) {
            pass = plan;
        }
    }

    static void endPass() {
        pass = null;
    }

    // Publishing the plan
    static void publish(AutoPlan plan) {
        if (!published && ConfigMigration.consumeFreshInstallNotice()) {
            Config.setAutoNoticeShows(3);
        }
        current = plan;
        published = true;
        logPlan(plan);
        reportStaleIds();
    }

    // Dead hubs
    static Set<String> deadHubs() {
        return Collections.unmodifiableSet(DEAD_HUBS);
    }

    static void markDead(String hubTab) {
        if (Minecraft.getInstance().level != null) {
            DEAD_HUBS.add(hubTab);
        }
    }

    private static void noteWorld() {
        Minecraft mc = Minecraft.getInstance();
        RegistryAccess access = mc.level == null ? null : mc.level.registryAccess();
        if (access != deadHubsFor) {
            DEAD_HUBS.clear();
            deadHubsFor = access;
        }
    }

    // Wanted hubs
    public static Set<ResourceLocation> wantedHubs() {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        AutoPlan plan = view();
        for (AutoPlan.Hub hub : plan.hubs()) {
            if (hub.state() != AutoPlan.HubState.ACTIVE) {
                continue;
            }
            ResourceLocation tab = ResourceLocation.tryParse(hub.tabId());
            if (tab == null || !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(tab)
                    || (!HubHosts.isMovedKey(tab) && Config.isForceExcluded(tab))) {
                continue;
            }
            for (String member : plan.foldMembers(hub.tabId())) {
                ResourceLocation memberId = ResourceLocation.tryParse(member);
                if (memberId != null && !Config.isForceExcluded(memberId)) {
                    out.add(tab);
                    break;
                }
            }
        }
        return out;
    }

    // Staleness and refresh
    public static boolean isStale() {
        return published && current.fingerprint() != fingerprintFor(current);
    }

    public static boolean refresh(CreativeModeTab.ItemDisplayParameters params) {
        if (params == null || Minecraft.getInstance().level == null || !isStale()) {
            return false;
        }
        boolean organized = ReTabbed.organize(params);
        if (organized) {
            EmiPlusPlusCompat.refreshTabs();
        }
        return organized;
    }

    // Fingerprint
    public static long fingerprint() {
        return fingerprintFor(current);
    }

    private static long fingerprintFor(AutoPlan plan) {
        return Config.autoFingerprint(plan.candidateNamespaces(), plan.hubCandidateTabs());
    }

    // Drift detection
    public static List<String> legacyLaneDrift() {
        List<String> drift = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.CREATIVE_MODE_TAB.keySet()) {
            if (!LegacyLane.owns(id)) {
                continue;
            }
            SkipRule shownRule = AddonDetection.skipRule(id);
            ResourceLocation shownParent = Config.parentFor(id);
            SkipRule[] hiddenRule = new SkipRule[1];
            ResourceLocation[] hiddenParent = new ResourceLocation[1];
            hiddenDuring(() -> {
                hiddenRule[0] = AddonDetection.skipRule(id);
                hiddenParent[0] = Config.parentFor(id);
            });
            if (shownRule != hiddenRule[0] || !java.util.Objects.equals(shownParent, hiddenParent[0])) {
                drift.add(id.toString());
            }
        }
        return drift;
    }

    // Hub tabs
    public static Set<ResourceLocation> autoHubTabs() {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        for (AutoPlan.Hub hub : current.hubs()) {
            ResourceLocation id = ResourceLocation.tryParse(hub.tabId());
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    // Logging
    private static void logPlan(AutoPlan plan) {
        int folds = 0;
        int held = 0;
        List<String> demoted = new ArrayList<>();
        for (AutoPlan.Verdict verdict : plan.verdicts().values()) {
            if (verdict.isFold()) {
                folds++;
            } else {
                held++;
            }
        }
        for (AutoPlan.Hub hub : plan.hubs()) {
            if (hub.state() == AutoPlan.HubState.DEMOTED) {
                demoted.add(tabName(hub.tabId()));
            }
        }

        if (plan.isEmpty()) {
            ReTabbed.LOGGER.debug("[CRT] auto-combines: nothing to combine{}",
                    Config.classicCreateOnlyCombines() ? " (classic Create-only combines is on)" : "");
            return;
        }
        ReTabbed.LOGGER.info("[CRT] auto-combines: {} hub(s), {} tab(s) folded, {} kept separate{}",
                plan.hubs().size(), folds, held, demoted.isEmpty() ? "" : "; left alone this time: " + demoted);
        if (!plan.withLevel() || hubsLogged) {
            return;
        }
        hubsLogged = true;

        int logged = 0;
        for (AutoPlan.Hub hub : plan.hubs()) {
            if (logged++ == HUB_LOG_CAP) {
                ReTabbed.LOGGER.info("[CRT] auto-combines: {} more hub(s) not listed",
                        plan.hubs().size() - HUB_LOG_CAP);
                break;
            }
            List<String> members = new ArrayList<>();
            for (String member : hub.members()) {
                AutoPlan.Verdict verdict = plan.verdict(member);
                members.add(member + " (" + describe(verdict) + ")");
            }
            ReTabbed.LOGGER.info("[CRT] auto-combine hub {} [{}, {}]: {}", hub.tabId(),
                    hub.kind().name().toLowerCase(java.util.Locale.ROOT),
                    hub.state().name().toLowerCase(java.util.Locale.ROOT), members);
        }
    }

    // Descriptions and names
    public static String describe(AutoPlan.Verdict verdict) {
        if (verdict == null) {
            return "none";
        }
        AutoPlan.Claim claim = verdict.claim();
        String why = switch (claim.kind()) {
            case REQUIRED -> "needs " + claim.base();
            case KEYWORD -> "name has '" + claim.keyword() + "'";
            case SAME_MOD -> "same mod";
        };
        String state = verdict.isFold() ? "folds" : verdict.kind().name().toLowerCase(java.util.Locale.ROOT) + " "
                + verdict.reason().name().toLowerCase(java.util.Locale.ROOT);
        return state + ", " + why;
    }

    private static String tabName(String tabId) {
        ResourceLocation id = ResourceLocation.tryParse(tabId);
        CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        return tab == null ? tabId : tab.getDisplayName().getString() + " (" + tabId + ")";
    }

    // Reporting stale config entries
    private static void reportStaleIds() {
        if (staleIdsReported || Minecraft.getInstance().level == null) {
            return;
        }
        staleIdsReported = true;
        for (String modId : Config.hubsOffEntries()) {
            if (!ModList.get().isLoaded(modId)) {
                ReTabbed.LOGGER.warn("[CRT] hubsOff lists {}, which is not installed", modId);
            }
        }
        for (String modId : Config.hubsOnEntries()) {
            if (!ModList.get().isLoaded(modId)) {
                ReTabbed.LOGGER.warn("[CRT] hubsOn lists {}, which is not installed", modId);
            }
        }
        for (String entry : Config.hubPickEntries()) {
            String[] parts = entry.split(">", 2);
            ResourceLocation tab = parts.length == 2 ? ResourceLocation.tryParse(parts[1].trim()) : null;
            if (tab == null || !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(tab)) {
                ReTabbed.LOGGER.warn("[CRT] hubPicks entry '{}' points at a tab that does not exist",
                        entry);
            }
        }
    }

    // Mod info lookup
    public static AutoPlanBuilder.ModInfo modInfo(String modId) {
        ModContainer container = ModList.get().getModContainerById(modId).orElse(null);
        if (container == null) {
            return null;
        }
        IModInfo info = container.getModInfo();
        Map<String, AutoPlanBuilder.Dep> deps = new HashMap<>();
        for (IModInfo.ModVersion dependency : info.getDependencies()) {
            IModInfo.DependencyType type = dependency.getType();
            if (type == IModInfo.DependencyType.REQUIRED) {
                deps.put(dependency.getModId(), AutoPlanBuilder.Dep.REQUIRED);
            } else if (type == IModInfo.DependencyType.OPTIONAL) {
                deps.putIfAbsent(dependency.getModId(), AutoPlanBuilder.Dep.OPTIONAL);
            }
        }
        return new AutoPlanBuilder.ModInfo(modId, info.getDisplayName(), Map.copyOf(deps), legacyKeyed(info));
    }

    private static Set<String> legacyKeyed(IModInfo info) {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (IConfigurable dependency : info.getOwningFile().getConfig().getConfigList("dependencies",
                    info.getModId())) {
                boolean legacy = dependency.getConfigElement("mandatory").isPresent()
                        && dependency.getConfigElement("type").isEmpty();
                Object target = dependency.getConfigElement("modId").orElse(null);
                if (legacy && target != null) {
                    out.add(target.toString());
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return out;
    }

    // Snapshot of inputs for the plan builder
    private static final class Snapshot implements AutoPlanBuilder.Inputs {
        private final List<AutoPlanBuilder.TabInfo> tabs = new ArrayList<>();
        private final Map<String, AutoPlanBuilder.ModInfo> mods = new HashMap<>();
        private final Map<String, AutoPlanBuilder.LayoutInfo> layouts = new LinkedHashMap<>();
        private final Set<String> legacyParentSources = new HashSet<>();
        private final Map<String, Integer> inbound = new HashMap<>();
        private final Set<String> extraMain = new HashSet<>();
        private final Set<String> selfBuilt = new HashSet<>();
        private final Set<String> dead = new HashSet<>(DEAD_HUBS);
        private final ProfileSet profiles = FamilyProfiles.get();
        private final boolean classic = Config.classicCreateOnlyCombines();
        private final boolean sameMod = Config.sameModDetection();

        Snapshot() {
            for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
                ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                if (id != null) {
                    tabs.add(AutoPlanBuilder.TabInfo.of(id.toString(), tab.getType() == CreativeModeTab.Type.CATEGORY,
                            SectionCatalog.labelFor(id, null).getString()));
                }
            }

            for (TabLayout layout : TabLayoutStore.all()) {
                if (!Config.isMeaningful(layout)) {
                    continue;
                }
                List<String> sources = new ArrayList<>();
                for (TabLayout.Entry entry : layout.safeEntries()) {
                    if (entry.isSection()) {
                        ResourceLocation source = entry.sourceId();
                        sources.add(source == null ? null : source.toString());
                    }
                }
                String id = layout.id().toString();
                layouts.put(id, new AutoPlanBuilder.LayoutInfo(id, layout.isCustom(),
                        layout.safeEntries().isEmpty() && layout.nameOverride() != null, layout.sectionCount() > 0,
                        Collections.unmodifiableList(sources)));
                if (layout.sectionCount() > 0) {
                    legacyParentSources.add(id);
                }
            }

            for (ResourceLocation id : Config.allRouteTargetsRaw()) {
                legacyParentSources.add(id.toString());
            }
            for (ResourceLocation id : Config.extraMainSections()) {
                legacyParentSources.add(id.toString());
                extraMain.add(id.toString());
            }
            for (ResourceLocation id : AddonGroups.hubs()) {
                legacyParentSources.add(id.toString());
            }
            for (ResourceLocation id : ReTabbed.selfBuiltHubs()) {
                legacyParentSources.add(id.toString());
                selfBuilt.add(id.toString());
            }

            for (Map.Entry<ResourceLocation, Integer> e : Config.inboundRouteCounts().entrySet()) {
                inbound.put(e.getKey().toString(), e.getValue());
            }
        }

        // Helpers
        private static ResourceLocation rl(String id) {
            return ResourceLocation.parse(id);
        }

        // Input accessors
        @Override
        public List<AutoPlanBuilder.TabInfo> tabs() {
            return tabs;
        }

        @Override
        public AutoPlanBuilder.ModInfo mod(String modId) {
            return mods.computeIfAbsent(modId, AutoCombines::modInfo);
        }

        @Override
        public boolean legacyOwned(String tabId) {
            return LegacyLane.owns(rl(tabId));
        }

        @Override
        public boolean legacyOwnedMod(String modId) {
            return LegacyLane.ownsMod(modId);
        }

        @Override
        public boolean outsideLane(String tabId) {
            ResourceLocation id = rl(tabId);
            return TabLayout.slotOf(id) >= 0 || KubeJsSupport.isPackTab(id) || NativeRegistry.host(id) != null;
        }

        @Override
        public boolean askedForByName(String tabId) {
            return Config.isAskedForByNameRaw(rl(tabId));
        }

        @Override
        public boolean foldsOnRequest(String tabId) {
            ResourceLocation id = rl(tabId);
            return !HubHosts.isMovedKey(id) && AddonDetection.foldsOnRequest(id);
        }

        @Override
        public boolean foreignFts(String tabId) {
            return ReTabbed.isForeignFtsTab(rl(tabId));
        }

        @Override
        public Map<String, AutoPlanBuilder.LayoutInfo> layouts() {
            return layouts;
        }

        @Override
        public Set<String> legacyParentSources() {
            return legacyParentSources;
        }

        @Override
        public Map<String, Integer> inboundRoutes() {
            return inbound;
        }

        @Override
        public int userRoutesInto(String tabId) {
            return Config.userRoutesInto(rl(tabId));
        }

        @Override
        public Set<String> extraMainSections() {
            return extraMain;
        }

        @Override
        public boolean forceExcluded(String tabId) {
            ResourceLocation id = rl(tabId);
            return !HubHosts.isMovedKey(id) && Config.isForceExcluded(id);
        }

        @Override
        public boolean captureFailed(String tabId) {
            return NativeRegistry.captureFailed(rl(tabId));
        }

        @Override
        public boolean builtinExcluded(String tabId) {
            return Config.isBuiltinExcluded(rl(tabId));
        }

        @Override
        public Set<String> selfBuiltHubs() {
            return selfBuilt;
        }

        @Override
        public Set<String> deadHubs() {
            return dead;
        }

        @Override
        public boolean classic() {
            return classic;
        }

        @Override
        public boolean sameModDetection() {
            return sameMod;
        }

        @Override
        public Boolean hubOverride(String modId) {
            return Config.hubOverride(modId);
        }

        @Override
        public boolean packOn(String modId) {
            return Config.packOn(modId);
        }

        @Override
        public String hubPick(String modId) {
            ResourceLocation pick = Config.hubPick(modId);
            return pick == null ? null : pick.toString();
        }

        @Override
        public ProfileSet profiles() {
            return profiles;
        }

        @Override
        public boolean discovery() {
            return true;
        }
    }
}
