package com.sockywocky.creativeretabbed;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;

public final class AbsorbedTabs {
    // State
    public static final Set<ResourceLocation> IDS = ConcurrentHashMap.newKeySet();

    private static final ThreadLocal<Boolean> UNFILTERED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AbsorbedTabs() {}

    // Absorbed tab checks
    public static boolean contains(CreativeModeTab tab) {
        if (tab == null || IDS.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return id != null && IDS.contains(id);
    }

    // Unfiltered mode
    public static boolean unfiltered() {
        return UNFILTERED.get();
    }

    public static <T> T unfiltered(Supplier<T> work) {
        boolean outer = UNFILTERED.get();
        UNFILTERED.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            UNFILTERED.set(outer);
        }
    }
}
