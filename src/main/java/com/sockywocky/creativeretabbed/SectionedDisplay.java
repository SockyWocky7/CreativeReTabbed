package com.sockywocky.creativeretabbed;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class SectionedDisplay {

    // Construction
    private SectionedDisplay() {}

    // Locking
    public static void lock(CreativeModeTab tab) {
        if (!(tab instanceof CreativeModeTabAccessor accessor)) {
            return;
        }
        Collection<ItemStack> raw = accessor.creativeretabbed$rawDisplayItems();
        if (raw == null || raw.isEmpty() || raw instanceof Locked) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (id == null || !FancyTabSections.REGISTERED_TABS.containsKey(id)) {
            return;
        }
        accessor.creativeretabbed$setRawDisplayItems(new Locked(new ArrayList<>(raw)));
    }

    // Read-only slot list
    private static final class Locked extends AbstractList<ItemStack> implements RandomAccess {
        private final List<ItemStack> slots;

        private Locked(List<ItemStack> slots) {
            this.slots = slots;
        }

        @Override
        public ItemStack get(int index) {
            return slots.get(index);
        }

        @Override
        public int size() {
            return slots.size();
        }
    }
}
