package com.sockywocky.creativeretabbed.client;

import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabLayout;

public final class SectionRouting {

    // Construction
    private SectionRouting() {}

    // Parent lookup
    public static ResourceLocation currentParentOf(ResourceLocation sectionId) {
        ResourceLocation minted = TabLayout.ownerOfSectionId(sectionId);
        if (minted != null) {
            return minted;
        }
        ResourceLocation live = LiveColors.findParent(sectionId);
        if (live != null) {
            return live;
        }
        return Config.parentFor(sectionId);
    }

    public static ResourceLocation configuredParentOf(ResourceLocation tabId) {
        return Config.parentFor(tabId);
    }
}
