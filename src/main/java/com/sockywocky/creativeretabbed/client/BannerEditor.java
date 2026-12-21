package com.sockywocky.creativeretabbed.client;

import java.util.List;

import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class BannerEditor {

    // Construction
    private BannerEditor() {}

    // Owner lookup
    public static ResourceLocation ownerTabOf(ResourceLocation sectionId) {
        if (sectionId == null) {
            return null;
        }
        ResourceLocation minted = TabLayout.ownerOfSectionId(sectionId);
        if (minted != null) {
            return minted;
        }
        if (!isRealTab(sectionId)) {
            return null;
        }
        ResourceLocation hub = LiveColors.findParent(sectionId);
        return hub != null && !hub.equals(sectionId) && isRealTab(hub) ? hub : sectionId;
    }

    public static boolean isEditableInTabCreator(ResourceLocation sectionId) {
        ResourceLocation owner = ownerTabOf(sectionId);
        return owner != null && isRealTab(owner);
    }

    public static boolean isRealTab(ResourceLocation id) {
        return BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id) || TabLayoutStore.hasLayout(id);
    }

    // Tab editor handoff
    public static void openInTabCreator(Screen parent, ResourceLocation sectionId) {
        ResourceLocation owner = ownerTabOf(sectionId);
        if (owner == null) {
            return;
        }
        TabEditorScreen.open(parent, owner);
    }

    // Banner pools
    public static List<String> poolFor(ResourceLocation sectionId) {
        List<String> direct = BannerPools.poolFor(sectionId);
        if (!direct.isEmpty()) {
            return direct;
        }
        ResourceLocation owner = TabLayout.ownerOfSectionId(sectionId);
        return owner == null ? List.of() : BannerPools.poolFor(owner);
    }
}
