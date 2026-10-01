package com.sockywocky.creativeretabbed.mixin;

import java.util.Collection;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(CreativeModeTab.class)
public interface CreativeModeTabAccessor {
    @Accessor("iconItemStack")
    void setIconItemStack(ItemStack stack);

    @Accessor("displayItemsGenerator")
    CreativeModeTab.DisplayItemsGenerator getDisplayItemsGenerator();

    @Accessor("displayItemsSearchTab")
    Set<ItemStack> getDisplayItemsSearchTab();

    @Accessor("displayItems")
    Collection<ItemStack> creativeretabbed$rawDisplayItems();

    @Accessor("displayItems")
    void creativeretabbed$setRawDisplayItems(Collection<ItemStack> items);

    @Accessor("displayItemsSearchTab")
    void setDisplayItemsSearchTab(Set<ItemStack> items);
}
