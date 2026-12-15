package com.sockywocky.creativeretabbed.client.nativesections;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.CrtSection;
import com.sockywocky.creativeretabbed.client.ClientRegistries;
import com.sockywocky.creativeretabbed.mixin.AnimatedSectionAccessor;
import com.sockywocky.creativeretabbed.mixin.SectionTexturedAccessor;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.HostAssembly;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.AbstractSectionWithTitle;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.Section.SectionAnimatedTextured;
import net.mcexpanded.fancytabsections.Section.SectionColored;
import net.mcexpanded.fancytabsections.Section.SectionTextured;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

public final class ForeignSections {

    // Construction
    private ForeignSections() {}

    // State
    private static final Map<ResourceLocation, List<Section<?>>> SNAPSHOTS = new ConcurrentHashMap<>();

    // Remembering sections
    public static void remember(ResourceLocation tabId, List<Section<?>> sections, boolean keepMissing) {
        if (tabId == null || sections == null) {
            return;
        }
        List<Section<?>> own = new ArrayList<>();
        for (Section<?> section : sections) {
            if (!(section instanceof CrtSection) && section.id() != null) {
                own.add(section);
            }
        }
        if (own.isEmpty()) {
            return;
        }
        List<Section<?>> previous = SNAPSHOTS.get(tabId);
        List<Section<?>> merged = HostAssembly.mergeSnapshot(previous, own, section -> section.id(), keepMissing);
        if (!merged.equals(previous)) {
            SNAPSHOTS.put(tabId, List.copyOf(merged));
            invalidate();
        }
    }

    // Snapshot queries
    public static List<Section<?>> snapshot(ResourceLocation tabId) {
        return tabId == null ? null : SNAPSHOTS.get(tabId);
    }

    public static boolean hasSnapshot(ResourceLocation tabId) {
        return tabId != null && SNAPSHOTS.containsKey(tabId);
    }

    public static List<Section<?>> originalOf(ResourceLocation tabId) {
        List<Section<?>> snapshot = snapshot(tabId);
        if (snapshot != null) {
            return snapshot;
        }
        List<Section<?>> registered = FancyTabSections.REGISTERED_TABS.getOrDefault(tabId, List.of());
        return registered.stream().anyMatch(CrtSection.class::isInstance) ? List.of() : registered;
    }

    public static Set<ResourceLocation> snapshotTabs() {
        return Set.copyOf(SNAPSHOTS.keySet());
    }

    // Finding section owners
    public static ResourceLocation ownerOf(ResourceLocation sectionId) {
        if (sectionId == null) {
            return null;
        }
        for (Map.Entry<ResourceLocation, List<Section<?>>> entry : SNAPSHOTS.entrySet()) {
            for (Section<?> section : entry.getValue()) {
                if (sectionId.equals(section.id())) {
                    return entry.getKey();
                }
            }
        }
        for (ResourceLocation host : foreignHosts()) {
            for (Section<?> section : sectionsOf(host)) {
                if (sectionId.equals(section.id())) {
                    return host;
                }
            }
        }
        return null;
    }

    // Section items
    public static List<ItemStack> stacksOf(Section<?> section) {
        try {
            List<ItemStack> stacks = section.items().getStacks();
            if ((stacks == null || stacks.isEmpty()) && !(section instanceof CrtSection)) {
                section.items().resolveStacks(ClientRegistries.access());
                stacks = section.items().getStacks();
            }
            if (stacks == null) {
                return List.of();
            }
            List<ItemStack> out = new ArrayList<>(stacks.size());
            for (ItemStack stack : stacks) {
                if (stack != null && !stack.isEmpty()) {
                    out.add(stack);
                }
            }
            return out;
        } catch (Throwable t) {
            return List.of();
        }
    }

    // Foreign host tabs
    public static boolean isForeignHost(ResourceLocation tabId) {
        if (tabId == null || ReTabbed.MANAGED_PARENTS.contains(tabId)
                || !BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(tabId)) {
            return false;
        }
        if (SNAPSHOTS.containsKey(tabId)) {
            return true;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tabId);
        if (sections == null) {
            return false;
        }
        for (Section<?> section : sections) {
            if (!(section instanceof CrtSection)) {
                return true;
            }
        }
        return false;
    }

    public static List<ResourceLocation> foreignHosts() {
        List<ResourceLocation> out = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabRegistry.getSortedCreativeModeTabs()) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id != null && !out.contains(id) && isForeignHost(id)) {
                out.add(id);
            }
        }
        return out;
    }

    public static List<Section<?>> sectionsOf(ResourceLocation tabId) {
        List<Section<?>> out = new ArrayList<>();
        if (!isForeignHost(tabId)) {
            return out;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tabId);
        if (sections == null || sections.stream().allMatch(section -> section instanceof CrtSection)) {
            sections = SNAPSHOTS.get(tabId);
        }
        if (sections != null) {
            for (Section<?> section : sections) {
                if (!(section instanceof CrtSection)) {
                    out.add(section);
                }
            }
        }
        return out;
    }

    // Section lookup cache
    public static Section<?> find(ResourceLocation sectionId) {
        if (sectionId == null) {
            return null;
        }
        long stamp = stamp();
        if (stamp != cacheStamp) {
            FOUND.clear();
            cacheStamp = stamp;
        }
        return FOUND.computeIfAbsent(sectionId, id -> Optional.ofNullable(scan(id))).orElse(null);
    }

    public static void invalidate() {
        FOUND.clear();
    }

    // Cache state
    private static final Map<ResourceLocation, Optional<Section<?>>> FOUND = new ConcurrentHashMap<>();
    private static volatile long cacheStamp = Long.MIN_VALUE;

    // Cache helpers
    private static long stamp() {
        long sections = 0;
        for (List<Section<?>> list : FancyTabSections.REGISTERED_TABS.values()) {
            sections = sections * 31 + (list == null ? 0 : System.identityHashCode(list) + list.size());
        }
        return ((long) FancyTabSections.REGISTERED_TABS.size() << 32)
                ^ ReTabbed.MANAGED_PARENTS.size() ^ ((long) SNAPSHOTS.size() << 16) ^ sections;
    }

    private static Section<?> scan(ResourceLocation sectionId) {
        for (List<Section<?>> sections : SNAPSHOTS.values()) {
            for (Section<?> section : sections) {
                if (sectionId.equals(section.id())) {
                    return section;
                }
            }
        }
        for (Map.Entry<ResourceLocation, List<Section<?>>> entry : FancyTabSections.REGISTERED_TABS.entrySet()) {
            if (entry.getValue() == null || ReTabbed.MANAGED_PARENTS.contains(entry.getKey())) {
                continue;
            }
            for (Section<?> section : entry.getValue()) {
                if (!(section instanceof CrtSection) && sectionId.equals(section.id())) {
                    return section;
                }
            }
        }
        return null;
    }

    // Reading a section look
    public static DeclaredLook lookOf(Section<?> section) {
        Integer textColor = null;
        Boolean textShadow = null;
        if (section instanceof AbstractSectionWithTitle<?> titled) {
            textColor = titled.textColor;
            textShadow = titled.textShadow;
        }
        Integer bannerColor = section instanceof SectionColored colored ? colored.bannerColor : null;
        String bannerRef = null;
        if (section instanceof SectionTextured && section instanceof SectionTexturedAccessor textured) {
            ResourceLocation texture = textured.creativeretabbed$texture();
            if (texture != null && section instanceof SectionAnimatedTextured
                    && section instanceof AnimatedSectionAccessor animation) {
                bannerRef = BannerTextures.animatedSectionRef(texture, animation.creativeretabbed$frameMillis());
            } else if (texture != null) {
                bannerRef = BannerTextures.resRef(texture);
            }
        }
        return new DeclaredLook(CrtSection.titleOf(section), bannerRef, null, bannerColor, textColor, null, null,
                textShadow, null, null);
    }
}
