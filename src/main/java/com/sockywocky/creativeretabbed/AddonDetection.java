package com.sockywocky.creativeretabbed;

import java.util.Locale;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;

public final class AddonDetection {
    // Constants
    static final String CREATE = "create";
    private static final String MINECRAFT = "minecraft";

    private AddonDetection() {}

    // Absorb and offer checks
    public static boolean isAbsorbTarget(ResourceLocation tabId) {
        return skipReason(tabId) == null;
    }

    public static boolean isOffered(ResourceLocation tabId) {
        return isAbsorbTarget(tabId) || KubeJsSupport.isPackTab(tabId);
    }

    public static boolean foldsOnRequest(ResourceLocation tabId) {
        if (!Config.userAskedFor(tabId)) {
            return false;
        }
        ResourceLocation parent = Config.parentFor(tabId);
        if (parent == null || parent.equals(tabId)) {
            return false;
        }
        return !tabId.equals(Config.explicitRouteFor(parent));
    }

    // Skip rules
    public static SkipRule skipRule(ResourceLocation tabId) {
        return SkipRule.firstBlocking(tabId);
    }

    public static String skipReason(ResourceLocation tabId) {
        SkipRule rule = SkipRule.firstBlocking(tabId);
        return rule == null ? null : rule.message(tabId);
    }

    // Addon and dependency detection
    static boolean looksLikeAddon(ModContainer container, String namespace) {
        if (KnownAddonCatalog.lists(namespace)) {
            return true;
        }
        String id = namespace.toLowerCase(Locale.ROOT);
        String name = container.getModInfo().getDisplayName().toLowerCase(Locale.ROOT);
        if (id.contains(CREATE) || name.contains(CREATE)) {
            return true;
        }
        if (!SimulatedSupport.isLoaded()) {
            return false;
        }
        String simulated = SimulatedSupport.MOD_ID.toLowerCase(Locale.ROOT);
        return id.contains(simulated) || name.contains(simulated);
    }

    public static boolean dependsOn(ResourceLocation tabId, String modId) {
        ModContainer container = ModList.get().getModContainerById(tabId.getNamespace()).orElse(null);
        return container != null && dependsOn(container, modId);
    }

    // Sub-section and hub candidates
    public static boolean isSubSectionCandidate(ResourceLocation id) {
        return isSubSectionCandidate(id, SectionCatalog.knownHubs());
    }

    public static boolean isSubSectionCandidate(ResourceLocation id, Set<ResourceLocation> knownHubs) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        return tab != null && tab.getType() == CreativeModeTab.Type.CATEGORY
                && !MINECRAFT.equals(id.getNamespace())
                && (!knownHubs.contains(id) || offerableHub(id))
                && !Config.isBuiltinExcluded(id)
                && !isUnusedCustomSlot(id);
    }

    private static boolean offerableHub(ResourceLocation id) {
        return Config.isBuiltinHub(id) && !id.equals(ReTabbed.defaultHub());
    }

    public static boolean isUnusedCustomSlot(ResourceLocation id) {
        int slot = TabLayout.slotOf(id);
        return slot >= 0 && TabLayoutStore.bySlot(slot) == null;
    }

    public static boolean isHubPromotionCandidate(ResourceLocation id) {
        return isHubPromotionCandidate(id, SectionCatalog.knownHubs());
    }

    public static boolean isHubPromotionCandidate(ResourceLocation id, Set<ResourceLocation> knownHubs) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        return tab != null && tab.getType() == CreativeModeTab.Type.CATEGORY
                && !MINECRAFT.equals(id.getNamespace())
                && !knownHubs.contains(id)
                && !Config.isBuiltinExcluded(id)
                && !isUnusedCustomSlot(id);
    }

    // Placement checks
    public static boolean isPlaced(ResourceLocation id) {
        return AbsorbedTabs.IDS.contains(id) || isAbsorbTarget(id);
    }

    // Mod dependency lookup
    private static boolean dependsOn(ModContainer container, String modId) {
        return dependencyType(container, modId) != null;
    }

    static IModInfo.DependencyType dependencyType(ModContainer container, String modId) {
        IModInfo.DependencyType best = null;
        for (IModInfo.ModVersion dependency : container.getModInfo().getDependencies()) {
            if (!modId.equals(dependency.getModId())) {
                continue;
            }
            IModInfo.DependencyType type = dependency.getType();
            if (type == IModInfo.DependencyType.REQUIRED) {
                return type;
            }
            if (type == IModInfo.DependencyType.OPTIONAL) {
                best = type;
            }
        }
        return best;
    }
}

