package com.sockywocky.creativeretabbed.compat.emi;

import concerrox.minecraft.emiplusplus.creativetabs.CreativeTabController;
import concerrox.minecraft.emiplusplus.creativetabs.CreativeTabEntry;
import concerrox.minecraft.emiplusplus.group.GroupedEmiStackWrapper;
import dev.emi.emi.api.stack.EmiIngredient;
import net.minecraft.world.item.CreativeModeTab;

final class EmiPlusPlusTabs {
    // Construction
    private EmiPlusPlusTabs() {}

    // Selected tab
    static CreativeModeTab selected() {
        if (!CreativeTabController.INSTANCE.isEnabled()) {
            return null;
        }
        CreativeTabEntry entry = CreativeTabController.INSTANCE.selectedTab();
        return entry == null || entry.isIndex() ? null : entry.getCreativeModeTab();
    }

    // Grouped stacks
    static Object groupOf(EmiIngredient stack) {
        return stack instanceof GroupedEmiStackWrapper wrapper ? wrapper.getGroupStack() : null;
    }

    static int borderColor(EmiIngredient stack) {
        return stack instanceof GroupedEmiStackWrapper wrapper ? wrapper.getBorderColor() : 0;
    }
}
