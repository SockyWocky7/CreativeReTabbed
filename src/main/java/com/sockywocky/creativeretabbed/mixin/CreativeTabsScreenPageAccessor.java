package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;

@Mixin(CreativeTabsScreenPage.class)
public interface CreativeTabsScreenPageAccessor {
    @Accessor("tabs")
    List<CreativeModeTab> creativeretabbed$tabs();
}
