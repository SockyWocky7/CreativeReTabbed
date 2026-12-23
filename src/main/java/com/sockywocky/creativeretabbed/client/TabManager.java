package com.sockywocky.creativeretabbed.client;

import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class TabManager {
    // Construction
    private TabManager() {}

    // Removing a section
    public static void deleteSectionConfig(ResourceLocation id) {
        if (ReTabbed.isHostSection(id)) {
            ReTabbed.adoptForeignHostOf(id);
            Config.addForceExclude(id);
            Config.clearRoute(id);
            Config.removeForceInclude(id);
            LiveColors.remove(id);
            ReTabbed.refreshTabLayout(currentParams());
            return;
        }
        AbsorbedTabs.IDS.remove(id);
        Config.addForceExclude(id);
        Config.clearRoute(id);
        Config.removeForceInclude(id);
        LiveColors.remove(id);
        ReTabbed.refreshTabLayout(currentParams());
    }

    // Helpers
    private static CreativeModeTab.ItemDisplayParameters currentParams() {
        return ClientRegistries.displayParams();
    }
}
