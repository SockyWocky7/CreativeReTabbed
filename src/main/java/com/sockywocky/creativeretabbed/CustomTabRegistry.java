package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.sockywocky.creativeretabbed.mixin.CreativeModeTabAccessor;

public final class CustomTabRegistry {

    // Registry
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ReTabbed.MODID);

    private static final List<DeferredHolder<CreativeModeTab, CreativeModeTab>> HOLDERS = new ArrayList<>();

    // Setup
    private CustomTabRegistry() {}

    public static void register(IEventBus modEventBus) {
        TabLayoutStore.load();
        int count = TabLayoutStore.registeredSlotCount();
        for (int i = 0; i < count; i++) {
            final int slot = i;
            HOLDERS.add(TABS.register(TabLayout.SLOT_PREFIX + slot, () -> CreativeModeTab.builder()
                    .title(LiveTabName.of(TabLayout.idForSlot(slot)))
                    .icon(() -> iconFor(slot))
                    .displayItems((params, output) -> fill(slot, output))
                    .build()));
        }
        TABS.register(modEventBus);
        ReTabbed.LOGGER.debug("[CRT] registered {} custom tab slots ({} in use)",
                count, TabLayoutStore.usedSlotCount());
    }

    // Slot queries
    public static boolean isCustomTab(ResourceLocation id) {
        return TabLayout.slotOf(id) >= 0;
    }

    public static CreativeModeTab tabForSlot(int slot) {
        return slot >= 0 && slot < HOLDERS.size() ? HOLDERS.get(slot).get() : null;
    }

    // Icon cache
    public static void invalidateIcon(ResourceLocation id) {
        CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab != null) {
            ((CreativeModeTabAccessor) tab).setIconItemStack(null);
        }
    }

    // Tab icon and contents
    private static ItemStack iconFor(int slot) {
        TabLayout tab = TabLayoutStore.bySlot(slot);
        return tab == null ? new ItemStack(Items.BARRIER) : tab.iconStack();
    }

    private static void fill(int slot, CreativeModeTab.Output output) {
        TabLayout tab = TabLayoutStore.bySlot(slot);
        if (tab == null) {
            return;
        }
        var unique = ItemStackLinkedSet.createTypeAndComponentsSet();
        unique.addAll(tab.resolvedItems());
        unique.forEach(output::accept);
    }
}
