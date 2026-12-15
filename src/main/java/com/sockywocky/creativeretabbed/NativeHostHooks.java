package com.sockywocky.creativeretabbed;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class NativeHostHooks {

    // State
    private static volatile Predicate<ResourceLocation> converted = id -> false;
    private static volatile Predicate<ResourceLocation> bare = id -> false;
    private static volatile Function<ResourceLocation, List<ItemStack>> searchOnly = id -> List.of();
    private static volatile Function<ResourceLocation, List<Section<?>>> originalSections =
            id -> FancyTabSections.REGISTERED_TABS.getOrDefault(id, List.of());
    private static final Set<ResourceLocation> BUILD_FAILED = ConcurrentHashMap.newKeySet();

    // Construction and hook install
    private NativeHostHooks() {}

    public static void install(Predicate<ResourceLocation> isConverted, Predicate<ResourceLocation> isBareHost,
            Function<ResourceLocation, List<ItemStack>> searchOnlyItems,
            Function<ResourceLocation, List<Section<?>>> originalSectionsOf) {
        converted = isConverted;
        bare = isBareHost;
        searchOnly = searchOnlyItems;
        originalSections = originalSectionsOf;
    }

    // Host queries
    public static boolean isBareHost(ResourceLocation tabId) {
        return tabId != null && bare.test(tabId);
    }

    public static boolean isConverted(ResourceLocation tabId) {
        return tabId != null && converted.test(tabId);
    }

    public static List<ItemStack> searchOnly(ResourceLocation tabId) {
        return tabId == null ? List.of() : searchOnly.apply(tabId);
    }

    public static List<Section<?>> originalSections(ResourceLocation tabId) {
        return originalSections.apply(tabId);
    }

    // Search set repair
    public static void repairSearch(CreativeModeTab tab) {
        TabSearchIndex.repair(tab);
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (!isConverted(id) && !isBareHost(id)) {
            return;
        }
        List<ItemStack> hidden = searchOnly(id);
        Set<ItemStack> search = ((CreativeModeTabAccessor) tab).getDisplayItemsSearchTab();
        if (!hidden.isEmpty() && search != null) {
            search.addAll(hidden);
        }
    }

    // Build failure tracking
    public static void noteBuildFailed(ResourceLocation tabId) {
        if (tabId != null) {
            BUILD_FAILED.add(tabId);
        }
    }

    public static boolean buildFailed(ResourceLocation tabId) {
        return tabId != null && BUILD_FAILED.contains(tabId);
    }

    public static void clearBuildFailures() {
        BUILD_FAILED.clear();
    }
}
