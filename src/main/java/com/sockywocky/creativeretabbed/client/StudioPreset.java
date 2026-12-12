package com.sockywocky.creativeretabbed.client;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;

import net.minecraft.resources.ResourceLocation;

record StudioPreset(int version, List<TabLayout> layouts, List<String> tabOrder, List<String> collapsedSections,
        double boxDarken, double boxOpacity, List<String> boxDarkens, List<String> boxOpacities,
        List<String> textBoxSections, List<String> alwaysAnimatedBanners,
        boolean sameModDetection, boolean classicCreateOnlyCombines,
        List<String> hubsOff, List<String> hubsOn, List<String> hubPicks,
        Map<String, String> bannerImages, Map<String, String> boxImages) {
    private static final int VERSION = 1;
    private static final int MAX_CUSTOM_SLOTS = 4096;

    StudioPreset {
        if (version != VERSION || !fraction(boxDarken) || !fraction(boxOpacity)) {
            throw new IllegalArgumentException("Invalid or unsupported Tab Studio preset");
        }
        layouts = List.copyOf(layouts);
        tabOrder = List.copyOf(tabOrder);
        collapsedSections = List.copyOf(collapsedSections);
        boxDarkens = List.copyOf(boxDarkens);
        boxOpacities = List.copyOf(boxOpacities);
        textBoxSections = List.copyOf(textBoxSections);
        alwaysAnimatedBanners = List.copyOf(alwaysAnimatedBanners);
        hubsOff = List.copyOf(hubsOff);
        hubsOn = List.copyOf(hubsOn);
        hubPicks = List.copyOf(hubPicks);
        bannerImages = Map.copyOf(bannerImages);
        boxImages = Map.copyOf(boxImages);
        validateLayouts(layouts);
        tabOrder.forEach(StudioPreset::requireId);
        collapsedSections.forEach(StudioPreset::requireId);
    }

    static StudioPreset capture(Map<String, String> bannerImages, Map<String, String> boxImages) {
        return new StudioPreset(VERSION, TabLayoutStore.all(), List.copyOf(Config.TAB_ORDER.get()),
                List.copyOf(Config.COLLAPSED_SECTIONS.get()), Config.DEFAULT_BOX_DARKEN.get(), Config.DEFAULT_BOX_OPACITY.get(),
                List.copyOf(Config.BOX_DARKENS.get()), List.copyOf(Config.BOX_OPACITIES.get()),
                List.copyOf(Config.TEXT_BOX_SECTIONS.get()), List.copyOf(Config.ALWAYS_ANIMATED_BANNERS.get()),
                Config.SAME_MOD_DETECTION.get(), Config.CLASSIC_CREATE_ONLY_COMBINES.get(),
                List.copyOf(Config.HUBS_OFF.get()), List.copyOf(Config.HUBS_ON.get()), List.copyOf(Config.HUB_PICKS.get()),
                bannerImages, boxImages);
    }

    int requiredSlots() {
        return layouts.stream().mapToInt(TabLayout::slot).max().orElse(-1) + 1;
    }

    void applySettings(Map<String, String> renamedBanners) {
        Config.TAB_ORDER.set(tabOrder);
        Config.COLLAPSED_SECTIONS.set(collapsedSections);
        Config.DEFAULT_BOX_DARKEN.set(boxDarken);
        Config.DEFAULT_BOX_OPACITY.set(boxOpacity);
        Config.BOX_DARKENS.set(boxDarkens);
        Config.BOX_OPACITIES.set(boxOpacities);
        Config.TEXT_BOX_SECTIONS.set(textBoxSections);
        Config.ALWAYS_ANIMATED_BANNERS.set(PresetImages.remapAnimation(alwaysAnimatedBanners, renamedBanners));
        Config.SAME_MOD_DETECTION.set(sameModDetection);
        Config.CLASSIC_CREATE_ONLY_COMBINES.set(classicCreateOnlyCombines);
        Config.HUBS_OFF.set(hubsOff);
        Config.HUBS_ON.set(hubsOn);
        Config.HUB_PICKS.set(hubPicks);
        Config.save();
    }

    private static void validateLayouts(List<TabLayout> layouts) {
        Set<ResourceLocation> seen = new HashSet<>();
        for (TabLayout layout : layouts) {
            ResourceLocation id = requireId(layout.tab());
            int slot = TabLayout.slotOf(id);
            if (!seen.add(id) || layout.nextSectionId() < 0
                    || (id.getNamespace().equals(ReTabbed.MODID) && id.getPath().startsWith(TabLayout.SLOT_PREFIX)
                            && (slot < 0 || slot >= MAX_CUSTOM_SLOTS || !id.equals(TabLayout.idForSlot(slot))))) {
                throw new IllegalArgumentException("Invalid or duplicate layout for " + id);
            }
            if (layout.iconOverride() != null) {
                requireId(layout.icon());
            }
            layout.safeRemoved().forEach(StudioPreset::requireId);
            Set<Integer> sectionIds = new HashSet<>();
            for (TabLayout.Entry entry : layout.safeEntries()) {
                if (entry.isSection() && (entry.section() >= layout.nextSectionId()
                        || !sectionIds.add(entry.section()))) {
                    throw new IllegalArgumentException("Conflicting section ID in layout " + id);
                }
                if (entry.isSection() == entry.isItem() || (entry.isSection() && entry.section() < 0)) {
                    throw new IllegalArgumentException("Invalid entry in layout " + id);
                }
                if (entry.isItem()) {
                    requireId(entry.item());
                }
                if (entry.source() != null && !entry.source().isBlank()) {
                    requireId(entry.source());
                }
            }
        }
    }

    private static ResourceLocation requireId(String value) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value);
        if (id == null) {
            throw new IllegalArgumentException("Invalid preset ID " + value);
        }
        return id;
    }

    private static boolean fraction(double value) {
        return value >= 0 && value <= 1;
    }
}
