package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.Section.StickySection;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.minecraft.resources.ResourceLocation;

public final class FastSectionRows {

    // Construction
    private FastSectionRows() {}

    // Row lookups
    public static int rowFor(Section<?> section) {
        for (List<Section<?>> list : FancyTabSections.REGISTERED_TABS.values()) {
            int row = 0;
            for (Section<?> current : list) {
                int content = collapsed(current) ? 0 : (current.items().getStacks().size() - 1) / 9 + 1;
                if (current == section) {
                    int end = row + content;
                    int scrolled = BannerRenderer.CURRENT_ROW;
                    if (current instanceof StickySection sticky && sticky.isSticky() && scrolled >= row
                            && scrolled <= end) {
                        return scrolled;
                    }
                    return row;
                }
                row += 1 + content;
            }
        }
        return -1;
    }

    public static boolean isBannerRow(ResourceLocation tab, int row) {
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tab);
        if (sections == null) {
            return false;
        }
        int at = 0;
        int scrolled = BannerRenderer.CURRENT_ROW;
        for (Section<?> current : sections) {
            int content = collapsed(current) ? 0 : (current.items().getStacks().size() - 1) / 9 + 1;
            int banner = current instanceof StickySection sticky && sticky.isSticky() && scrolled >= at
                    && scrolled <= at + content ? scrolled : at;
            if (banner == row) {
                return true;
            }
            at += 1 + content;
        }
        return false;
    }

    // Collapsed check
    private static boolean collapsed(Section<?> section) {
        if (FTSInternal.COLLAPSED.isEmpty()) {
            return false;
        }
        for (Section<?> candidate : FTSInternal.COLLAPSED) {
            if (candidate.equals(section)) {
                return true;
            }
        }
        return false;
    }
}
