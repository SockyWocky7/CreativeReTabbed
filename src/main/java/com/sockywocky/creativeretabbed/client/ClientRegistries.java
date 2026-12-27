package com.sockywocky.creativeretabbed.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.mojang.serialization.Lifecycle;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DataPackRegistriesHooks;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.RebuildLogFilter;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class ClientRegistries {

    // State
    private static RegistryAccess fallback;
    private static HolderLookup.Provider fallbackHolders;
    private static CompletableFuture<HolderLookup.Provider> holdersFuture;
    private static boolean primedWithoutWorld;
    private static boolean primeFailed;

    public static void closePrimeScreen() {
        if (primeQueue != null || primeFailed) {
            resetPrime();
        }
    }

    // Priming state
    private static List<CreativeModeTab> primeQueue;
    private static CreativeModeTab.ItemDisplayParameters primeParams;
    private static int primeIndex;
    private static final Map<CreativeModeTab, BuildCreativeModeTabContentsEvent> captures = new LinkedHashMap<>();

    public static BuildCreativeModeTabContentsEvent takeCapture(CreativeModeTab tab,
            CreativeModeTab.ItemDisplayParameters params) {
        return params == primeParams ? captures.remove(tab) : null;
    }

    public static void resetPrime() {
        primeQueue = null;
        primeParams = null;
        captures.clear();
        primedWithoutWorld = false;
        primeFailed = false;
    }

    // Construction
    private ClientRegistries() {}

    // Warm-up
    public static void warmUp() {
        if (holdersFuture == null && fallbackHolders == null) {
            holdersFuture = CompletableFuture.supplyAsync(ClientRegistries::buildFallbackHolders,
                    Util.backgroundExecutor());
        }
    }

    // Access
    public static boolean needsPriming() {
        return !primedWithoutWorld && !primeFailed && Minecraft.getInstance().level == null;
    }

    public static RegistryAccess access() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            return mc.level.registryAccess();
        }
        if (fallback == null) {
            fallback = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
        return fallback;
    }

    // Fallback holders
    private static HolderLookup.Provider fallbackHolders() {
        if (fallbackHolders == null) {
            warmUp();
            try {
                fallbackHolders = holdersFuture.join();
            } catch (Throwable t) {
                ReTabbed.LOGGER.warn("[CRT] background registry build failed; building inline", t);
                fallbackHolders = buildFallbackHolders();
            }
            holdersFuture = null;
        }
        return fallbackHolders;
    }

    private static HolderLookup.Provider buildFallbackHolders() {
        HolderLookup.Provider vanilla = VanillaRegistries.createLookup();
        Map<ResourceKey<? extends Registry<?>>, HolderLookup.RegistryLookup<?>> lookups = new LinkedHashMap<>();
        vanilla.listRegistries().forEach(key -> vanilla.lookup(key).ifPresent(lookup -> lookups.put(key, lookup)));
        DataPackRegistriesHooks.getDataPackRegistriesWithDimensions()
                .forEach(data -> lookups.computeIfAbsent(data.key(), key -> emptyLookup(data)));
        return HolderLookup.Provider.create(lookups.values().stream());
    }

    private static <T> HolderLookup.RegistryLookup<T> emptyLookup(RegistryDataLoader.RegistryData<T> data) {
        ResourceKey<? extends Registry<T>> key = data.key();
        return new HolderLookup.RegistryLookup<>() {
            @Override
            public ResourceKey<? extends Registry<? extends T>> key() {
                return key;
            }

            @Override
            public Lifecycle registryLifecycle() {
                return Lifecycle.stable();
            }

            @Override
            public Stream<Holder.Reference<T>> listElements() {
                return Stream.empty();
            }

            @Override
            public Stream<HolderSet.Named<T>> listTags() {
                return Stream.empty();
            }

            @Override
            public Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
                return Optional.empty();
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
                return Optional.empty();
            }
        };
    }

    // Display parameters
    public static CreativeModeTab.ItemDisplayParameters displayParams() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            boolean hasPermissions = mc.player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get();
            return new CreativeModeTab.ItemDisplayParameters(mc.level.enabledFeatures(), hasPermissions,
                    mc.level.registryAccess());
        }
        return new CreativeModeTab.ItemDisplayParameters(FeatureFlags.DEFAULT_FLAGS, false, fallbackHolders());
    }

    // Tab contents
    public static void ensureTabContents() {
        CreativeModeTab.ItemDisplayParameters params = displayParams();
        boolean noWorld = Minecraft.getInstance().level == null;
        if (noWorld) {
            GuardLog.beginQuiet();
        }
        RebuildLogFilter.begin();
        try {
            CreativeModeTabs.tryRebuildTabContents(params.enabledFeatures(), params.hasPermissions(),
                    params.holders());
        } catch (Throwable t) {
            GuardLog.report("could not build creative tab contents without a world", t);
        } finally {
            RebuildLogFilter.end();
            if (noWorld) {
                GuardLog.endQuiet();
            }
        }
    }

    // Priming
    public static void primeWithoutWorld() {
        if (primedWithoutWorld || Minecraft.getInstance().level != null) {
            return;
        }
        primedWithoutWorld = true;
        ensureTabContents();
        GuardLog.beginQuiet();
        try {
            ReTabbed.organize(displayParams());
        } finally {
            GuardLog.endQuiet();
        }
    }

    // Time-sliced priming
    public static boolean advancePrime(long budgetNanos) {
        if (primedWithoutWorld || Minecraft.getInstance().level != null) {
            return true;
        }
        warmUp();
        // Wait for the holders
        if (fallbackHolders == null && !holdersFuture.isDone()) {
            return false;
        }
        // Start the queue
        if (primeQueue == null) {
            primeParams = displayParams();
            primeQueue = orderedTabs();
            primeIndex = 0;
            return false;
        }
        long deadline = System.nanoTime() + budgetNanos;
        GuardLog.beginQuiet();
        RebuildLogFilter.begin();
        try {
            while (primeIndex < primeQueue.size()) {
                CreativeModeTab tab = primeQueue.get(primeIndex++);
                try {
                    BuildCreativeModeTabContentsEvent event = ReTabbed.primeTab(tab, primeParams);
                    if (event != null) {
                        captures.put(tab, event);
                    }
                } catch (Throwable t) {
                    GuardLog.reportTab(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab), tab, t);
                }
                if (System.nanoTime() >= deadline) {
                    return false;
                }
            }
            try {
                primedWithoutWorld = ReTabbed.organize(primeParams);
            } finally {
                primeFailed = !primedWithoutWorld;
                primeQueue = null;
                primeParams = null;
                captures.clear();
            }
            return true;
        } finally {
            RebuildLogFilter.end();
            GuardLog.endQuiet();
        }
    }

    private static List<CreativeModeTab> orderedTabs() {
        return CreativeModeTabs.allTabs().stream()
                .filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY).toList();
    }

    public static boolean canRenderItems() {
        return Minecraft.getInstance().player != null;
    }
}
