package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

@Mixin(CreativeModeTabs.class)
public interface CreativeModeTabsAccessor {
    @Accessor("CACHED_PARAMETERS")
    static void setCachedParameters(CreativeModeTab.ItemDisplayParameters params) {
        throw new AssertionError();
    }

    @Accessor("CACHED_PARAMETERS")
    static CreativeModeTab.ItemDisplayParameters getCachedParameters() {
        throw new AssertionError();
    }
}
