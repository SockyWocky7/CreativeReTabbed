package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.autocombine.ProfileSet;
import com.sockywocky.creativeretabbed.client.CrtSection;
import com.sockywocky.creativeretabbed.client.CollapseSync;
import com.sockywocky.creativeretabbed.client.ClientRegistries;
import com.sockywocky.creativeretabbed.client.GridInvariants;
import com.sockywocky.creativeretabbed.client.LiveColors;
import com.sockywocky.creativeretabbed.client.LoadingWork;
import com.sockywocky.creativeretabbed.client.SectionArt;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.client.nativesections.NativeSeedMigration;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;
import com.sockywocky.creativeretabbed.nativesections.HostAssembly;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabsAccessor;
import com.sockywocky.creativeretabbed.mixin.ItemPickerMenuAccessor;
import com.sockywocky.creativeretabbed.grid.SectionItems;
import com.sockywocky.creativeretabbed.perf.PerfLog;
import com.sockywocky.creativeretabbed.reconcile.ReconcilePlan;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(ReTabbed.MODID)
public class ReTabbed {
    // Constants
    public static final String MODID = "creativeretabbed";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation CREATE_BASE = ResourceLocation.fromNamespaceAndPath("create", "base");

    // Managed parent tabs
    public static final Set<ResourceLocation> MANAGED_PARENTS = ConcurrentHashMap.newKeySet();
    static {
        MANAGED_PARENTS.add(CREATE_BASE);
    }

    // Default hub
    public static boolean createPresent() {
        return BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(CREATE_BASE);
    }

    public static ResourceLocation defaultHub() {
        return HubHosts.resolve(rawDefaultHub());
    }

    private static ResourceLocation rawDefaultHub() {
        if (createPresent()) {
            ResourceLocation moved = Config.explicitRouteFor(CREATE_BASE);
            if (moved == null) {
                return CREATE_BASE;
            }
            if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(moved)) {
                return moved;
            }
            return CREATE_BASE;
        }
        for (ResourceLocation id : Config.extraMainSections()) {
            if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) {
                return id;
            }
        }
        for (TabLayout tab : TabLayoutStore.customTabs()) {
            if (tab.sectionCount() > 0) {
                return tab.id();
            }
        }
        return null;
    }

    // State for the collection pass
    private static volatile boolean collecting = false;

    private static final Map<ResourceLocation, List<Section<?>>> PENDING = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Section<?>> OWN_SECTIONS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, List<Section<?>>> CUSTOM_SECTIONS = new LinkedHashMap<>();

    private static final Set<ResourceLocation> LIVE_RELAYOUT = new HashSet<>();
    private static final Map<ResourceLocation, List<Section<?>>> LIVE_SECTIONS = new LinkedHashMap<>();

    // Native item lists
    private static final Map<ResourceLocation, List<String>> NATIVE_ITEMS = new LinkedHashMap<>();

    public static List<String> nativeItemsOf(ResourceLocation tabId) {
        NativeRegistry.NativeHost host = NativeRegistry.host(tabId);
        if (host != null) {
            List<ItemStack> items = new ArrayList<>();
            for (NativeRegistry.NativeSection section : host.sections()) {
                items.addAll(section.items());
            }
            return LayoutApplier.producedIds(items);
        }
        List<String> captured = NATIVE_ITEMS.get(tabId);
        if (captured != null && !captured.isEmpty()) {
            return captured;
        }
        return NativeItemsStore.get(tabId);
    }

    public static List<String> sourceItemsOf(ResourceLocation source) {
        List<ItemStack> hosted = NativeRegistry.itemsOf(source);
        if (hosted.isEmpty() && ForeignSections.find(source) != null) {
            hosted = ForeignSections.stacksOf(ForeignSections.find(source));
        }
        if (!hosted.isEmpty()) {
            return LayoutApplier.producedIds(hosted);
        }
        CreativeModeTab sourceTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(source);
        if (sourceTab == null || sourceTab.getDisplayItems() == null) {
            return List.of();
        }
        return LayoutApplier.producedIds(sourceTab.getDisplayItems());
    }

    private static void rememberNativeItems(ResourceLocation tabId, List<String> itemIds) {
        NATIVE_ITEMS.put(tabId, itemIds);
        if (Minecraft.getInstance().level != null) {
            NativeItemsStore.put(tabId, itemIds);
        }
    }

    // Skip tracking state
    private static final Map<SkipRule, List<ResourceLocation>> SKIP_EXAMPLES = new LinkedHashMap<>();
    private static final int SKIP_EXAMPLES_PER_REASON = 10;
    private static final Set<ResourceLocation> RECOVERED_TABS = new HashSet<>();

    private static final Set<ResourceLocation> SELF_BUILT_HUBS = ConcurrentHashMap.newKeySet();

    // Self-built hubs
    public static boolean buildsItsOwnContents(ResourceLocation tabId) {
        return SELF_BUILT_HUBS.contains(tabId);
    }

    // Empty section tracking
    private static final Set<ResourceLocation> EMPTY_SECTIONS = new LinkedHashSet<>();

    private static int candidatesSeen = 0;

    private static ResourceLocation lastReconciledTab = null;

    // Mod setup
    public ReTabbed(IEventBus modEventBus, ModContainer modContainer) {
        LegacyRename.run();
        ConfigMigration.run();
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        CustomTabRegistry.register(modEventBus);

        modEventBus.addListener(EventPriority.LOWEST, ReTabbed::onBuildTabContents);
    }

    // Event tracking state
    private static int listenerInvocationsThisPass = 0;

    private static boolean summaryLogged = false;

    private static final Set<ResourceLocation> UNKNOWN_TABS_REPORTED = new HashSet<>();

    private static BuildCreativeModeTabContentsEvent lastSeenEvent;

    private static final Set<ResourceLocation> REPORTED_THIS_PASS = new HashSet<>();

    private static final Set<ResourceLocation> ABORTED_DISPATCHES = new LinkedHashSet<>();
    private static final int ABORTED_DISPATCH_EXAMPLES = 10;

    // Aborted dispatch recovery
    public static void recoverAbortedDispatch(Event aborted) {
        if (!(aborted instanceof BuildCreativeModeTabContentsEvent event) || event == lastSeenEvent) {
            return;
        }
        ResourceLocation tabId = event.getTabKey().location();
        ABORTED_DISPATCHES.add(tabId);
        LOGGER.debug("[CRT] another mod's listener aborted the contents event for {} before it reached us; "
                + "capturing that tab directly", tabId);
        try {
            onBuildTabContents(event);
        } catch (Throwable t) {
            GuardLog.report("failed to capture " + tabId + " after the aborted dispatch", t);
        }
    }

    // Applying saved layouts
    public static void applyLayoutAfterDispatch(Event dispatched) {
        if (!(dispatched instanceof BuildCreativeModeTabContentsEvent event)) {
            return;
        }
        ResourceLocation tabId = event.getTabKey().location();
        try {
            LayoutApplier.apply(event, tabId);
        } catch (Throwable t) {
            GuardLog.report("failed to apply the saved layout for " + tabId + "; leaving that tab as-is", t);
        }
    }

    // Collecting tab contents
    private static void onBuildTabContents(BuildCreativeModeTabContentsEvent event) {
        lastSeenEvent = event;
        ResourceLocation tabId = event.getTabKey().location();
        applyLayoutAfterDispatch(event);
        if (!collecting) {
            if (LIVE_RELAYOUT.contains(tabId)) {
                rememberNativeItems(tabId, LayoutApplier.producedIds(event.getParentEntries()));
                TabLayout layout = TabLayoutStore.byId(tabId);
                if (layout != null && layout.sectionCount() > 0) {
                    LIVE_SECTIONS.put(tabId, layoutSectionsOf(layout, event));
                }
            }
            return;
        }
        collectTab(event, tabId);
    }

    private static void collectTab(BuildCreativeModeTabContentsEvent event, ResourceLocation tabId) {
        listenerInvocationsThisPass++;
        REPORTED_THIS_PASS.add(tabId);
        if (MANAGED_PARENTS.contains(tabId)) {
            rememberNativeItems(tabId, LayoutApplier.producedIds(event.getParentEntries()));
            TabLayout custom = TabLayoutStore.byId(tabId);
            if (custom != null && custom.sectionCount() > 0) {
                CUSTOM_SECTIONS.put(tabId, layoutSectionsOf(custom, event));
            } else {
                OWN_SECTIONS.put(tabId, sectionOf(event, tabId));
            }
            return;
        }
        candidatesSeen++;
        SkipRule skipRule = AddonDetection.skipRule(tabId);
        if (skipRule != null) {
            noteSkip(skipRule, tabId);
            return;
        }
        ResourceLocation parent = Config.parentFor(tabId);
        PENDING.computeIfAbsent(parent, k -> new ArrayList<>()).add(sectionOf(event, tabId));
        AbsorbedTabs.IDS.add(tabId);
    }

    public static BuildCreativeModeTabContentsEvent primeTab(CreativeModeTab tab,
            CreativeModeTab.ItemDisplayParameters params) {
        BuildCreativeModeTabContentsEvent previous = lastSeenEvent;
        ModernFixCompat.clearMemoizedParams(tab);
        tab.buildContents(params);
        return lastSeenEvent != null && lastSeenEvent != previous && lastSeenEvent.getTab() == tab
                ? lastSeenEvent : null;
    }

    // Organize entry point
    private static AutoPlan deferredPlan;

    public static boolean organize(CreativeModeTab.ItemDisplayParameters params) {
        try {
            boolean firstLook = !HubHosts.discovered();
            boolean organized = organizePasses(params);
            if (organized && firstLook && HubHosts.settle()) {
                organizePasses(params);
            }
            if (organized && Config.SECTION_ORDER.get().isEmpty() && !PackDefaults.hasOrder()) {
                List<ResourceLocation> initial = new ArrayList<>();
                for (ResourceLocation parent : MANAGED_PARENTS) {
                    if (splitIntoGroups(parent)) {
                        continue;
                    }
                    for (Section<?> section : FancyTabSections.REGISTERED_TABS.getOrDefault(parent, List.of())) {
                        if (section instanceof CrtSection && section.id() != null) {
                            initial.add(section.id());
                        }
                    }
                }
                if (!initial.isEmpty()) {
                    Config.setSectionOrder(initial);
                }
            }
            return organized;
        } finally {
            publishSearch(params, true);
        }
    }

    private static boolean organizePasses(CreativeModeTab.ItemDisplayParameters params) {
        deferredPlan = null;
        if (!organizePass(params, true)) {
            return false;
        }
        HubHosts.markDiscovered();
        AutoPlan first = deferredPlan;
        if (first == null) {
            return true;
        }
        deferredPlan = null;
        boolean second;
        try {
            second = organizePass(params, false);
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("the second auto-combine pass failed; keeping the first", e);
            second = false;
        }
        if (!second) {
            AutoCombines.publish(first);
            fixSelectedTab();
            refreshOpenCreativeScreen();
        }
        return true;
    }

    // Organize pass
    private static boolean organizePass(CreativeModeTab.ItemDisplayParameters params, boolean allowSecond) {
        PassSnapshot snapshot = new PassSnapshot();
        boolean ok = false;
        try {
            ok = organizeBody(params, allowSecond);
            return ok;
        } finally {
            AutoCombines.endPass();
            CollapseSync.layoutChanged();
            if (!ok) {
                snapshot.restore(params);
            }
        }
    }

    private static boolean organizeBody(CreativeModeTab.ItemDisplayParameters params, boolean allowSecond) {
        // Prepare the managed parents
        Set<ResourceLocation> previousManagedParents = new HashSet<>(MANAGED_PARENTS);

        noteForeignFtsTabs(previousManagedParents);
        SELF_BUILT_HUBS.removeAll(FOREIGN_FTS_TABS);
        SELF_BUILT_HUBS.removeIf(id -> Config.isForceExcluded(id) || AddonDetection.foldsOnRequest(id));
        AutoCombines.beginPass();
        HubHosts.settle();
        NativeRegistry.clearFailures();
        NativeHostHooks.clearBuildFailures();
        MANAGED_PARENTS.clear();
        MANAGED_PARENTS.addAll(wantedParents(true));

        // Clear sections from earlier passes
        Set<ResourceLocation> touchedParents = new HashSet<>(previousManagedParents);
        touchedParents.addAll(MANAGED_PARENTS);
        Map<ResourceLocation, List<Section<?>>> sectionsBeforePass = new LinkedHashMap<>();
        for (ResourceLocation parent : touchedParents) {
            List<Section<?>> existing = FancyTabSections.REGISTERED_TABS.get(parent);
            if (existing != null && !existing.isEmpty()) {
                sectionsBeforePass.put(parent, new ArrayList<>(existing));
            }
            if (ForeignSections.hasSnapshot(parent)) {
                restoreForeign(parent);
            } else if (FOREIGN_FTS_TABS.contains(parent) && !MANAGED_PARENTS.contains(parent)) {
                dropOurSections(parent);
            } else {
                dropParentSections(parent);
            }
        }
        restoreUnmanagedForeign();
        ForeignSections.invalidate();

        // Reset per-pass state
        PENDING.clear();
        OWN_SECTIONS.clear();
        CUSTOM_SECTIONS.clear();
        SKIP_EXAMPLES.clear();
        AbsorbedTabs.IDS.clear();
        RECOVERED_TABS.clear();
        EMPTY_SECTIONS.clear();
        candidatesSeen = 0;
        listenerInvocationsThisPass = 0;
        REPORTED_THIS_PASS.clear();
        ABORTED_DISPATCHES.clear();
        int totalTabs = CreativeModeTabs.allTabs().size();
        LOGGER.debug("[CRT] {} tab(s) registered total, {} managed parent(s): {}", totalTabs,
                MANAGED_PARENTS.size(), MANAGED_PARENTS);
        if (PackDefaults.isActive()) {
            LOGGER.debug("[CRT] a pack script supplied {}; the player's own config still wins over all of it",
                    PackDefaults.summary());
        }

        // Run the collection pass
        TabSearchIndex.clearVisibility();
        collecting = true;
        try {
            forceRebuild(params);
        } finally {
            collecting = false;
        }
        LOGGER.debug("[CRT] collection pass invoked our listener {} time(s)", listenerInvocationsThisPass);

        // Check what the pass captured
        List<ResourceLocation> silentParents = new ArrayList<>();
        for (ResourceLocation parent : MANAGED_PARENTS) {
            if (!REPORTED_THIS_PASS.contains(parent) && NativeRegistry.host(parent) == null) {
                silentParents.add(parent);
            }
        }
        if (!silentParents.isEmpty()) {
            LOGGER.debug("[CRT] these managed parent(s) never fired a contents event, so they can only be "
                    + "rebuilt from their folded-in sections: {}", silentParents);
        }
        if (listenerInvocationsThisPass == 0) {
            LOGGER.debug("[CRT] collection pass captured nothing; will retry");
            return false;
        }

        // Settle hosts and the auto plan
        AutoCombines.hiddenDuring(() -> discoverNativeHubs(touchedParents));
        NativeRegistry.refresh(params);
        HubHosts.migrateOnce();
        NativeSeedMigration.runOnce();
        demoteFailedHosts();
        boolean secondPass = settleAutoPlan(sectionsBeforePass, allowSecond);

        // Build sections for each managed parent
        Map<ResourceLocation, List<Section<?>>> imported = importedHostSections();
        int addonCount = 0;
        for (ResourceLocation parent : MANAGED_PARENTS) {
            List<Section<?>> pending = PENDING.getOrDefault(parent, List.of());
            List<Section<?>> addons = withImported(pending, imported.get(parent));

            NativeRegistry.NativeHost host = NativeRegistry.host(parent);
            if (host != null) {
                addNativeHost(parent, host, addons);
                addonCount += pending.size();
                continue;
            }
            if (ForeignSections.hasSnapshot(parent)) {
                continue;
            }

            List<Section<?>> customSections = CUSTOM_SECTIONS.get(parent);
            if (addons.isEmpty() && customSections == null && !keepsWhenEmpty(parent)
                    && !SELF_BUILT_HUBS.contains(parent)) {
                continue;
            }

            // Recover the parent's own sections
            Section<?> own = OWN_SECTIONS.get(parent);
            if (customSections == null && own == null) {
                customSections = recoveredOwnSections(parent);
                if (!customSections.isEmpty()) {
                    LOGGER.debug("[CRT] {} never reported its own contents during the collection pass (its own "
                            + "generator threw); rebuilding its section from {} cached item(s) so the tab keeps "
                            + "its own section", parent, nativeItemsOf(parent).size());
                } else if (sectionsBeforePass.containsKey(parent)) {
                    LOGGER.debug("[CRT] {} never reported its own contents and nothing is cached for it; "
                            + "keeping the sections it already had rather than dropping its own", parent);
                    Set<ResourceLocation> fresh = new HashSet<>();
                    for (Section<?> addon : addons) {
                        fresh.add(addon.id());
                    }
                    customSections = new ArrayList<>(sectionsBeforePass.get(parent));
                    customSections.removeIf(section -> fresh.contains(section.id()));
                } else {
                    LOGGER.debug("[CRT] {} never reported its own contents during the collection pass; the tab "
                            + "will show its folded-in sections but not its own", parent);
                    customSections = null;
                }
            }

            // Add the parent's sections in order
            Set<ResourceLocation> covered = new HashSet<>();
            boolean ownIsOrdered = own != null && Config.sectionOrderContains(parent);
            if (customSections != null) {
                for (Section<?> section : customSections) {
                    addSection(parent, section);
                    covered.add(section.id());
                }
            } else if (own != null && !ownIsOrdered) {
                addSection(parent, own);
            }
            List<Section<?>> queued = new ArrayList<>(addons);
            if (ownIsOrdered && customSections == null) {
                queued.add(own);
            }
            for (Section<?> addon : orderedById(queued)) {
                if (covered.contains(addon.id())) {
                    if (RECOVERED_TABS.contains(addon.id())) {
                        LOGGER.debug("[CRT] {} is already covered by a custom layout on {}, so its own section "
                                + "was not added", addon.id(), parent);
                    }
                    continue;
                }
                if (addSection(parent, addon) && RECOVERED_TABS.contains(addon.id())) {
                    LOGGER.debug("[CRT] added recovered section {} to {}", addon.id(), parent);
                }
            }
            addonCount += pending.size();
        }

        // Log the organize summary
        if (summaryLogged) {
            LOGGER.debug("[CRT] organized {} Create parent tab(s) with {} absorbed addon section(s): {}",
                    MANAGED_PARENTS.size(), addonCount, AbsorbedTabs.IDS);
        } else {
            summaryLogged = true;
            LOGGER.info("[CRT] organized {} parent tab(s) with {} absorbed addon section(s); per-pass details "
                    + "are in debug.log", MANAGED_PARENTS.size(), addonCount);
            LOGGER.debug("[CRT] absorbed: {}", AbsorbedTabs.IDS);
        }
        logSkipDiagnostics();
        logEmptySections();
        logAbortedDispatches();

        // Rebuild tabs and refresh the screen
        rebuildTabs(touchedParents, params);
        reconcileAgainstLiveTab(params);
        finalAutoCheck(params);
        resetCreativeScrollIfOpen();
        if (secondPass) {
            deferredPlan = AutoCombines.passPlan();
        } else {
            AutoCombines.publish(AutoCombines.passPlan());
        }
        fixSelectedTab();
        refreshOpenCreativeScreen();
        BannerRenderer.CURRENT_TAB = null;
        NativeItemsStore.flush();

        // Log recovered sections
        if (Config.bannerDrawDiagnostics()) {
            for (ResourceLocation recoveredId : RECOVERED_TABS) {
                ResourceLocation parent = Config.parentFor(recoveredId);
                List<Section<?>> finalSections = FancyTabSections.REGISTERED_TABS.get(parent);
                boolean stillThere = finalSections != null
                        && finalSections.stream().anyMatch(s -> recoveredId.equals(s.id()));
                LOGGER.info("[CRT] after the rebuild, {} is {} in {}'s section list ({} section(s) total)",
                        recoveredId, stillThere ? "STILL" : "NO LONGER", parent,
                        finalSections == null ? 0 : finalSections.size());
            }
        }
        ForeignSections.invalidate();
        GridInvariants.check("organize");
        return true;
    }

    // Reconciling against live tabs
    private static void reconcileAgainstLiveTab(CreativeModeTab.ItemDisplayParameters params) {
        reconcileAgainstLiveTab(params, null);
    }

    private static boolean reconcileAgainstLiveTab(CreativeModeTab.ItemDisplayParameters params,
            ResourceLocation only) {
        long perfStart = PerfLog.start();
        boolean current = builtUnderCurrentParams(params);
        Map<ResourceLocation, ReconcilePlan.Result<ItemStack>> changed = new LinkedHashMap<>();
        List<ResourceLocation> emptied = new ArrayList<>();

        // Plan changes for each managed parent
        for (ResourceLocation parent : MANAGED_PARENTS) {
            if (only != null && !only.equals(parent)) {
                continue;
            }
            CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
            List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
            if (tab == null || sections == null || sections.isEmpty()) {
                continue;
            }
            List<Section<?>> snapshot = new ArrayList<>(sections);
            Function<ItemStack, StackKey> key = memoKeys();
            ReconcilePlan.Result<ItemStack> result = planFor(parent, tab, snapshot, current, key);
            if (result.changed() && result.overCap()) {
                result = confirmLargeRemoval(parent, tab, snapshot, result, params, current, key);
            }
            if (result == null) {
                continue;
            }
            logUnplaced(parent, result);
            LoadingWork.pulse();
            if (!result.changed()) {
                continue;
            }
            applyReconcile(parent, snapshot, result, emptied);
            changed.put(parent, result);
        }
        PerfLog.end(only == null ? "reconcile all" : "reconcile one tab", perfStart, PerfLog::registeredItems);

        // Log and rebuild changed tabs
        if (changed.isEmpty()) {
            return false;
        }
        for (Map.Entry<ResourceLocation, ReconcilePlan.Result<ItemStack>> e : changed.entrySet()) {
            ReconcilePlan.Result<ItemStack> result = e.getValue();
            LOGGER.debug("[CRT] {} ended up with {} item(s) our sections did not hold and {} we held that it no "
                    + "longer shows; realigning its section rows: {}", e.getKey(), result.gained().size(),
                    result.removed().size(), examples(result));
        }
        if (!emptied.isEmpty()) {
            LOGGER.debug("[CRT] {} section(s) lost every item they had ({}) and were left out rather than given a "
                    + "banner with no rows under it: {}", emptied.size(),
                    "another mod removed them after the contents event", emptied);
            EMPTY_SECTIONS.addAll(emptied);
        }
        rebuildTabs(changed.keySet(), params);
        GridInvariants.check("reconcileAgainstLiveTab");
        return true;
    }

    // Reconcile helpers
    public static boolean tabsCurrent() {
        return builtUnderCurrentParams(ClientRegistries.displayParams());
    }

    private static boolean builtUnderCurrentParams(CreativeModeTab.ItemDisplayParameters params) {
        CreativeModeTab.ItemDisplayParameters cached = CreativeModeTabsAccessor.getCachedParameters();
        return params != null && cached != null
                && !cached.needsUpdate(params.enabledFeatures(), params.hasPermissions(), params.holders());
    }

    private static Function<ItemStack, StackKey> memoKeys() {
        Map<ItemStack, StackKey> memo = new IdentityHashMap<>();
        return stack -> memo.computeIfAbsent(stack, StackKey::of);
    }

    private static ReconcilePlan.Result<ItemStack> planFor(ResourceLocation parent, CreativeModeTab tab,
            List<Section<?>> sections, boolean current, Function<ItemStack, StackKey> key) {
        boolean layoutDriven = splitIntoGroups(parent);
        List<ReconcilePlan.SectionInput<ItemStack>> inputs = new ArrayList<>(sections.size());
        for (Section<?> section : sections) {
            CreativeModeTab source = layoutDriven ? null : sourceTabOf(parent, section.id());
            inputs.add(new ReconcilePlan.SectionInput<>(String.valueOf(section.id()),
                    nonEmpty(section.items().getStacks()), editable(section),
                    source == null ? null : liveSource(source, current), parent.equals(section.id())));
        }
        return ReconcilePlan.plan(inputs, liveSource(tab, current), key, ItemStack::copy);
    }

    private static ReconcilePlan.Source<ItemStack> liveSource(CreativeModeTab tab, boolean current) {
        return new ReconcilePlan.Source<>(nonEmpty(tab.getDisplayItems()), nonEmpty(tab.getSearchTabDisplayItems()),
                current);
    }

    private static ReconcilePlan.Result<ItemStack> confirmLargeRemoval(ResourceLocation parent, CreativeModeTab tab,
            List<Section<?>> sections, ReconcilePlan.Result<ItemStack> first,
            CreativeModeTab.ItemDisplayParameters params, boolean current, Function<ItemStack, StackKey> key) {
        Set<ResourceLocation> rebuild = new LinkedHashSet<>();
        boolean layoutDriven = splitIntoGroups(parent);
        for (ReconcilePlan.Change<ItemStack> change : first.removed()) {
            ResourceLocation id = ResourceLocation.tryParse(change.sectionId());
            CreativeModeTab source = id == null || layoutDriven ? null : sourceTabOf(parent, id);
            rebuild.add(source != null ? id : parent);
        }
        long confirmStart = PerfLog.start();
        rebuildTabs(rebuild, params);
        PerfLog.end("reconcile confirm rebuild", confirmStart, rebuild.size());
        ReconcilePlan.Result<ItemStack> second = planFor(parent, tab, sections, current, key);
        if (ReconcilePlan.sameRemovals(first, second, key)) {
            LOGGER.debug("[CRT] {} would lose {} item(s) at once; a fresh rebuild of {} agrees, so they are gone "
                    + "for real: {}", parent, second.removed().size(), rebuild, examples(second));
            return second;
        }
        GuardLog.report("reconcile|" + parent, "kept " + parent + "'s sections as they were: its live tab would "
                + "drop " + first.removed().size() + " item(s)" + (first.overCapSections().isEmpty() ? ""
                : " (over a tenth of " + first.overCapSections() + ")") + " but a fresh rebuild of " + rebuild
                + " disagreed, so the live list looked partial: " + examples(first));
        return null;
    }

    private static void applyReconcile(ResourceLocation parent, List<Section<?>> sections,
            ReconcilePlan.Result<ItemStack> result, List<ResourceLocation> emptied) {
        List<Section<?>> kept = new ArrayList<>(sections.size());
        for (int i = 0; i < sections.size(); i++) {
            Section<?> section = sections.get(i);
            List<ItemStack> stacks = result.updated().get(i);
            if (stacks == null) {
                kept.add(section);
                continue;
            }
            if (stacks.isEmpty()) {
                emptied.add(section.id());
                continue;
            }
            ConglomerateOfItems conglomerate = ConglomerateOfItems.create();
            for (ItemStack stack : stacks) {
                conglomerate.add(stack);
            }
            conglomerate.resolveStacks(ClientRegistries.access());
            CrtSection crt = (CrtSection) section;
            kept.add(new CrtSection(crt.id(), crt.title(), crt.bannerColor(), crt.texture(),
                    crt.textColor(), conglomerate));
        }
        dropParentSections(parent);
        for (Section<?> section : kept) {
            addSection(parent, section);
        }
    }

    // Reconcile logging
    private static final int RECONCILE_EXAMPLES = 8;

    private static void logUnplaced(ResourceLocation parent, ReconcilePlan.Result<ItemStack> result) {
        if (result.unplaced().isEmpty()) {
            return;
        }
        List<String> ids = new ArrayList<>();
        for (ItemStack stack : result.unplaced()) {
            if (ids.size() == RECONCILE_EXAMPLES) {
                ids.add("...");
                break;
            }
            ids.add(idOf(stack));
        }
        LOGGER.debug("[CRT] {} shows {} item(s) that no section of ours comes from; left them out of our sections "
                + "rather than guess one: {}", parent, result.unplaced().size(), ids);
    }

    private static String examples(ReconcilePlan.Result<ItemStack> result) {
        List<String> out = new ArrayList<>();
        for (ReconcilePlan.Change<ItemStack> change : result.gained()) {
            if (out.size() == RECONCILE_EXAMPLES) {
                break;
            }
            out.add("+" + idOf(change.item()) + " in " + change.sectionId());
        }
        for (ReconcilePlan.Change<ItemStack> change : result.removed()) {
            if (out.size() == RECONCILE_EXAMPLES) {
                break;
            }
            out.add("-" + idOf(change.item()) + " from " + change.sectionId());
        }
        if (result.gained().size() + result.removed().size() > out.size()) {
            out.add("...");
        }
        return out.toString();
    }

    private static String idOf(ItemStack stack) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? stack.toString() : key.toString();
    }

    // Section source lookups
    private static CreativeModeTab sourceTabOf(ResourceLocation parent, ResourceLocation sectionId) {
        if (sectionId == null || sectionId.equals(parent) || MANAGED_PARENTS.contains(sectionId)
                || TabLayout.ownerOfSectionId(sectionId) != null
                || FancyTabSections.REGISTERED_TABS.containsKey(sectionId)
                || NativeRegistry.isNativeSection(sectionId)) {
            return null;
        }
        TabLayout layout = TabLayoutStore.byId(sectionId);
        if (layout != null && layout.sectionCount() > 0) {
            return null;
        }
        return BuiltInRegistries.CREATIVE_MODE_TAB.get(sectionId);
    }

    private static boolean splitIntoGroups(ResourceLocation parent) {
        TabLayout layout = TabLayoutStore.byId(parent);
        return layout != null && layout.sectionCount() > 0;
    }

    private static boolean editable(Section<?> section) {
        return section instanceof CrtSection crt && !FTSInternal.isCollapsed(crt);
    }

    private static List<ItemStack> nonEmpty(Collection<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    // Reconciling when a tab is viewed
    public static boolean reconcileOnTabView(ResourceLocation selectedTabId) {
        if (selectedTabId == null || selectedTabId.equals(lastReconciledTab)) {
            return false;
        }
        lastReconciledTab = selectedTabId;
        if (!MANAGED_PARENTS.contains(selectedTabId)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return false;
        }
        return reconcileAgainstLiveTab(ClientRegistries.displayParams(), selectedTabId);
    }

    // Creative screen refresh
    private static void resetCreativeScrollIfOpen() {
        if (!(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        ((CreativeModeInventoryScreenAccessor) screen).setScrollOffs(0f);
        if (screen.getMenu() instanceof ItemPickerMenuAccessor menu) {
            menu.invokeScrollTo(0f);
        }
    }

    // Rebuilding tab contents
    private static void rebuildTabs(Collection<ResourceLocation> ids, CreativeModeTab.ItemDisplayParameters params) {
        CollapseSync.layoutChanged();
        RebuildLogFilter.begin();
        try {
            for (ResourceLocation id : ids) {
                CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
                if (tab == null) {
                    continue;
                }
                try {
                    ensureContentsEventCanFire(id);
                    ModernFixCompat.clearMemoizedParams(tab);
                    tab.buildContents(params);
                    if (LIVE_RELAYOUT.contains(id) && !FancyTabSections.REGISTERED_TABS.containsKey(id)) {
                        TabSearchIndex.rememberVisibility(tab);
                    }
                    if (tab.getType() == CreativeModeTab.Type.CATEGORY || tab.hasSearchBar()) {
                        dirtySearch.add(tab);
                    }
                } catch (Throwable t) {
                    GuardLog.reportTab(id, tab, t);
                }
            }
        } finally {
            RebuildLogFilter.end();
        }
    }

    // Failed native hosts
    private static void demoteFailedHosts() {
        for (ResourceLocation tabId : NativeRegistry.failedHosts()) {
            if (!MANAGED_PARENTS.remove(tabId)) {
                continue;
            }
            OWN_SECTIONS.remove(tabId);
            CUSTOM_SECTIONS.remove(tabId);
            List<Section<?>> orphans = PENDING.remove(tabId);
            List<ResourceLocation> moved = new ArrayList<>();
            List<ResourceLocation> released = new ArrayList<>();
            if (orphans != null) {
                for (Section<?> orphan : orphans) {
                    ResourceLocation target = Config.parentFor(orphan.id());
                    if (target != null && !target.equals(tabId) && MANAGED_PARENTS.contains(target)) {
                        PENDING.computeIfAbsent(target, k -> new ArrayList<>()).add(orphan);
                        moved.add(orphan.id());
                    } else {
                        AbsorbedTabs.IDS.remove(orphan.id());
                        released.add(orphan.id());
                    }
                }
            }
            GuardLog.report("native-demoted|" + tabId, tabId + " could not be read this time, so CRT leaves it as its "
                    + "own mod draws it; sections routed there went to their next hub " + moved
                    + " or back to their own tab " + released);
        }
    }

    private static void promoteRowHost(ResourceLocation tabId, Set<ResourceLocation> touchedParents) {
        if (AbsorbedTabs.IDS.remove(tabId)) {
            for (List<Section<?>> sections : PENDING.values()) {
                sections.removeIf(section -> tabId.equals(section.id()));
            }
        }
        SELF_BUILT_HUBS.add(tabId);
        MANAGED_PARENTS.add(tabId);
        touchedParents.add(tabId);
    }

    // Reading self-built tabs from live contents
    private static void discoverNativeHubs(Set<ResourceLocation> touchedParents) {
        List<ResourceLocation> promoted = new ArrayList<>();
        List<ResourceLocation> folded = new ArrayList<>();
        for (ResourceLocation tabId : BuiltInRegistries.CREATIVE_MODE_TAB.keySet()) {
            if (!SELF_BUILT_HUBS.contains(tabId) && !FOREIGN_FTS_TABS.contains(tabId)
                    && NativeRegistry.hasSectionRows(tabId) && !Config.isForceExcluded(tabId)
                    && !AddonDetection.foldsOnRequest(tabId) && !tabId.equals(NativeRegistry.simulatedHubId())) {
                promoteRowHost(tabId, touchedParents);
                continue;
            }
            if (REPORTED_THIS_PASS.contains(tabId)) {
                continue;
            }
            if (FOREIGN_FTS_TABS.contains(tabId) && !MANAGED_PARENTS.contains(tabId)
                    && !Config.isAskedForByName(tabId)) {
                continue;
            }
            boolean known = SELF_BUILT_HUBS.contains(tabId);
            if (MANAGED_PARENTS.contains(tabId) && !known) {
                continue;
            }
            if (!known) {
                candidatesSeen++;
                SkipRule skipRule = AddonDetection.skipRule(tabId);
                if (skipRule != null) {
                    noteSkip(skipRule, tabId);
                    continue;
                }
            }

            // Read the tab's live sections
            Section<?> section;
            try {
                section = sectionFromLiveTab(tabId);
            } catch (Throwable t) {
                GuardLog.report(tabId + " builds its own tab contents and reading them back threw; leaving it alone",
                        t);
                continue;
            }
            if (section == null || isEmptySection(section)) {
                continue;
            }
            RECOVERED_TABS.add(tabId);

            if (Config.isAskedForByName(tabId)) {
                ResourceLocation parent = Config.parentFor(tabId);
                if (parent == null || !MANAGED_PARENTS.contains(parent)) {
                    LOGGER.debug("[CRT] {} would fold into {}, which is not a tab we organize, so it stays where "
                            + "it is", tabId, parent);
                    continue;
                }
                SELF_BUILT_HUBS.remove(tabId);
                MANAGED_PARENTS.remove(tabId);
                PENDING.computeIfAbsent(parent, k -> new ArrayList<>()).add(section);
                AbsorbedTabs.IDS.add(tabId);
                folded.add(tabId);
                LOGGER.debug("[CRT] folding {} into {} from its live contents, because it was asked for by name",
                        tabId, parent);
                continue;
            }

            SELF_BUILT_HUBS.add(tabId);
            MANAGED_PARENTS.add(tabId);
            touchedParents.add(tabId);
            OWN_SECTIONS.put(tabId, section);
            if (!known) {
                promoted.add(tabId);
            }
        }

        // Log what changed
        if (!promoted.isEmpty()) {
            LOGGER.debug("[CRT] {} tab(s) build their own contents, so they keep their own tab and take a section "
                    + "of ours there instead of being folded in: {}", promoted.size(), promoted);
        }
        if (!folded.isEmpty()) {
            LOGGER.debug("[CRT] {} tab(s) never fired a contents event but were asked for by name; read their "
                    + "sections off the live tab instead: {}", folded.size(), folded);
        }
    }

    // Section helpers
    private static boolean isEmptySection(Section<?> section) {
        if (section instanceof CrtSection) {
            return section.items().getStacks().isEmpty();
        }
        return ForeignSections.stacksOf(section).isEmpty();
    }

    private static boolean addSection(ResourceLocation parent, Section<?> section) {
        if (isEmptySection(section)) {
            EMPTY_SECTIONS.add(section.id());
            return false;
        }
        FancyTabSections.addSection(parent, section);
        return true;
    }

    // Diagnostic logging
    private static void logEmptySections() {
        if (EMPTY_SECTIONS.isEmpty()) {
            return;
        }
        LOGGER.debug("[CRT] {} tab(s) had no items to show, so they were left out rather than given a banner with "
                + "no rows under it (each one costs every banner below it a row of alignment): {}",
                EMPTY_SECTIONS.size(), EMPTY_SECTIONS);
    }

    private static void logAbortedDispatches() {
        if (ABORTED_DISPATCHES.size() <= 1) {
            return;
        }
        List<ResourceLocation> examples = ABORTED_DISPATCHES.stream().limit(ABORTED_DISPATCH_EXAMPLES).toList();
        LOGGER.debug("[CRT] {} tab(s) had their contents event aborted by another mod's listener before it reached "
                + "us, so they were captured directly instead: {}{}", ABORTED_DISPATCHES.size(), examples,
                ABORTED_DISPATCHES.size() > examples.size() ? " (+more)" : "");
    }

    // Diagnostic accessors
    public static Set<ResourceLocation> abortedDispatches() {
        return Collections.unmodifiableSet(ABORTED_DISPATCHES);
    }

    public static Set<ResourceLocation> emptySections() {
        return Collections.unmodifiableSet(EMPTY_SECTIONS);
    }

    public static Set<ResourceLocation> selfBuiltHubs() {
        return Collections.unmodifiableSet(SELF_BUILT_HUBS);
    }

    public static Map<SkipRule, List<ResourceLocation>> skipExamples() {
        return Collections.unmodifiableMap(SKIP_EXAMPLES);
    }

    public static int candidatesConsidered() {
        return candidatesSeen;
    }

    // Skip tracking
    private static void noteSkip(SkipRule rule, ResourceLocation tabId) {
        List<ResourceLocation> examples = SKIP_EXAMPLES.computeIfAbsent(rule, k -> new ArrayList<>());
        if (examples.size() < SKIP_EXAMPLES_PER_REASON) {
            examples.add(tabId);
        }
    }

    private static void logSkipDiagnostics() {
        if (SKIP_EXAMPLES.isEmpty()) {
            return;
        }
        int skipped = SKIP_EXAMPLES.values().stream().mapToInt(List::size).sum();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<SkipRule, List<ResourceLocation>> e : SKIP_EXAMPLES.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append(e.getKey().name()).append(' ').append(e.getValue());
            if (e.getValue().size() >= SKIP_EXAMPLES_PER_REASON) {
                sb.append(" (+more, capped at ").append(SKIP_EXAMPLES_PER_REASON).append(" examples)");
            }
        }
        LOGGER.debug("[CRT] {} candidate tab(s) considered, at least {} skipped: {}", candidatesSeen, skipped, sb);
    }

    // Forcing tab rebuilds
    private static void ensureContentsEventCanFire(ResourceLocation id) {
        if (id == null || !needsCapture(id)) {
            return;
        }
        if (FancyTabSections.REGISTERED_TABS.containsKey(id)) {
            LOGGER.debug("[CRT] {} was registered with FancyTabSections again mid-pass, which would have "
                    + "suppressed its contents event; dropping it so the tab can report itself", id);
            dropParentSections(id);
        }
    }

    private static boolean needsCapture(ResourceLocation id) {
        if (ForeignSections.hasSnapshot(id)) {
            return false;
        }
        return collecting ? MANAGED_PARENTS.contains(id) : LIVE_RELAYOUT.contains(id);
    }

    private static void forceRebuild(CreativeModeTab.ItemDisplayParameters params) {
        List<CreativeModeTab> order = new ArrayList<>();
        List<CreativeModeTab> deferredParents = new ArrayList<>();
        List<CreativeModeTab> nonCategory = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                if (tab != CreativeModeTabs.searchTab()) {
                    nonCategory.add(tab);
                }
            } else if (MANAGED_PARENTS.contains(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab))) {
                deferredParents.add(tab);
            } else {
                order.add(tab);
            }
        }
        order.addAll(deferredParents);
        order.addAll(nonCategory);

        int completed = 0;
        RebuildLogFilter.begin();
        try {
            for (CreativeModeTab tab : order) {
                ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                try {
                    ensureContentsEventCanFire(id);
                    BuildCreativeModeTabContentsEvent capture = ClientRegistries.takeCapture(tab, params);
                    if (capture != null && id != null && !MANAGED_PARENTS.contains(id)
                            && !FOREIGN_FTS_TABS.contains(id) && !FancyTabSections.REGISTERED_TABS.containsKey(id)
                            && TabLayoutStore.byId(id) == null) {
                        collectTab(capture, id);
                    } else {
                        ModernFixCompat.clearMemoizedParams(tab);
                        tab.buildContents(params);
                    }
                    if (id != null && MANAGED_PARENTS.contains(id) && REPORTED_THIS_PASS.contains(id)
                            && !FancyTabSections.REGISTERED_TABS.containsKey(id)) {
                        TabSearchIndex.rememberVisibility(tab);
                    }
                    completed++;
                } catch (Throwable t) {
                    GuardLog.reportTab(id, tab, t);
                }
            }
            LOGGER.debug("[CRT] forceRebuild: {}/{} tab(s) completed without throwing", completed, order.size());
            CreativeModeTabsAccessor.setCachedParameters(params);
        } finally {
            RebuildLogFilter.end();
        }
    }

    private static final Set<CreativeModeTab> dirtySearch = new LinkedHashSet<>();

    public static void flushSearch() {
        if (!dirtySearch.isEmpty()) {
            publishSearch(ClientRegistries.displayParams(), false);
        }
    }

    public static void resetSearch() {
        dirtySearch.clear();
        TabSearchIndex.clearVisibility();
        lastSeenEvent = null;
        lastReconciledTab = null;
    }

    private static void publishSearch(CreativeModeTab.ItemDisplayParameters params, boolean full) {
        long start = PerfLog.start();
        CreativeModeTab global = CreativeModeTabs.searchTab();
        Set<CreativeModeTab> affected = new LinkedHashSet<>(dirtySearch);
        dirtySearch.clear();
        try {
            ModernFixCompat.clearMemoizedParams(global);
            global.buildContents(params);
        } catch (Throwable t) {
            GuardLog.report("could not rebuild creative search results", t);
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return;
        }
        affected.add(global);
        int count = 0;
        for (CreativeModeTab tab : full ? CreativeModeTabs.allTabs() : affected) {
            if (!tab.hasSearchBar()) {
                continue;
            }
            try {
                List<ItemStack> items = List.copyOf(tab.getDisplayItems());
                connection.searchTrees().updateCreativeTooltips(params.holders(), items,
                        CreativeModeTabSearchRegistry.getNameSearchKey(tab));
                connection.searchTrees().updateCreativeTags(items, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
                count += items.size();
            } catch (RuntimeException | LinkageError e) {
                GuardLog.report("could not refresh a creative search bar", e);
            }
            LoadingWork.pulse();
        }
        PerfLog.end("refreshSearchTrees", start, count);
    }

    // Public refresh entry points
    public static void refreshTabLayout(CreativeModeTab.ItemDisplayParameters params) {
        refreshTabLayout(params, null);
    }

    public static void refreshTabLayout(CreativeModeTab.ItemDisplayParameters params, ResourceLocation alsoRebuild) {
        if (HubHosts.settle() && params != null && organize(params)) {
            if (alsoRebuild != null && !MANAGED_PARENTS.contains(alsoRebuild)) {
                rebuildTabs(Set.of(alsoRebuild), params);
                refreshOpenCreativeScreen();
            }
            return;
        }
        if (AutoCombines.refresh(params)) {
            if (alsoRebuild != null && !MANAGED_PARENTS.contains(alsoRebuild)) {
                rebuildTabs(Set.of(alsoRebuild), params);
                refreshOpenCreativeScreen();
            }
            return;
        }
        long perfStart = PerfLog.start();
        syncForeignTabs(params);
        Set<ResourceLocation> ids = MANAGED_PARENTS;
        if (alsoRebuild != null && !MANAGED_PARENTS.contains(alsoRebuild)) {
            ids = new HashSet<>(MANAGED_PARENTS);
            ids.add(alsoRebuild);
        }
        relayoutComposites(ids, params);
        rebuildTabs(ids, params);
        reconcileAgainstLiveTab(params);
        refreshOpenCreativeScreen();
        BannerRenderer.CURRENT_TAB = null;
        ForeignSections.invalidate();
        NativeItemsStore.flush();
        PerfLog.end("refreshTabLayout", perfStart, PerfLog::registeredItems);
        GridInvariants.check("refreshTabLayout");
    }

    public static void rebuildTab(CreativeModeTab.ItemDisplayParameters params, ResourceLocation tabId) {
        if (tabId != null && params != null) {
            rebuildTabs(Set.of(tabId), params);
        }
    }

    public static void refreshTabRows(CreativeModeTab.ItemDisplayParameters params, ResourceLocation tabId) {
        if (tabId == null || params == null) {
            return;
        }
        long perfStart = PerfLog.start();
        Set<ResourceLocation> ids = Set.of(tabId);
        relayoutComposites(ids, params);
        rebuildTabs(ids, params);
        lastReconciledTab = null;
        BannerRenderer.CURRENT_TAB = null;
        refreshOpenCreativeScreen();
        PerfLog.end("refreshTabRows", perfStart, PerfLog::registeredItems);
        GridInvariants.check("refreshTabRows");
    }

    // Open creative screen refresh
    private static void refreshOpenCreativeScreen() {
        if (!(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        CreativeModeTab selected = CreativeModeInventoryScreenAccessor.getSelectedTab();
        if (selected == null || selected.getDisplayItems() == null) {
            return;
        }
        lastReconciledTab = null;
        long perfStart = PerfLog.start();
        ((CreativeModeInventoryScreenAccessor) screen)
                .invokeRefreshCurrentTabContents(selected.getDisplayItems());
        PerfLog.end("refreshOpenCreativeScreen", perfStart, selected.getDisplayItems().size());
    }

    // Relayout of composite tabs
    private static void relayoutComposites(Collection<ResourceLocation> ids,
            CreativeModeTab.ItemDisplayParameters params) {
        Map<ResourceLocation, List<Section<?>>> imported = importedHostSections();
        settleHostSections(imported);

        // Find tabs that need a relayout
        List<ResourceLocation> composites = new ArrayList<>();
        for (ResourceLocation id : ids) {
            if (MANAGED_PARENTS.contains(id) && NativeRegistry.host(id) != null) {
                relayoutHost(id, imported);
                continue;
            }
            TabLayout layout = TabLayoutStore.byId(id);
            if (layout != null && !layout.isCustom() && layout.sectionCount() > 0
                    && NativeRegistry.host(id) == null && !NativeRegistry.captureFailed(id)
                    && !ForeignSections.hasSnapshot(id)) {
                composites.add(id);
            }
        }
        if (composites.isEmpty()) {
            return;
        }

        // Rebuild the composite tabs
        LIVE_SECTIONS.clear();
        LIVE_RELAYOUT.addAll(composites);
        Map<ResourceLocation, List<Section<?>>> previous = new LinkedHashMap<>();
        for (ResourceLocation parent : composites) {
            List<Section<?>> existing = FancyTabSections.REGISTERED_TABS.get(parent);
            if (existing != null) {
                previous.put(parent, new ArrayList<>(existing));
            }
            dropParentSections(parent);
        }
        try {
            rebuildTabs(composites, params);
        } finally {
            LIVE_RELAYOUT.clear();
        }

        // Re-add the derived sections
        for (ResourceLocation parent : composites) {
            List<Section<?>> sections = LIVE_SECTIONS.get(parent);
            if (sections == null || sections.isEmpty()) {
                List<Section<?>> restore = previous.get(parent);
                if (restore != null) {
                    LOGGER.warn("[CRT] could not re-derive sections for {}; keeping the previous ones", parent);
                    for (Section<?> section : restore) {
                        addSection(parent, section);
                    }
                }
                continue;
            }
            Set<ResourceLocation> covered = new HashSet<>();
            for (Section<?> section : sections) {
                addSection(parent, section);
                covered.add(section.id());
            }
            for (Section<?> addon : orderedById(withImported(PENDING.getOrDefault(parent, List.of()),
                    imported.get(parent)))) {
                if (!covered.contains(addon.id())) {
                    addSection(parent, addon);
                }
            }
        }
        LIVE_SECTIONS.clear();
    }

    // Native host relayout
    private static void relayoutHost(ResourceLocation parent, Map<ResourceLocation, List<Section<?>>> imported) {
        NativeRegistry.NativeHost host = NativeRegistry.host(parent);
        if (host == null) {
            return;
        }
        List<Section<?>> live = FancyTabSections.REGISTERED_TABS.get(parent);
        if (live != null && host.kind() == NativeRegistry.HostKind.FOREIGN) {
            ForeignSections.remember(parent, live, true);
        }
        List<Section<?>> source = live != null ? new ArrayList<>(live) : PENDING.getOrDefault(parent, List.of());
        List<Section<?>> incoming = new ArrayList<>();
        for (Section<?> section : source) {
            ResourceLocation id = section.id();
            if (!(section instanceof CrtSection) || id == null || id.equals(parent)
                    || NativeRegistry.isNativeSection(id) || TabLayout.ownerOfSectionId(id) != null) {
                continue;
            }
            incoming.add(section);
        }
        dropParentSections(parent);
        addNativeHost(parent, host, withImported(incoming, imported.get(parent)));
    }

    // Imported host sections
    private static List<Section<?>> withImported(List<Section<?>> addons, List<Section<?>> imported) {
        if (imported == null || imported.isEmpty()) {
            return addons;
        }
        List<Section<?>> out = new ArrayList<>(addons);
        Set<ResourceLocation> ids = new HashSet<>();
        for (Section<?> addon : addons) {
            ids.add(addon.id());
        }
        for (Section<?> section : imported) {
            if (ids.add(section.id())) {
                out.add(section);
            }
        }
        return out;
    }

    private static Map<ResourceLocation, List<Section<?>>> importedHostSections() {
        Map<ResourceLocation, List<Section<?>>> out = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : importedHostIds().entrySet()) {
            List<Section<?>> sections = new ArrayList<>();
            for (ResourceLocation id : e.getValue()) {
                NativeRegistry.NativeSection section = NativeRegistry.section(id);
                if (section != null) {
                    sections.add(hostSection(section));
                }
            }
            out.put(e.getKey(), sections);
        }
        return out;
    }

    private static Map<ResourceLocation, List<ResourceLocation>> importedHostIds() {
        Map<ResourceLocation, List<ResourceLocation>> byHost = new LinkedHashMap<>();
        for (NativeRegistry.NativeHost host : NativeRegistry.hosts()) {
            if (!MANAGED_PARENTS.contains(host.tabId())) {
                continue;
            }
            List<ResourceLocation> ids = new ArrayList<>();
            for (NativeRegistry.NativeSection section : sortedSections(host)) {
                ids.add(section.id());
            }
            byHost.put(host.tabId(), ids);
        }
        return HostAssembly.imports(byHost, ReTabbed::hostRoute, MANAGED_PARENTS::contains,
                Config::isForceExcluded);
    }

    // Settling host sections
    private static void settleHostSections(Map<ResourceLocation, List<Section<?>>> imported) {
        for (ResourceLocation parent : new ArrayList<>(FancyTabSections.REGISTERED_TABS.keySet())) {
            if (!MANAGED_PARENTS.contains(parent) || NativeRegistry.host(parent) != null) {
                continue;
            }
            List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
            if (sections == null) {
                continue;
            }
            List<Section<?>> kept = new ArrayList<>(sections.size());
            for (Section<?> section : sections) {
                if (!hostSectionElsewhere(section.id(), parent)) {
                    kept.add(section);
                }
            }
            if (kept.isEmpty()) {
                FancyTabSections.REGISTERED_TABS.remove(parent);
            } else if (kept.size() != sections.size()) {
                FancyTabSections.REGISTERED_TABS.put(parent, kept);
            }
        }
        for (Map.Entry<ResourceLocation, List<Section<?>>> e : imported.entrySet()) {
            ResourceLocation target = e.getKey();
            if (NativeRegistry.host(target) != null) {
                continue;
            }
            for (Section<?> section : e.getValue()) {
                if (!target.equals(LiveColors.findParent(section.id()))) {
                    LiveColors.remove(section.id());
                    addSection(target, section);
                }
            }
        }
    }

    // Host section placement
    private static boolean hostSectionElsewhere(ResourceLocation sectionId, ResourceLocation parent) {
        if (!NativeRegistry.isNativeSection(sectionId) || BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(sectionId)) {
            return false;
        }
        return !parent.equals(placementOf(sectionId));
    }

    public static ResourceLocation placementOf(ResourceLocation sectionId) {
        ResourceLocation host = NativeRegistry.hostOf(sectionId);
        if (host == null || !MANAGED_PARENTS.contains(host)) {
            return null;
        }
        return HostAssembly.placementOf(sectionId, host, ReTabbed::hostRoute, MANAGED_PARENTS::contains,
                Config::isForceExcluded);
    }

    private static ResourceLocation hostRoute(ResourceLocation sectionId) {
        if (sectionId == null || BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(sectionId)) {
            return null;
        }
        return HubHosts.resolve(Config.explicitRouteFor(sectionId));
    }

    // Host tab queries
    public static ResourceLocation hostTabOf(ResourceLocation sectionId) {
        if (sectionId == null) {
            return null;
        }
        ResourceLocation host = NativeRegistry.hostOf(sectionId);
        return host != null ? host : ForeignSections.ownerOf(sectionId);
    }

    public static boolean isHostSection(ResourceLocation sectionId) {
        return sectionId != null && !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(sectionId)
                && hostTabOf(sectionId) != null;
    }

    // Routing sections
    public static void routeSection(ResourceLocation sectionId, ResourceLocation hub) {
        if (sectionId == null || hub == null) {
            return;
        }
        ResourceLocation host = isHostSection(sectionId) ? hostTabOf(sectionId) : null;
        if (host == null) {
            Config.routeTo(sectionId, hub);
        } else if (hub.equals(host)) {
            Config.clearRoute(sectionId);
        } else {
            Config.setRoute(sectionId, hub);
        }
    }

    // Adopting foreign tabs
    public static boolean adoptForeignTab(ResourceLocation tabId) {
        if (!ForeignSections.hasSnapshot(tabId)) {
            return false;
        }
        if (MANAGED_PARENTS.contains(tabId) && NativeRegistry.host(tabId) != null) {
            return true;
        }
        NativeRegistry.NativeHost host = NativeRegistry.adoptForeign(tabId);
        if (host == null) {
            return false;
        }
        MANAGED_PARENTS.add(tabId);
        ForeignSections.invalidate();
        List<Section<?>> live = FancyTabSections.REGISTERED_TABS.get(tabId);
        List<Section<?>> incoming = new ArrayList<>();
        if (live != null) {
            for (Section<?> section : live) {
                if (section instanceof CrtSection && !NativeRegistry.isNativeSection(section.id())) {
                    incoming.add(section);
                }
            }
        }
        dropParentSections(tabId);
        addNativeHost(tabId, host, withImported(incoming, importedHostSections().get(tabId)));
        LOGGER.debug("[CRT] {} lays out its own sections with Fancy Tab Sections; CRT now manages it from the "
                + "sections it had before CRT touched it", tabId);
        return true;
    }

    public static void adoptForeignHostOf(ResourceLocation sectionId) {
        ResourceLocation owner = ForeignSections.ownerOf(sectionId);
        if (owner != null && !MANAGED_PARENTS.contains(owner) && adoptForeignTab(owner)) {
            rebuildTab(ClientRegistries.displayParams(), owner);
        }
    }

    // Releasing and syncing foreign tabs
    private static void releaseForeignTab(ResourceLocation tabId) {
        MANAGED_PARENTS.remove(tabId);
        NativeRegistry.dropForeign(tabId);
        restoreForeign(tabId);
        ForeignSections.invalidate();
    }

    private static void syncForeignTabs(CreativeModeTab.ItemDisplayParameters params) {
        Set<ResourceLocation> snapshots = ForeignSections.snapshotTabs();
        if (snapshots.isEmpty()) {
            return;
        }
        Set<ResourceLocation> wanted = wantedParents(true);
        List<ResourceLocation> changed = new ArrayList<>();
        for (ResourceLocation tabId : snapshots) {
            boolean managed = MANAGED_PARENTS.contains(tabId);
            boolean hosted = NativeRegistry.host(tabId) != null;
            if (wanted.contains(tabId) || (managed && !hosted)) {
                if (!(managed && hosted) && adoptForeignTab(tabId)) {
                    changed.add(tabId);
                }
            } else if (managed || hosted) {
                releaseForeignTab(tabId);
                changed.add(tabId);
            }
        }
        if (!changed.isEmpty() && params != null) {
            rebuildTabs(changed, params);
        }
    }

    // Restoring foreign sections
    public static void restoreForeign(ResourceLocation tabId) {
        restoreForeign(tabId, id -> true, section -> true);
    }

    private static void restoreForeign(ResourceLocation tabId, Predicate<ResourceLocation> stays,
            Predicate<Section<?>> hasItems) {
        List<Section<?>> snapshot = ForeignSections.snapshot(tabId);
        if (snapshot == null) {
            return;
        }
        List<Section<?>> restored = HostAssembly.restorable(snapshot, section -> section.id(), stays, hasItems,
                Config::applyOrderStable);
        if (restored.isEmpty()) {
            FancyTabSections.REGISTERED_TABS.remove(tabId);
        } else {
            FancyTabSections.REGISTERED_TABS.put(tabId, new ArrayList<>(restored));
        }
        ForeignSections.invalidate();
    }

    private static void restoreStayingForeign(ResourceLocation tabId) {
        restoreForeign(tabId, sectionId -> staysWithHost(sectionId, tabId),
                section -> !ForeignSections.stacksOf(section).isEmpty());
    }

    public static Set<ResourceLocation> restoreUnmanagedForeign() {
        Set<ResourceLocation> restored = new LinkedHashSet<>();
        for (ResourceLocation tabId : ForeignSections.snapshotTabs()) {
            if (!MANAGED_PARENTS.contains(tabId)) {
                restoreForeign(tabId);
                restored.add(tabId);
            }
        }
        return restored;
    }

    // Section conversion
    public static Section<?> toCrtSection(Section<?> section) {
        if (section == null || section instanceof CrtSection) {
            return section;
        }
        List<ItemStack> stacks = NativeRegistry.itemsOf(section.id());
        if (stacks.isEmpty()) {
            stacks = ForeignSections.stacksOf(section);
        }
        return sectionFromItems(section.id(), stacks, CrtSection.titleOf(section));
    }

    // Dropping sections
    public static void dropParentSections(ResourceLocation parent) {
        if (FancyTabSections.REGISTERED_TABS.remove(parent) != null) {
            ForeignSections.invalidate();
        }
    }

    // Re-applying absorption
    public static void reapplyAbsorption(CreativeModeTab.ItemDisplayParameters params) {
        if (HubHosts.settle() && params != null && organize(params)) {
            return;
        }
        if (AutoCombines.refresh(params)) {
            return;
        }

        Set<ResourceLocation> stillWanted = wantedParents(true);

        Set<ResourceLocation> dropped = new HashSet<>();
        for (ResourceLocation parent : new ArrayList<>(MANAGED_PARENTS)) {
            if (!stillWanted.contains(parent)) {
                MANAGED_PARENTS.remove(parent);
                dropped.add(parent);
                if (ForeignSections.hasSnapshot(parent)) {
                    releaseForeignTab(parent);
                } else if (FOREIGN_FTS_TABS.contains(parent)) {
                    dropOurSections(parent);
                } else {
                    dropParentSections(parent);
                }
            }
        }
        rebuildTabs(dropped, params);

        // Set up the parents still wanted
        MANAGED_PARENTS.addAll(stillWanted);
        ForeignSections.invalidate();
        Map<ResourceLocation, List<Section<?>>> imported = importedHostSections();
        for (ResourceLocation parent : stillWanted) {
            if (ForeignSections.hasSnapshot(parent) && NativeRegistry.host(parent) == null) {
                adoptForeignTab(parent);
                continue;
            }
            NativeRegistry.NativeHost host = NativeRegistry.host(parent);
            if (host != null) {
                relayoutHost(parent, imported);
                continue;
            }
            if (!FancyTabSections.REGISTERED_TABS.containsKey(parent)) {
                Section<?> section = sectionFromLiveTab(parent);
                if (section != null) {
                    addSection(parent, section);
                }
            }
        }
        settleHostSections(imported);

        // Re-place absorbed tabs
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id == null || MANAGED_PARENTS.contains(id)) {
                continue;
            }
            if (FOREIGN_FTS_TABS.contains(id) && !Config.isAskedForByName(id)) {
                continue;
            }
            if (NativeRegistry.captureFailed(id)
                    || (NativeRegistry.isNativeSection(id) && NativeRegistry.host(id) == null)) {
                continue;
            }
            ResourceLocation currentParent = LiveColors.findParent(id);
            if (!AddonDetection.isAbsorbTarget(id)) {
                if (currentParent != null) {
                    LiveColors.remove(id);
                }
                AbsorbedTabs.IDS.remove(id);
                continue;
            }
            ResourceLocation desiredParent = Config.parentFor(id);
            if (currentParent == null) {
                Section<?> section = sectionFromLiveTab(id);
                if (section != null) {
                    addSection(desiredParent, section);
                }
            } else if (!currentParent.equals(desiredParent)) {
                LiveColors.moveToParent(id, desiredParent);
            }
            AbsorbedTabs.IDS.add(id);
        }

        // Rebuild and refresh
        Set<ResourceLocation> toRebuild = new HashSet<>(stillWanted);
        toRebuild.addAll(dropped);
        rebuildTabs(toRebuild, params);
        reconcileAgainstLiveTab(params);
        resetCreativeScrollIfOpen();
        fixSelectedTab();
        EmiPlusPlusCompat.refreshTabs();
    }

    // Native host sections
    private static List<NativeRegistry.NativeSection> sortedSections(NativeRegistry.NativeHost host) {
        List<NativeRegistry.NativeSection> natives = new ArrayList<>(host.sections());
        natives.sort(java.util.Comparator.comparingInt(NativeRegistry.NativeSection::priority)
                .thenComparing(section -> section.id().toString()));
        return natives;
    }

    private static boolean staysWithHost(ResourceLocation sectionId, ResourceLocation host) {
        return HostAssembly.staysWithHost(sectionId, host, ReTabbed::hostRoute, MANAGED_PARENTS::contains,
                Config::isForceExcluded);
    }

    private static Section<?> hostSection(NativeRegistry.NativeSection section) {
        DeclaredLook declared = DeclaredLooks.of(section.id());
        return sectionFromItems(section.id(), section.items(),
                nativeTitle(section, declared == null ? null : declared.title()));
    }

    // Adding native host sections
    private static void addNativeHost(ResourceLocation parent, NativeRegistry.NativeHost host,
            List<Section<?>> addons) {
        boolean foreign = host.kind() == NativeRegistry.HostKind.FOREIGN;
        if (foreign) {
            dropParentSections(parent);
        }
        TabLayout layout = TabLayoutStore.byId(parent);
        if (layout != null && !layout.isCustom() && layout.sectionCount() > 0) {
            addHostLayout(parent, host, layout, addons);
        } else {
            addHostSections(parent, host, addons);
        }
        if (foreign && !FancyTabSections.REGISTERED_TABS.containsKey(parent)) {
            restoreStayingForeign(parent);
        }
    }

    private static void addHostSections(ResourceLocation parent, NativeRegistry.NativeHost host,
            List<Section<?>> addons) {
        Map<ResourceLocation, Section<?>> byId = new LinkedHashMap<>();
        for (NativeRegistry.NativeSection section : sortedSections(host)) {
            if (!staysWithHost(section.id(), parent)) {
                continue;
            }
            byId.putIfAbsent(section.id(), hostSection(section));
        }
        for (Section<?> addon : orderedById(addons)) {
            if (byId.putIfAbsent(addon.id(), addon) != null && !NativeRegistry.isNativeSection(addon.id())) {
                AbsorbedTabs.IDS.remove(addon.id());
                GuardLog.report("native-collision|" + addon.id(), addon.id() + " shares its id with a section "
                        + parent + " draws itself, so it keeps its own tab instead of folding in there");
            }
        }
        for (ResourceLocation id : Config.applyOrderStable(new ArrayList<>(byId.keySet()))) {
            addSection(parent, byId.get(id));
        }
    }

    private static void addHostLayout(ResourceLocation parent, NativeRegistry.NativeHost host, TabLayout layout,
            List<Section<?>> addons) {
        // Read the saved layout
        Set<ResourceLocation> layoutIds = new HashSet<>();
        Set<String> listed = new HashSet<>(layout.removedSet());
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isSection()) {
                layoutIds.add(layout.sectionIdFor(entry));
            } else if (entry.isItem()) {
                listed.add(entry.item());
            }
        }

        // Split native items into real and lookup-only
        List<NativeRegistry.NativeSection> natives = sortedSections(host);
        List<ItemStack> real = new ArrayList<>();
        List<ItemStack> lookup = new ArrayList<>();
        for (NativeRegistry.NativeSection section : natives) {
            boolean stays = staysWithHost(section.id(), parent);
            if (stays && layoutIds.contains(section.id())) {
                real.addAll(section.items());
            } else {
                lookup.addAll(section.items());
            }
        }
        for (Section<?> addon : addons) {
            lookup.addAll(addon.items().getStacks());
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
        String ownTitle = layout.nameOverride() != null ? layout.nameOverride()
                : tab != null ? SectionCatalog.labelFor(parent, null).getString() : parent.toString();

        // Build groups from the layout
        Set<ResourceLocation> covered = new HashSet<>();
        for (TabLayout.Group group : LayoutApplier.groupsOf(layout, real, ownTitle, lookup)) {
            ResourceLocation sectionId = layout.idForGroup(group);
            if (hostSectionElsewhere(sectionId, parent) || !covered.add(sectionId)) {
                continue;
            }
            DeclaredLook look = DeclaredLooks.of(sectionId);
            Component title = look != null && look.title() != null && look.title().getString().equals(group.title())
                    ? look.title() : Component.literal(group.title());
            Section<?> section = sectionFromItems(sectionId, group.items(), title, true);
            addSection(parent, section);
        }

        // Add host sections the layout leaves out
        List<ResourceLocation> hostIds = new ArrayList<>();
        Map<ResourceLocation, NativeRegistry.NativeSection> byId = new HashMap<>();
        for (NativeRegistry.NativeSection section : natives) {
            hostIds.add(section.id());
            byId.putIfAbsent(section.id(), section);
        }
        for (ResourceLocation id : HostAssembly.uncovered(hostIds, covered, sectionId -> staysWithHost(sectionId,
                parent))) {
            NativeRegistry.NativeSection section = byId.get(id);
            List<ItemStack> unlisted = new ArrayList<>();
            for (ItemStack stack : section.items()) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key == null || !listed.contains(key.toString())) {
                    unlisted.add(stack);
                }
            }
            DeclaredLook declared = DeclaredLooks.of(id);
            if (addSection(parent, sectionFromItems(id, unlisted,
                    nativeTitle(section, declared == null ? null : declared.title())))) {
                covered.add(id);
            }
        }

        // Add the remaining addon sections
        for (Section<?> addon : orderedById(addons)) {
            if (covered.add(addon.id())) {
                addSection(parent, addon);
            }
        }
    }

    // Titles and ordering
    private static Component nativeTitle(NativeRegistry.NativeSection section, Component declared) {
        if (declared != null && !declared.getString().isBlank()) {
            return declared;
        }
        if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(section.id()) || section.items().isEmpty()) {
            return SectionCatalog.labelFor(section.id(), declared);
        }
        Component owner = SectionCatalog.labelFor(section.id(), null);
        return Component.translatable("creativeretabbed.section.untitledNative", owner,
                section.items().get(0).getHoverName());
    }

    private static List<Section<?>> orderedById(List<Section<?>> addons) {
        if (addons.isEmpty()) {
            return addons;
        }
        Map<ResourceLocation, Section<?>> byId = new LinkedHashMap<>();
        for (Section<?> s : addons) {
            byId.put(s.id(), s);
        }
        List<ResourceLocation> ordered = Config.applyOrder(new ArrayList<>(byId.keySet()),
                id -> CrtSection.titleOf(byId.get(id)).getString());
        List<Section<?>> out = new ArrayList<>(ordered.size());
        for (ResourceLocation id : ordered) {
            out.add(byId.get(id));
        }
        return out;
    }

    // Building sections
    private static Section<?> sectionOf(BuildCreativeModeTabContentsEvent event, ResourceLocation id) {
        return sectionFromItems(id, LayoutApplier.displaySlots(id, event.getParentEntries()), baseTitle(event.getTab(), id));
    }

    // Automatic tab names
    private static boolean namingTab;

    public static Component autoTabName(ResourceLocation id) {
        if (namingTab || id == null || !MANAGED_PARENTS.contains(id) || TabLayout.slotOf(id) >= 0) {
            return null;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(id);
        if (sections == null || sections.isEmpty()) {
            return null;
        }
        namingTab = true;
        try {
            Component title = CrtSection.titleOf(sections.get(0));
            return title == null || title.getString().isBlank() ? null : title;
        } finally {
            namingTab = false;
        }
    }

    public static Component unrenamedTabName(ResourceLocation id) {
        Component auto = autoTabName(id);
        return auto != null ? auto : SectionCatalog.labelFor(id, null);
    }

    // Reading sections from live tabs
    public static Component baseTitle(CreativeModeTab tab, ResourceLocation id) {
        return MANAGED_PARENTS.contains(id) ? SectionCatalog.labelFor(id, null) : tab.getDisplayName();
    }

    public static Section<?> sectionFromLiveTab(ResourceLocation id) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null) {
            if (UNKNOWN_TABS_REPORTED.add(id)) {
                LOGGER.warn("[CRT] config references unknown creative tab {}; skipping its section", id);
            }
            return null;
        }
        List<Section<?>> foreign = ForeignSections.snapshot(id);
        if (foreign == null && FOREIGN_FTS_TABS.contains(id)) {
            foreign = FancyTabSections.REGISTERED_TABS.get(id);
        }
        if (foreign != null && !foreign.isEmpty()) {
            List<List<ItemStack>> parts = new ArrayList<>(foreign.size());
            for (Section<?> section : foreign) {
                if (!(section instanceof CrtSection)) {
                    parts.add(ForeignSections.stacksOf(section));
                }
            }
            return sectionFromItems(id, SectionItems.flatten(parts, ItemStack::isEmpty), baseTitle(tab, id));
        }
        return sectionFromItems(id, tab.getDisplayItems(), baseTitle(tab, id));
    }

    // Foreign Fancy Tab Sections tabs
    private static final Set<ResourceLocation> FOREIGN_FTS_TABS = ConcurrentHashMap.newKeySet();

    public static boolean isForeignFtsTab(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        if (FOREIGN_FTS_TABS.contains(id)) {
            return true;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(id);
        if (sections != null) {
            for (Section<?> section : sections) {
                if (!(section instanceof CrtSection)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void noteForeignFtsTabs(Set<ResourceLocation> previouslyManaged) {
        for (Map.Entry<ResourceLocation, List<Section<?>>> entry : FancyTabSections.REGISTERED_TABS.entrySet()) {
            ResourceLocation tabId = entry.getKey();
            for (Section<?> section : entry.getValue()) {
                if (!(section instanceof CrtSection)) {
                    if (FOREIGN_FTS_TABS.add(tabId)) {
                        LOGGER.debug("[CRT] {} lays out its own sections with Fancy Tab Sections; CRT keeps a copy "
                                + "of them and only takes the tab over when it is edited, made a hub or routed into",
                                tabId);
                    }
                    ForeignSections.remember(tabId, entry.getValue(), previouslyManaged.contains(tabId));
                    break;
                }
            }
        }
    }

    private static void dropOurSections(ResourceLocation parent) {
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(parent);
        if (sections != null) {
            sections.removeIf(section -> section instanceof CrtSection);
            if (sections.isEmpty()) {
                FancyTabSections.REGISTERED_TABS.remove(parent);
            }
        }
    }

    // Releasing tabs
    public static void releaseTab(ResourceLocation tabId) {
        if (ForeignSections.hasSnapshot(tabId)) {
            restoreForeign(tabId);
        } else if (isForeignFtsTab(tabId)) {
            dropOurSections(tabId);
        } else {
            dropParentSections(tabId);
        }
    }

    // Wanted parent tabs
    private static Set<ResourceLocation> wantedParents(boolean includeSelfBuiltAndLayouts) {
        Set<ResourceLocation> wanted = legacyWantedParents(includeSelfBuiltAndLayouts);
        for (ResourceLocation raw : AutoCombines.wantedHubs()) {
            ResourceLocation hub = HubHosts.resolve(raw);
            if (!NativeRegistry.captureFailed(hub) && !Config.isForceExcluded(hub)) {
                wanted.add(hub);
            }
        }
        return wanted;
    }

    private static boolean keepsWhenEmpty(ResourceLocation parent) {
        Set<ResourceLocation> extraMain = Config.extraMainSections();
        for (ResourceLocation id : HubHosts.hubIdsOf(parent)) {
            if (CREATE_BASE.equals(id) || extraMain.contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static Set<ResourceLocation> legacyWantedParents(boolean includeSelfBuiltAndLayouts) {
        // Fixed and configured hubs
        Set<ResourceLocation> wanted = new HashSet<>();
        if (createPresent() && (HubHosts.isMovedKey(CREATE_BASE) || !AddonDetection.foldsOnRequest(CREATE_BASE))) {
            wanted.add(CREATE_BASE);
        }
        wanted.addAll(Config.allRouteTargets());
        wanted.addAll(Config.extraMainSections());
        wanted.addAll(AddonGroups.hubs());

        // Self-built and layout hubs
        if (includeSelfBuiltAndLayouts) {
            for (ResourceLocation selfBuilt : SELF_BUILT_HUBS) {
                if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(selfBuilt)) {
                    wanted.add(selfBuilt);
                }
            }
            for (TabLayout layout : TabLayoutStore.all()) {
                if (layout.sectionCount() > 0) {
                    wanted.add(layout.id());
                }
            }
        }

        // Simulated and foreign hubs
        ResourceLocation simulatedHub = NativeRegistry.simulatedHubId();
        if (simulatedHub != null && !AddonDetection.foldsOnRequest(simulatedHub)) {
            wanted.add(simulatedHub);
        }
        for (ResourceLocation foreign : ForeignSections.snapshotTabs()) {
            List<ResourceLocation> ids = new ArrayList<>();
            for (Section<?> section : ForeignSections.snapshot(foreign)) {
                ids.add(section.id());
            }
            if (HostAssembly.wantsManaging(ids, ReTabbed::hostRoute, Config::isForceExcluded)) {
                wanted.add(foreign);
            }
        }

        // Resolve moved hosts
        Set<ResourceLocation> resolved = new HashSet<>();
        for (ResourceLocation id : wanted) {
            resolved.add(HubHosts.resolve(id));
        }
        resolved.removeIf(Config::isForceExcluded);
        resolved.removeIf(NativeRegistry::captureFailed);
        return resolved;
    }

    // Layout-driven sections
    private static List<Section<?>> layoutSectionsOf(TabLayout tab, BuildCreativeModeTabContentsEvent event) {
        return layoutSectionsOf(tab, event.getParentEntries(), SectionCatalog.labelFor(tab.id(), null));
    }

    private static List<Section<?>> layoutSectionsOf(TabLayout tab, Collection<ItemStack> parentEntries,
            Component tabDisplayName) {
        String ownTitle = tab.nameOverride() != null
                ? tab.nameOverride()
                : tabDisplayName.getString();
        List<ItemStack> borrowed = new ArrayList<>();
        List<Section<?>> pending = PENDING.get(tab.id());
        if (pending != null) {
            for (Section<?> section : pending) {
                if (section instanceof CrtSection crt) {
                    List<ItemStack> stacks = crt.items().getStacks();
                    if (stacks != null) {
                        borrowed.addAll(stacks);
                    }
                }
            }
        }
        for (ResourceLocation imported : importedHostIds().getOrDefault(tab.id(), List.of())) {
            borrowed.addAll(NativeRegistry.itemsOf(imported));
        }
        List<Section<?>> out = new ArrayList<>();
        for (TabLayout.Group group : LayoutApplier.groupsOf(tab, parentEntries, ownTitle, borrowed)) {
            ResourceLocation sectionId = tab.idForGroup(group);
            if (hostSectionElsewhere(sectionId, tab.id())) {
                continue;
            }
            out.add(sectionFromItems(sectionId, group.items(), Component.literal(group.title())));
        }
        return out;
    }

    // Recovered sections
    private static List<Section<?>> recoveredOwnSections(ResourceLocation parent) {
        List<Section<?>> recovered = new ArrayList<>(recoveredSectionsFor(parent));
        recovered.removeIf(ReTabbed::isEmptySection);
        return recovered;
    }

    private static List<Section<?>> recoveredSectionsFor(ResourceLocation parent) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
        if (tab == null) {
            return List.of();
        }
        List<ItemStack> items = LayoutApplier.stacksOf(nativeItemsOf(parent));
        TabLayout layout = TabLayoutStore.byId(parent);
        if (layout != null && layout.sectionCount() > 0) {
            return layoutSectionsOf(layout, items, SectionCatalog.labelFor(parent, null));
        }
        return List.of(sectionFromItems(parent, items, baseTitle(tab, parent)));
    }

    // Building sections from items
    private static Section<?> sectionFromItems(ResourceLocation id, Collection<ItemStack> items, Component tabDisplayName) {
        return sectionFromItems(id, items, tabDisplayName, false);
    }

    private static Section<?> sectionFromItems(ResourceLocation id, Collection<ItemStack> items,
            Component tabDisplayName, boolean givenTitleWins) {
        ConglomerateOfItems conglomerate = ConglomerateOfItems.create();
        for (ItemStack stack : items) {
            if (stack.isEmpty()) {
                continue;
            }
            conglomerate.add(stack.copy());
        }
        conglomerate.resolveStacks(ClientRegistries.access());
        String nameOverride = Config.sectionNameOverride(id);
        boolean given = givenTitleWins && tabDisplayName != null && !tabDisplayName.getString().isBlank();
        DeclaredLook declared = nameOverride == null && !given ? DeclaredLooks.of(id) : null;
        Component title = nameOverride != null ? Component.literal(nameOverride)
                : declared != null && declared.title() != null ? declared.title() : tabDisplayName;
        ResourceLocation texture = SectionArt.textureFor(id);
        CrtSection section = new CrtSection(id, title, Config.bannerColorFor(id), texture,
                Config.textColorFor(id), conglomerate);
        CollapseSync.restore(section);
        return section;
    }

    // Snapshot for rolling back a failed pass
    private static final class PassSnapshot {
        private final Runnable restoreSearch = TabSearchIndex.snapshotVisibility();
        private final Set<ResourceLocation> managed = new HashSet<>(MANAGED_PARENTS);
        private final Set<ResourceLocation> absorbed = new HashSet<>(AbsorbedTabs.IDS);
        private final Map<ResourceLocation, List<Section<?>>> registered = new LinkedHashMap<>();
        private final Map<ResourceLocation, List<Section<?>>> pending = new LinkedHashMap<>();
        private final Map<ResourceLocation, Section<?>> own = new LinkedHashMap<>(OWN_SECTIONS);
        private final Map<ResourceLocation, List<Section<?>>> custom = new LinkedHashMap<>();
        private final Set<ResourceLocation> empty = new LinkedHashSet<>(EMPTY_SECTIONS);
        private final Set<ResourceLocation> selfBuilt = new HashSet<>(SELF_BUILT_HUBS);

        PassSnapshot() {
            for (Map.Entry<ResourceLocation, List<Section<?>>> e : FancyTabSections.REGISTERED_TABS.entrySet()) {
                registered.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
            for (Map.Entry<ResourceLocation, List<Section<?>>> e : PENDING.entrySet()) {
                pending.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
            for (Map.Entry<ResourceLocation, List<Section<?>>> e : CUSTOM_SECTIONS.entrySet()) {
                custom.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
        }

        // Restoring the snapshot
        void restore(CreativeModeTab.ItemDisplayParameters params) {
            restoreSearch.run();
            Set<ResourceLocation> touched = new HashSet<>(MANAGED_PARENTS);
            touched.addAll(managed);
            MANAGED_PARENTS.clear();
            MANAGED_PARENTS.addAll(managed);
            AbsorbedTabs.IDS.clear();
            AbsorbedTabs.IDS.addAll(absorbed);
            FancyTabSections.REGISTERED_TABS.clear();
            FancyTabSections.REGISTERED_TABS.putAll(registered);
            PENDING.clear();
            PENDING.putAll(pending);
            OWN_SECTIONS.clear();
            OWN_SECTIONS.putAll(own);
            CUSTOM_SECTIONS.clear();
            CUSTOM_SECTIONS.putAll(custom);
            EMPTY_SECTIONS.clear();
            EMPTY_SECTIONS.addAll(empty);
            SELF_BUILT_HUBS.clear();
            SELF_BUILT_HUBS.addAll(selfBuilt);
            ForeignSections.invalidate();
            try {
                if (params != null) {
                    rebuildTabs(touched, params);
                }
            } catch (RuntimeException | LinkageError e) {
                GuardLog.report("could not rebuild the tabs after an unfinished organize pass", e);
            }
            BannerRenderer.CURRENT_TAB = null;
        }
    }

    // Settling the auto plan
    private static boolean settleAutoPlan(Map<ResourceLocation, List<Section<?>>> sectionsBeforePass,
            boolean allowSecond) {
        AutoPlan plan = AutoCombines.passPlan();
        if (plan == null || plan.isEmpty()) {
            return false;
        }
        try {
            // Find hubs that came up empty
            Set<String> unavailable = new LinkedHashSet<>();
            Set<String> demoted = new LinkedHashSet<>();
            boolean again = false;
            if (plan.withLevel()) {
                Set<ResourceLocation> legacy = legacyWantedParents(true);
                for (AutoPlan.Hub hub : plan.hubs()) {
                    ResourceLocation hubId = HubHosts.resolve(ResourceLocation.tryParse(hub.tabId()));
                    if (hub.state() != AutoPlan.HubState.ACTIVE || hubId == null
                            || !MANAGED_PARENTS.contains(hubId) || legacy.contains(hubId)) {
                        continue;
                    }
                    boolean healthy = hubHealthy(hubId, sectionsBeforePass);
                    boolean survivor = false;
                    for (String member : plan.foldMembers(hub.tabId())) {
                        ResourceLocation memberId = ResourceLocation.tryParse(member);
                        if (memberId == null || Config.isForceExcluded(memberId)) {
                            continue;
                        }
                        if (!REPORTED_THIS_PASS.contains(memberId) || !holdsSection(hubId, memberId)) {
                            unavailable.add(member);
                        } else {
                            survivor = true;
                        }
                    }
                    if (healthy && survivor) {
                        continue;
                    }
                    demoted.add(hub.tabId());
                    if (!healthy && allowSecond && canRepick(hub)) {
                        AutoCombines.markDead(hub.tabId());
                        again = true;
                    }
                }
            }

            // Apply the settled plan
            AutoPlan settled = plan.settled(unavailable, demoted);
            AutoCombines.replacePass(settled);

            // Drop demoted hubs
            for (String hubTab : demoted) {
                ResourceLocation hubId = HubHosts.resolve(ResourceLocation.parse(hubTab));
                MANAGED_PARENTS.remove(hubId);
                OWN_SECTIONS.remove(hubId);
                CUSTOM_SECTIONS.remove(hubId);
                List<Section<?>> orphans = PENDING.remove(hubId);
                if (orphans != null) {
                    for (Section<?> orphan : orphans) {
                        AbsorbedTabs.IDS.remove(orphan.id());
                    }
                }
            }

            // Remove sections the plan no longer folds
            for (Map.Entry<ResourceLocation, List<Section<?>>> e : PENDING.entrySet()) {
                ResourceLocation parent = e.getKey();
                e.getValue().removeIf(section -> {
                    ResourceLocation id = section.id();
                    AutoPlan.Verdict verdict = id == null ? null : settled.verdict(id.toString());
                    if (verdict == null || Config.isAskedForByName(id) || LegacyLane.owns(id)) {
                        return false;
                    }
                    if (verdict.isFold() && parent.equals(HubHosts.resolve(ResourceLocation.tryParse(verdict.hub())))) {
                        return false;
                    }
                    AbsorbedTabs.IDS.remove(id);
                    return true;
                });
            }

            // Log demoted hubs
            if (!demoted.isEmpty()) {
                LOGGER.info("[CRT] auto-combines left {} hub(s) alone this time because they had nothing to show{}: {}",
                        demoted.size(), again ? "; trying the next main tab" : "", demoted);
            }
            return again;
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("auto-combines could not check its hubs this time; keeping the plan as built", e);
            return false;
        }
    }

    // Hub health checks
    private static boolean hubHealthy(ResourceLocation hubId,
            Map<ResourceLocation, List<Section<?>>> sectionsBeforePass) {
        Section<?> own = OWN_SECTIONS.get(hubId);
        if (own != null && !isEmptySection(own)) {
            return true;
        }
        List<Section<?>> custom = CUSTOM_SECTIONS.get(hubId);
        if (custom != null) {
            for (Section<?> section : custom) {
                if (!isEmptySection(section)) {
                    return true;
                }
            }
        }
        if (own != null || custom != null) {
            return false;
        }
        if (!recoveredOwnSections(hubId).isEmpty()) {
            return true;
        }
        List<Section<?>> before = sectionsBeforePass.get(hubId);
        return before != null && !before.isEmpty();
    }

    private static boolean holdsSection(ResourceLocation hubId, ResourceLocation memberId) {
        for (Section<?> section : PENDING.getOrDefault(hubId, List.of())) {
            if (memberId.equals(section.id())) {
                return !isEmptySection(section);
            }
        }
        return false;
    }

    private static boolean canRepick(AutoPlan.Hub hub) {
        if (hub.kind() == AutoPlan.HubKind.DISCOVERED) {
            return false;
        }
        if (hub.kind() == AutoPlan.HubKind.CURATED) {
            ProfileSet.Profile profile = FamilyProfiles.get().profile(hub.modId());
            if (profile != null && hub.tabId().equals(profile.hub())) {
                return false;
            }
        }
        for (String candidate : hub.pickCandidates()) {
            if (!candidate.equals(hub.tabId()) && !AutoCombines.deadHubs().contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    // Final auto-combine check
    private static void finalAutoCheck(CreativeModeTab.ItemDisplayParameters params) {
        AutoPlan plan = AutoCombines.passPlan();
        if (plan == null || plan.isEmpty() || !plan.withLevel()) {
            return;
        }
        try {
            // Find hubs with nothing left to show
            Set<String> unavailable = new LinkedHashSet<>();
            Set<String> demoted = new LinkedHashSet<>();
            Set<ResourceLocation> legacy = legacyWantedParents(true);
            for (AutoPlan.Hub hub : plan.hubs()) {
                ResourceLocation hubId = HubHosts.resolve(ResourceLocation.tryParse(hub.tabId()));
                if (hub.state() != AutoPlan.HubState.ACTIVE || hubId == null || !MANAGED_PARENTS.contains(hubId)) {
                    continue;
                }
                for (String member : plan.foldMembers(hub.tabId())) {
                    ResourceLocation memberId = ResourceLocation.tryParse(member);
                    if (memberId != null && EMPTY_SECTIONS.contains(memberId)) {
                        unavailable.add(member);
                        AbsorbedTabs.IDS.remove(memberId);
                    }
                }
                List<Section<?>> shown = FancyTabSections.REGISTERED_TABS.get(hubId);
                if (!legacy.contains(hubId) && (shown == null || shown.isEmpty())) {
                    demoted.add(hub.tabId());
                    MANAGED_PARENTS.remove(hubId);
                    for (String member : plan.foldMembers(hub.tabId())) {
                        ResourceLocation memberId = ResourceLocation.tryParse(member);
                        if (memberId != null) {
                            AbsorbedTabs.IDS.remove(memberId);
                        }
                    }
                }
            }

            // Apply the final plan
            if (unavailable.isEmpty() && demoted.isEmpty()) {
                return;
            }
            AutoCombines.replacePass(plan.settled(unavailable, demoted));
            if (!demoted.isEmpty()) {
                LOGGER.info("[CRT] auto-combines left {} hub(s) alone because every section ended up empty: {}",
                        demoted.size(), demoted);
            }
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("auto-combines could not run its last check; keeping the plan as built", e);
        }
    }

    // Fixing the selected tab
    public static void fixSelectedTab() {
        CreativeModeTab selected = CreativeModeInventoryScreenAccessor.getSelectedTab();
        if (selected == null) {
            return;
        }
        List<CreativeModeTab> visible = CreativeModeTabs.tabs();
        if (visible.isEmpty() || visible.contains(selected)) {
            return;
        }

        // Pick a visible replacement tab
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selected);
        CreativeModeTab target = null;
        AutoPlan.Verdict verdict = id == null ? null : AutoCombines.current().verdict(id.toString());
        ResourceLocation parent = verdict != null && verdict.isFold()
                ? HubHosts.resolve(ResourceLocation.tryParse(verdict.hub()))
                : id == null ? null : LiveColors.findParent(id);
        if (parent != null) {
            CreativeModeTab hub = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
            if (hub != null && visible.contains(hub)) {
                target = hub;
            }
        }
        if (target == null) {
            for (CreativeModeTab tab : visible) {
                if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                    target = tab;
                    break;
                }
            }
        }
        if (target == null) {
            target = visible.get(0);
        }

        // Select the replacement tab
        if (Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen) {
            ((CreativeModeInventoryScreenAccessor) screen).invokeSelectTab(target);
            resetCreativeScrollIfOpen();
        } else {
            CreativeModeInventoryScreenAccessor.setSelectedTab(target);
        }
    }
}
