package com.sockywocky.creativeretabbed;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GapTabs {

    // Constants
    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "gap");

    // State
    private static CreativeModeTab instance;

    private GapTabs() {}

    // Lookup
    public static CreativeModeTab tab() {
        if (instance == null) {
            instance = CreativeModeTab.builder()
                    .title(Component.empty())
                    .icon(() -> new ItemStack(Items.BARRIER))
                    .build();
        }
        return instance;
    }

    public static boolean is(CreativeModeTab tab) {
        return tab != null && tab == instance;
    }
}
