package com.sockywocky.creativeretabbed;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;

public final class OptionalMixinPlugin implements IMixinConfigPlugin {
    // Mixin lists per mod
    private static final Map<String, List<String>> MIXINS_BY_MOD = Map.of(
            "create", List.of("InItemGroupAttributeTypeMixin"),
            "emixx", List.of("EmiPlusPlusTabsMixin"),
            "jei", List.of("JeiBatchIconMixin", "JeiItemIconMixin", "JeiHighlightMixin"),
            "emi", List.of("EmiItemIconMixin", "EmiScreenSpaceMixin", "EmiSidebarPanelMixin",
                    "EmiScreenManagerScrollMixin"),
            "roughlyenoughitems", List.of("ReiItemIconMixin", "ReiHighlightMixin"));

    private static final Set<String> CLIENT_ONLY = Set.of("jei", "emi", "roughlyenoughitems");

    // State
    private String modId;

    // Plugin lifecycle
    @Override
    public void onLoad(String mixinPackage) {
        modId = mixinPackage.substring(mixinPackage.lastIndexOf('.') + 1);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    // Mixin selection
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        LoadingModList mods = LoadingModList.get();
        return !"simulated".equals(modId) || mods != null && mods.getModFileById(modId) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        LoadingModList mods = LoadingModList.get();
        if (modId == null || mods == null || mods.getModFileById(modId) == null) {
            return List.of();
        }
        if (CLIENT_ONLY.contains(modId) && !FMLLoader.getDist().isClient()) {
            return List.of();
        }
        return MIXINS_BY_MOD.getOrDefault(modId, List.of());
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
