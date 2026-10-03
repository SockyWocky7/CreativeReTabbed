package com.sockywocky.creativeretabbed;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class NativeHostHooks {

    // State
    private static volatile Predicate<ResourceLocation> converted = id -> false;
    private static volatile Predicate<ResourceLocation> bare = id -> false;
    private static volatile Function<ResourceLocation, List<ItemStack>> searchOnly = id -> List.of();
    private static final Set<ResourceLocation> BUILD_FAILED = ConcurrentHashMap.newKeySet();

    // Construction and hook install
    private NativeHostHooks() {}

    public static void install(Predicate<ResourceLocation> isConverted, Predicate<ResourceLocation> isBareHost,
            Function<ResourceLocation, List<ItemStack>> searchOnlyItems) {
        converted = isConverted;
        bare = isBareHost;
        searchOnly = searchOnlyItems;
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
