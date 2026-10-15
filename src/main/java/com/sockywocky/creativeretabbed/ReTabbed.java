package com.sockywocky.creativeretabbed;

import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;

import java.util.function.Function;
import java.util.IdentityHashMap;
import com.sockywocky.creativeretabbed.client.GridInvariants;
import com.sockywocky.creativeretabbed.reconcile.ReconcilePlan;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.CrtSection;
import com.sockywocky.creativeretabbed.client.ClientRegistries;
import com.sockywocky.creativeretabbed.client.LiveColors;
import com.sockywocky.creativeretabbed.client.ShippedBanners;
import com.sockywocky.creativeretabbed.client.simulated.NativeSections;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedHub;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;
import com.sockywocky.creativeretabbed.mixin.CreativeModeTabsAccessor;
import com.sockywocky.creativeretabbed.mixin.ItemPickerMenuAccessor;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(ReTabbed.MODID)
public class ReTabbed {
    public static final String MODID = "creativeretabbed";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation CREATE_BASE = ResourceLocation.fromNamespaceAndPath("create", "base");

    public static final Set<ResourceLocation> MANAGED_PARENTS = ConcurrentHashMap.newKeySet();
    static {
        MANAGED_PARENTS.add(CREATE_BASE);
    }

    public static boolean createPresent() {
        return BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(CREATE_BASE);
    }

    public static ResourceLocation defaultHub() {
        if (createPresent()) {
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

    private static volatile boolean collecting = false;

    private static final Map<ResourceLocation, List<Section<?>>> PENDING = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Section<?>> OWN_SECTIONS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, List<Section<?>>> CUSTOM_SECTIONS = new LinkedHashMap<>();

    private static final Set<ResourceLocation> LIVE_RELAYOUT = new HashSet<>();
    private static final Map<ResourceLocation, List<Section<?>>> LIVE_SECTIONS = new LinkedHashMap<>();

    private static final Map<ResourceLocation, List<String>> NATIVE_ITEMS = new LinkedHashMap<>();

    public static List<String> nativeItemsOf(ResourceLocation tabId) {
        List<String> captured = NATIVE_ITEMS.get(tabId);
        if (captured != null && !captured.isEmpty()) {
            return captured;
        }
        return NativeItemsStore.get(tabId);
    }

    private static void rememberNativeItems(ResourceLocation tabId, List<String> itemIds) {
        NATIVE_ITEMS.put(tabId, itemIds);
        if (Minecraft.getInstance().level != null) {
            NativeItemsStore.put(tabId, itemIds);
        }
    }

    private static final Map<String, List<ResourceLocation>> SKIP_EXAMPLES = new LinkedHashMap<>();
    private static final int SKIP_EXAMPLES_PER_REASON = 10;
    private static final Set<ResourceLocation> RECOVERED_TABS = new HashSet<>();

    private static final Set<ResourceLocation> SELF_BUILT_HUBS = ConcurrentHashMap.newKeySet();

    public static boolean buildsItsOwnContents(ResourceLocation tabId) {
        return SELF_BUILT_HUBS.contains(tabId);
    }
    private static final Set<ResourceLocation> EMPTY_SECTIONS = new LinkedHashSet<>();

    private static int candidatesSeen = 0;


    public ReTabbed(IEventBus modEventBus, ModContainer modContainer) {
        ConfigMigration.run();
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        CustomTabRegistry.register(modEventBus);
        ModSounds.register(modEventBus);
        if (SimulatedSupport.isLoaded()) {
            MANAGED_PARENTS.add(SimulatedSupport.MAIN_TAB);
        }

        modEventBus.addListener(EventPriority.LOWEST, ReTabbed::onBuildTabContents);
    }

    private static int listenerInvocationsThisPass = 0;

    private static BuildCreativeModeTabContentsEvent lastSeenEvent;

    private static final Set<ResourceLocation> REPORTED_THIS_PASS = new HashSet<>();

    public static void recoverAbortedDispatch(Event aborted) {
        if (!(aborted instanceof BuildCreativeModeTabContentsEvent event) || event == lastSeenEvent) {
            return;
        }
        ResourceLocation tabId = event.getTabKey().location();
        LOGGER.warn("[CAO] another mod's listener aborted the contents event for {} before it reached us; "
                + "capturing that tab directly", tabId);
        try {
            onBuildTabContents(event);
        } catch (Throwable t) {
            LOGGER.error("[CAO] failed to capture {} after the aborted dispatch", tabId, t);
        }
    }

    public static void applyLayoutAfterDispatch(Event dispatched) {
        if (!(dispatched instanceof BuildCreativeModeTabContentsEvent event)) {
            return;
        }
        ResourceLocation tabId = event.getTabKey().location();
        try {
            LayoutApplier.apply(event, tabId);
        } catch (Throwable t) {
            LOGGER.error("[CAO] failed to apply the saved layout for {}; leaving that tab as-is", tabId, t);
        }
    }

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
        listenerInvocationsThisPass++;
        REPORTED_THIS_PASS.add(tabId);
        if (SimulatedSupport.isMainTab(tabId)) {
            return;
        }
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
        String skipReason = AddonDetection.skipReason(tabId);
        if (skipReason != null) {
            List<ResourceLocation> examples = SKIP_EXAMPLES.computeIfAbsent(skipReason, k -> new ArrayList<>());
            if (examples.size() < SKIP_EXAMPLES_PER_REASON) {
                examples.add(tabId);
            }
            return;
        }
        ResourceLocation parent = Config.parentFor(tabId);
        PENDING.computeIfAbsent(parent, k -> new ArrayList<>()).add(sectionOf(event, tabId));
        AbsorbedTabs.IDS.add(tabId);
    }

    public static Set<ResourceLocation> selfBuiltHubs() {
        return Set.copyOf(SELF_BUILT_HUBS);
    }

    public static boolean organize(CreativeModeTab.ItemDisplayParameters params) {
        AutoCombines.beginPass();
        try {
            if (!organizeTabs(params)) {
                return false;
            }
            AutoCombines.publish(AutoCombines.passPlan());
            return true;
        } finally {
            AutoCombines.endPass();
        }
    }

    private static boolean organizeTabs(CreativeModeTab.ItemDisplayParameters params) {
        Set<ResourceLocation> previousManagedParents = new HashSet<>(MANAGED_PARENTS);

        MANAGED_PARENTS.clear();
        if (createPresent()) {
            MANAGED_PARENTS.add(CREATE_BASE);
        }
        MANAGED_PARENTS.addAll(Config.allRouteTargets());
        MANAGED_PARENTS.addAll(Config.extraMainSections());
        MANAGED_PARENTS.addAll(AddonGroups.hubs());
        MANAGED_PARENTS.addAll(AutoCombines.wantedHubs());
        for (ResourceLocation selfBuilt : SELF_BUILT_HUBS) {
            if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(selfBuilt)) {
                MANAGED_PARENTS.add(selfBuilt);
            }
        }
        for (TabLayout layout : TabLayoutStore.all()) {
            if (layout.sectionCount() > 0) {
                MANAGED_PARENTS.add(layout.id());
            }
        }
        if (SimulatedSupport.isLoaded()) {
            MANAGED_PARENTS.add(SimulatedSupport.MAIN_TAB);
        }
        MANAGED_PARENTS.removeIf(Config::isForceExcluded);

        Set<ResourceLocation> touchedParents = new HashSet<>(previousManagedParents);
        touchedParents.addAll(MANAGED_PARENTS);
        Map<ResourceLocation, List<Section<?>>> sectionsBeforePass = new LinkedHashMap<>();
        for (ResourceLocation parent : touchedParents) {
            List<Section<?>> existing = FancyTabSections.REGISTERED_TABS.get(parent);
            if (existing != null && !existing.isEmpty()) {
                sectionsBeforePass.put(parent, new ArrayList<>(existing));
            }
            if (SimulatedSupport.isMainTab(parent)) {
                if (MANAGED_PARENTS.contains(parent)) {
                    SimulatedHub.retractAll();
                } else {
                    SimulatedHub.releaseAll();
                }
            } else {
                dropParentSections(parent);
            }
        }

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
        int totalTabs = CreativeModeTabs.allTabs().size();
        LOGGER.info("[CAO] {} tab(s) registered total, {} managed parent(s): {}", totalTabs,
                MANAGED_PARENTS.size(), MANAGED_PARENTS);
        if (PackDefaults.isActive()) {
            LOGGER.info("[CAO] a pack script supplied {}; the player's own config still wins over all of it",
                    PackDefaults.summary());
        }
        collecting = true;
        forceRebuild(params);
        collecting = false;
        LOGGER.info("[CAO] collection pass invoked our listener {} time(s)", listenerInvocationsThisPass);
        List<ResourceLocation> silentParents = new ArrayList<>();
        for (ResourceLocation parent : MANAGED_PARENTS) {
            if (!SimulatedSupport.isMainTab(parent) && !REPORTED_THIS_PASS.contains(parent)) {
                silentParents.add(parent);
            }
        }
        if (!silentParents.isEmpty()) {
            LOGGER.warn("[CAO] these managed parent(s) never fired a contents event, so they can only be "
                    + "rebuilt from their folded-in sections: {}", silentParents);
        }
        if (listenerInvocationsThisPass == 0) {
            LOGGER.warn("[CAO] collection pass captured nothing; will retry");
            return false;
        }

        keepTabsThatNeverReportedAsHubs(touchedParents);
        NativeRegistry.refresh(params);

        int addonCount = 0;
        for (ResourceLocation parent : MANAGED_PARENTS) {
            List<Section<?>> addons = PENDING.getOrDefault(parent, List.of());

            NativeRegistry.NativeHost nativeHost = NativeRegistry.host(parent);
            if (SimulatedSupport.isMainTab(parent) && nativeHost != null) {
                for (NativeRegistry.NativeSection nativeSection : nativeHost.sections()) {
                    ResourceLocation id = nativeSection.id();
                    DeclaredLook look = DeclaredLooks.of(id);
                    Component title = look == null || look.title() == null
                            ? Component.literal(id.getPath()) : look.title();
                    addSection(parent, sectionFromItems(id, nativeSection.items(), title));
                }
                for (Section<?> addon : orderedById(addons)) {
                    addSection(parent, addon);
                }
                addonCount += addons.size();
                continue;
            }
            if (SimulatedSupport.isMainTab(parent)) {
                List<ResourceLocation> ids = new ArrayList<>();
                for (Section<?> addon : orderedById(addons)) {
                    CrtSection cao = (CrtSection) addon;
                    SimulatedHub.inject(cao.id(), cao.title());
                    SimulatedHub.foldItems(cao.id(), cao.items().getStacks());
                    ids.add(cao.id());
                }
                SimulatedHub.reorder(ids);
                NativeSections.adoptAll();
                SimulatedHub.reorder(Config.applyOrderStable(SimulatedHub.orderableInDrawOrder()));
                addonCount += addons.size();
                continue;
            }

            List<Section<?>> customSections = CUSTOM_SECTIONS.get(parent);
            if (addons.isEmpty() && customSections == null && !CREATE_BASE.equals(parent)
                    && !SELF_BUILT_HUBS.contains(parent)
                    && !Config.extraMainSections().contains(parent)) {
                continue;
            }
            Section<?> own = OWN_SECTIONS.get(parent);
            if (customSections == null && own == null) {
                customSections = recoveredSectionsFor(parent);
                if (!customSections.isEmpty()) {
                    LOGGER.warn("[CAO] {} never reported its own contents during the collection pass (its own "
                            + "generator threw); rebuilding its section from {} cached item(s) so the tab keeps "
                            + "its own section", parent, nativeItemsOf(parent).size());
                } else if (sectionsBeforePass.containsKey(parent)) {
                    LOGGER.warn("[CAO] {} never reported its own contents and nothing is cached for it; "
                            + "keeping the sections it already had rather than dropping its own", parent);
                    for (Section<?> section : sectionsBeforePass.get(parent)) {
                        addSection(parent, section);
                    }
                    continue;
                } else {
                    LOGGER.warn("[CAO] {} never reported its own contents during the collection pass; the tab "
                            + "will show its folded-in sections but not its own", parent);
                    customSections = null;
                }
            }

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
                        LOGGER.warn("[CAO] {} is already covered by a custom layout on {}, so its own section "
                                + "was not added", addon.id(), parent);
                    }
                    continue;
                }
                if (addSection(parent, addon) && RECOVERED_TABS.contains(addon.id())) {
                    LOGGER.info("[CAO] added recovered section {} to {}", addon.id(), parent);
                }
            }
            addonCount += addons.size();
        }
        LOGGER.info("[CAO] organized {} Create parent tab(s) with {} absorbed addon section(s): {}",
                MANAGED_PARENTS.size(), addonCount, AbsorbedTabs.IDS);
        logSkipDiagnostics();
        logEmptySections();

        rebuildTabs(touchedParents, params);
        reconcileAgainstLiveTab(params);
        CondensedCreativeSupport.suppressOn(MANAGED_PARENTS);
        refreshSearchTrees(params);
        resetCreativeScrollIfOpen();
        NativeItemsStore.flush();
        Config.finishNativeSeed();
        if (Config.bannerDrawDiagnostics()) {
            for (ResourceLocation recoveredId : RECOVERED_TABS) {
                ResourceLocation parent = Config.parentFor(recoveredId);
                List<Section<?>> finalSections = FancyTabSections.REGISTERED_TABS.get(parent);
                boolean stillThere = finalSections != null
                        && finalSections.stream().anyMatch(s -> recoveredId.equals(s.id()));
                LOGGER.info("[CAO] after the rebuild, {} is {} in {}'s section list ({} section(s) total)",
                        recoveredId, stillThere ? "STILL" : "NO LONGER", parent,
                        finalSections == null ? 0 : finalSections.size());
            }
        }
        return true;
    }

    private static void reconcileAgainstLiveTab(CreativeModeTab.ItemDisplayParameters params) {
        reconcileAgainstLiveTab(params, null);
    }

    private static void reconcileAgainstLiveTab(CreativeModeTab.ItemDisplayParameters params, ResourceLocation only) {
        boolean current = builtUnderCurrentParams(params);
        Map<ResourceLocation, ReconcilePlan.Result<ItemStack>> changed = new LinkedHashMap<>();
        List<ResourceLocation> emptied = new ArrayList<>();

        // Plan changes for each managed parent
        for (ResourceLocation parent : MANAGED_PARENTS) {
            if (only != null && !only.equals(parent)) {
                continue;
            }
            if (SimulatedSupport.isMainTab(parent)) {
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
            if (!result.changed()) {
                continue;
            }
            applyReconcile(parent, snapshot, result, emptied);
            changed.put(parent, result);
        }

        // Log and rebuild changed tabs
        if (changed.isEmpty()) {
            return;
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
    }

    // Reconcile helpers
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
        rebuildTabs(rebuild, params);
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
                || FancyTabSections.REGISTERED_TABS.containsKey(sectionId)) {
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

    private static void resetCreativeScrollIfOpen() {
        if (!(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        ((CreativeModeInventoryScreenAccessor) screen).setScrollOffs(0f);
        if (screen.getMenu() instanceof ItemPickerMenuAccessor menu) {
            menu.invokeScrollTo(0f);
        }
    }

    private static void rebuildTabs(Collection<ResourceLocation> ids, CreativeModeTab.ItemDisplayParameters params) {
        for (ResourceLocation id : ids) {
            CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
            if (tab == null) {
                continue;
            }
            try {
                ensureContentsEventCanFire(id);
                ModernFixCompat.clearMemoizedParams(tab);
                tab.buildContents(params);
            } catch (Throwable t) {
                LOGGER.error("[CAO] creative tab {} threw while rebuilding its contents; leaving it as-is", id, t);
            }
        }
    }

    private static void keepTabsThatNeverReportedAsHubs(Set<ResourceLocation> touchedParents) {
        List<ResourceLocation> promoted = new ArrayList<>();
        List<ResourceLocation> folded = new ArrayList<>();
        for (ResourceLocation tabId : BuiltInRegistries.CREATIVE_MODE_TAB.keySet()) {
            if (REPORTED_THIS_PASS.contains(tabId) || SimulatedSupport.isMainTab(tabId)) {
                continue;
            }
            boolean known = SELF_BUILT_HUBS.contains(tabId);
            if (MANAGED_PARENTS.contains(tabId) && !known) {
                continue;
            }
            if (!known) {
                candidatesSeen++;
                String skipReason = AddonDetection.skipReason(tabId);
                if (skipReason != null) {
                    SKIP_EXAMPLES.computeIfAbsent(skipReason, k -> new ArrayList<>());
                    List<ResourceLocation> examples = SKIP_EXAMPLES.get(skipReason);
                    if (examples.size() < SKIP_EXAMPLES_PER_REASON) {
                        examples.add(tabId);
                    }
                    continue;
                }
            }
            Section<?> section;
            try {
                section = sectionFromLiveTab(tabId);
            } catch (Throwable t) {
                LOGGER.warn("[CAO] {} builds its own tab contents and reading them back threw; leaving it alone",
                        tabId, t);
                continue;
            }
            if (section == null || isEmptySection(section)) {
                continue;
            }
            RECOVERED_TABS.add(tabId);
            if (Config.isAskedForByName(tabId)) {
                ResourceLocation parent = Config.parentFor(tabId);
                if (parent == null || !MANAGED_PARENTS.contains(parent)) {
                    LOGGER.warn("[CAO] {} would fold into {}, which is not a tab we organize, so it stays where "
                            + "it is", tabId, parent);
                    continue;
                }
                SELF_BUILT_HUBS.remove(tabId);
                MANAGED_PARENTS.remove(tabId);
                PENDING.computeIfAbsent(parent, k -> new ArrayList<>()).add(section);
                AbsorbedTabs.IDS.add(tabId);
                folded.add(tabId);
                LOGGER.info("[CAO] folding {} into {} from its live contents, because it was asked for by name",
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
        if (!promoted.isEmpty()) {
            LOGGER.info("[CAO] {} tab(s) build their own contents, so they keep their own tab and take a section "
                    + "of ours there instead of being folded in: {}", promoted.size(), promoted);
        }
        if (!folded.isEmpty()) {
            LOGGER.info("[CAO] {} tab(s) never fired a contents event but were asked for by name; read their "
                    + "sections off the live tab instead: {}", folded.size(), folded);
        }
    }

    private static boolean isEmptySection(Section<?> section) {
        return section.items().getStacks().isEmpty();
    }

    private static boolean addSection(ResourceLocation parent, Section<?> section) {
        if (isEmptySection(section)) {
            EMPTY_SECTIONS.add(section.id());
            return false;
        }
        FancyTabSections.addSection(parent, section);
        return true;
    }

    private static void logEmptySections() {
        if (EMPTY_SECTIONS.isEmpty()) {
            return;
        }
        LOGGER.info("[CAO] {} tab(s) had no items to show{}, so they were left out rather than given a banner with "
                + "no rows under it -- one of those costs every banner below it a row of alignment: {}",
                EMPTY_SECTIONS.size(), ItemObliteratorSupport.emptyNote(), EMPTY_SECTIONS);
    }

    private static void logSkipDiagnostics() {
        if (SKIP_EXAMPLES.isEmpty()) {
            return;
        }
        int skipped = SKIP_EXAMPLES.values().stream().mapToInt(List::size).sum();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<ResourceLocation>> e : SKIP_EXAMPLES.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append('"').append(e.getKey()).append("\": ").append(e.getValue());
            if (e.getValue().size() >= SKIP_EXAMPLES_PER_REASON) {
                sb.append(" (+more, capped at ").append(SKIP_EXAMPLES_PER_REASON).append(" examples)");
            }
        }
        LOGGER.info("[CAO] {} candidate tab(s) considered, at least {} skipped -- {}", candidatesSeen, skipped, sb);
    }

    private static void ensureContentsEventCanFire(ResourceLocation id) {
        if (id == null || SimulatedSupport.isMainTab(id) || !needsCapture(id)) {
            return;
        }
        if (FancyTabSections.REGISTERED_TABS.containsKey(id)) {
            LOGGER.warn("[CAO] {} was registered with FancyTabSections again mid-pass, which would have "
                    + "suppressed its contents event; dropping it so the tab can report itself", id);
            dropParentSections(id);
        }
    }

    private static boolean needsCapture(ResourceLocation id) {
        return collecting ? MANAGED_PARENTS.contains(id) : LIVE_RELAYOUT.contains(id);
    }

    private static void forceRebuild(CreativeModeTab.ItemDisplayParameters params) {
        List<CreativeModeTab> order = new ArrayList<>();
        List<CreativeModeTab> deferredParents = new ArrayList<>();
        List<CreativeModeTab> nonCategory = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                nonCategory.add(tab);
            } else if (MANAGED_PARENTS.contains(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab))) {
                deferredParents.add(tab);
            } else {
                order.add(tab);
            }
        }
        order.addAll(deferredParents);
        order.addAll(nonCategory);

        int completed = 0;
        for (CreativeModeTab tab : order) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            try {
                ensureContentsEventCanFire(id);
                ModernFixCompat.clearMemoizedParams(tab);
                tab.buildContents(params);
                completed++;
            } catch (Throwable t) {
                LOGGER.error("[CAO] creative tab {} threw while rebuilding its contents; leaving it as-is",
                        id, t);
            }
        }
        LOGGER.info("[CAO] forceRebuild: {}/{} tab(s) completed without throwing", completed, order.size());
        CreativeModeTabsAccessor.setCachedParameters(params);
        refreshSearchTrees(params);
    }

    private static void refreshSearchTrees(CreativeModeTab.ItemDisplayParameters params) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return;
        }
        List<ItemStack> searchItems = List.copyOf(CreativeModeTabs.searchTab().getDisplayItems());
        connection.searchTrees().updateCreativeTooltips(params.holders(), searchItems);
        connection.searchTrees().updateCreativeTags(searchItems);
    }

    public static void refreshTabLayout(CreativeModeTab.ItemDisplayParameters params) {
        refreshTabLayout(params, null);
    }

    public static void refreshTabLayout(CreativeModeTab.ItemDisplayParameters params, ResourceLocation alsoRebuild) {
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
        CondensedCreativeSupport.requestResync();
        NativeItemsStore.flush();
    }

    public static void rebuildTab(CreativeModeTab.ItemDisplayParameters params, ResourceLocation tabId) {
        if (tabId != null && params != null) {
            rebuildTabs(Set.of(tabId), params);
        }
    }

    public static void refreshTabRows(CreativeModeTab.ItemDisplayParameters params, ResourceLocation tabId) {
        lastReconciledTab = null;
        if (tabId == null || params == null) {
            return;
        }
        Set<ResourceLocation> ids = Set.of(tabId);
        relayoutComposites(ids, params);
        rebuildTabs(ids, params);
        BannerRenderer.CURRENT_TAB = null;
        refreshOpenCreativeScreen();
        CondensedCreativeSupport.requestResync();
    }

    private static void refreshOpenCreativeScreen() {
        if (!(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        CreativeModeTab selected = CreativeModeInventoryScreenAccessor.getSelectedTab();
        if (selected == null || selected.getDisplayItems() == null) {
            return;
        }
        ((CreativeModeInventoryScreenAccessor) screen)
                .invokeRefreshCurrentTabContents(selected.getDisplayItems());
    }

    private static void relayoutComposites(Collection<ResourceLocation> ids,
            CreativeModeTab.ItemDisplayParameters params) {
        List<ResourceLocation> composites = new ArrayList<>();
        for (ResourceLocation id : ids) {
            TabLayout layout = TabLayoutStore.byId(id);
            if (layout != null && !layout.isCustom() && layout.sectionCount() > 0
                    && !SimulatedSupport.isMainTab(id)) {
                composites.add(id);
            }
        }
        if (composites.isEmpty()) {
            return;
        }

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

        for (ResourceLocation parent : composites) {
            List<Section<?>> sections = LIVE_SECTIONS.get(parent);
            if (sections == null || sections.isEmpty()) {
                List<Section<?>> restore = previous.get(parent);
                if (restore != null) {
                    LOGGER.warn("[CAO] could not re-derive sections for {}; keeping the previous ones", parent);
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
            for (Section<?> addon : orderedById(PENDING.getOrDefault(parent, List.of()))) {
                if (!covered.contains(addon.id())) {
                    addSection(parent, addon);
                }
            }
        }
        LIVE_SECTIONS.clear();
    }

    public static void dropParentSections(ResourceLocation parent) {
        FancyTabSections.REGISTERED_TABS.remove(parent);
    }

    public static void reapplyAbsorption(CreativeModeTab.ItemDisplayParameters params) {
        Set<ResourceLocation> stillWanted = new HashSet<>();
        if (createPresent()) {
            stillWanted.add(CREATE_BASE);
        }
        stillWanted.addAll(Config.allRouteTargets());
        stillWanted.addAll(Config.extraMainSections());
        stillWanted.addAll(AddonGroups.hubs());
        stillWanted.addAll(AutoCombines.wantedHubs());
        if (SimulatedSupport.isLoaded()) {
            stillWanted.add(SimulatedSupport.MAIN_TAB);
        }
        stillWanted.removeIf(Config::isForceExcluded);

        Set<ResourceLocation> dropped = new HashSet<>();
        for (ResourceLocation parent : new ArrayList<>(MANAGED_PARENTS)) {
            if (!stillWanted.contains(parent)) {
                MANAGED_PARENTS.remove(parent);
                dropped.add(parent);
                if (SimulatedSupport.isMainTab(parent)) {
                    SimulatedHub.releaseAll();
                } else {
                    dropParentSections(parent);
                }
            }
        }
        rebuildTabs(dropped, params);
        MANAGED_PARENTS.addAll(stillWanted);
        for (ResourceLocation parent : stillWanted) {
            if (SimulatedSupport.isMainTab(parent)) {
                continue;
            }
            if (!FancyTabSections.REGISTERED_TABS.containsKey(parent)) {
                Section<?> section = sectionFromLiveTab(parent);
                if (section != null) {
                    addSection(parent, section);
                }
            }
        }

        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id == null || MANAGED_PARENTS.contains(id)) {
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
                if (SimulatedSupport.isMainTab(desiredParent)) {
                    CreativeModeTab liveTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
                    SimulatedHub.inject(id, liveTab.getDisplayName());
                    SimulatedHub.foldItems(id, liveTab.getDisplayItems());
                } else {
                    Section<?> section = sectionFromLiveTab(id);
                    if (section != null) {
                        addSection(desiredParent, section);
                    }
                }
            } else if (!currentParent.equals(desiredParent)) {
                LiveColors.moveToParent(id, desiredParent);
            }
            AbsorbedTabs.IDS.add(id);
        }

        Set<ResourceLocation> toRebuild = new HashSet<>(stillWanted);
        toRebuild.addAll(dropped);
        rebuildTabs(toRebuild, params);
        reconcileAgainstLiveTab(params);
        resetCreativeScrollIfOpen();
    }

    private static List<Section<?>> orderedById(List<Section<?>> addons) {
        if (addons.isEmpty()) {
            return addons;
        }
        Map<ResourceLocation, Section<?>> byId = new HashMap<>();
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

    private static Section<?> sectionOf(BuildCreativeModeTabContentsEvent event, ResourceLocation id) {
        return sectionFromItems(id, event.getParentEntries(), event.getTab().getDisplayName());
    }

    public static Section<?> sectionFromLiveTab(ResourceLocation id) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null) {
            LOGGER.warn("[CAO] config references unknown creative tab {}; skipping its section", id);
            return null;
        }
        return sectionFromItems(id, tab.getDisplayItems(), tab.getDisplayName());
    }

    private static List<Section<?>> layoutSectionsOf(TabLayout tab, BuildCreativeModeTabContentsEvent event) {
        return layoutSectionsOf(tab, event.getParentEntries(), event.getTab().getDisplayName());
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
                if (section instanceof CrtSection cao) {
                    List<ItemStack> stacks = cao.items().getStacks();
                    if (stacks != null) {
                        borrowed.addAll(stacks);
                    }
                }
            }
        }
        List<Section<?>> out = new ArrayList<>();
        for (TabLayout.Group group : LayoutApplier.groupsOf(tab, parentEntries, ownTitle, borrowed)) {
            ResourceLocation sectionId = tab.idForGroup(group);
            out.add(sectionFromItems(sectionId, group.items(), Component.literal(group.title())));
            ItemGroupRuntime.register(sectionId, group.safeFolds());
        }
        return out;
    }

    private static List<Section<?>> recoveredSectionsFor(ResourceLocation parent) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(parent);
        if (tab == null) {
            return List.of();
        }
        List<ItemStack> items = LayoutApplier.stacksOf(nativeItemsOf(parent));
        TabLayout layout = TabLayoutStore.byId(parent);
        if (layout != null && layout.sectionCount() > 0) {
            return layoutSectionsOf(layout, items, tab.getDisplayName());
        }
        return List.of(sectionFromItems(parent, items, tab.getDisplayName()));
    }

    private static Section<?> sectionFromItems(ResourceLocation id, Collection<ItemStack> items, Component tabDisplayName) {
        ItemGroupRuntime.clear(id);
        ConglomerateOfItems conglomerate = ConglomerateOfItems.create();
        for (ItemStack stack : items) {
            if (stack.isEmpty()) {
                continue;
            }
            conglomerate.add(stack.copy());
        }
        conglomerate.resolveStacks(ClientRegistries.access());
        String nameOverride = Config.sectionNameOverride(id);
        Component title = nameOverride != null ? Component.literal(nameOverride) : tabDisplayName;
        ShippedBanners.seedFor(id);
        String bannerRef = Config.bannerRefFor(id);
        ResourceLocation texture = bannerRef == null ? null : BannerTextures.resolve(bannerRef);
        CrtSection section = new CrtSection(id, title, Config.bannerColorFor(id), texture,
                Config.textColorFor(id), conglomerate);
        if (Config.showCollapseToggle() && Config.isSectionCollapsed(id)) {
            FTSInternal.collapse(section, false);
        }
        return section;
    }

    private static ResourceLocation lastReconciledTab = null;

    public static boolean reconcileOnTabView(ResourceLocation selectedTabId) {
        if (selectedTabId == null || selectedTabId.equals(lastReconciledTab) || !MANAGED_PARENTS.contains(selectedTabId)) {
            return false;
        }
        lastReconciledTab = selectedTabId;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return false;
        }
        reconcileAgainstLiveTab(ClientRegistries.displayParams(), selectedTabId);
        return true;
    }
}

