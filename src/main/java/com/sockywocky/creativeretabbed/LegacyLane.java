package com.sockywocky.creativeretabbed;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

public final class LegacyLane {
    // State
    private static final Map<String, Boolean> MOD_OWNED = new ConcurrentHashMap<>();

    private LegacyLane() {}

    // Ownership checks
    public static boolean owns(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        if (AddonDetection.CREATE.equals(id.getNamespace()) || id.equals(NativeRegistry.simulatedHubId())
                || Config.isBuiltinRouted(id) || Config.isBuiltinIncluded(id)) {
            return true;
        }
        return ownsMod(id.getNamespace());
    }

    public static boolean ownsMod(String modId) {
        return MOD_OWNED.computeIfAbsent(modId, LegacyLane::evaluate);
    }

    // Cache reset
    public static void forget() {
        MOD_OWNED.clear();
    }

    // Mod evaluation
    private static boolean evaluate(String modId) {
        if (AddonDetection.CREATE.equals(modId)) {
            return true;
        }
        ModContainer container = ModList.get().getModContainerById(modId).orElse(null);
        if (container == null) {
            return false;
        }
        IModInfo.DependencyType onCreate = AddonDetection.dependencyType(container, AddonDetection.CREATE);
        IModInfo.DependencyType onSimulated = SimulatedSupport.isLoaded()
                ? AddonDetection.dependencyType(container, SimulatedSupport.MOD_ID) : null;
        if (onCreate == IModInfo.DependencyType.REQUIRED || onSimulated == IModInfo.DependencyType.REQUIRED) {
            return true;
        }
        if ((onCreate != null || onSimulated != null) && AddonDetection.looksLikeAddon(container, modId)) {
            return true;
        }
        return NativeRegistry.simulatedHubId() != null && onCreate == null
                && AddonDetection.dependencyType(container, SimulatedSupport.MOD_ID) != null;
    }
}
