package com.sockywocky.creativeretabbed.client;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.LegacyLane;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class TabManager {
    // Construction
    private TabManager() {}

    // Queries
    public static ResourceLocation priorRouteOf(ResourceLocation id) {
        return ReTabbed.isHostSection(id) ? Config.explicitRouteFor(id) : Config.parentFor(id);
    }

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

    // Restoring a section
    public static void restoreSectionConfig(ResourceLocation id, boolean wasForceIncluded, ResourceLocation route) {
        if (wasForceIncluded) {
            Config.addForceInclude(id);
        }
        Config.removeForceExclude(id);
        if (ReTabbed.isHostSection(id)) {
            if (route != null) {
                Config.setRoute(id, route);
            }
            ReTabbed.refreshTabLayout(currentParams());
            return;
        }
        ResourceLocation hub = route;
        if (hub == null && !LegacyLane.owns(id) && AutoCombines.current().claims(id.toString())) {
            hub = Config.parentFor(id);
        }
        if (hub == null) {
            hub = ReTabbed.defaultHub();
        }
        if (hub == null) {
            return;
        }
        Config.routeTo(id, hub);
        AbsorbedTabs.IDS.add(id);
        Section<?> section = ReTabbed.sectionFromLiveTab(id);
        if (section != null) {
            FancyTabSections.addSection(hub, section);
        }
        ReTabbed.refreshTabLayout(currentParams());
    }

    // Helpers
    private static CreativeModeTab.ItemDisplayParameters currentParams() {
        return ClientRegistries.displayParams();
    }
}
