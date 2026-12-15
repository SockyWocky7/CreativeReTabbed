package com.sockywocky.creativeretabbed.client.simulated;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.simulated_team.simulated.client.sections.SimulatedSection;
import dev.simulated_team.simulated.index.SimResourceManagers;
import dev.simulated_team.simulated.registrate.SimulatedRegistrate;
import dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab;
import dev.simulated_team.simulated.service.SimTabService;
import foundry.veil.api.client.color.Color;
import foundry.veil.api.client.color.Colorc;

import com.sockywocky.creativeretabbed.OriginalTabContents;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class SimulatedSource {

    // Constants
    public static final int PARKED_ROW = Integer.MIN_VALUE / 2;

    // State
    private static Method padMenuItems;
    private static boolean padResolved;
    private static boolean capturing;

    // Declared section type
    public record Declared(ResourceLocation id, int priority, ResourceLocation sprite, boolean hoverOnly,
            Component title, int color, int secondary, int background) {}

    // Construction
    private SimulatedSource() {}

    // Hub tab and sections
    public static ResourceLocation hubTabId() {
        CreativeModeTab tab = SimTabService.INSTANCE.getCreativeTab();
        return tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
    }

    public static List<Declared> declared() {
        List<Declared> out = new ArrayList<>();
        for (SimulatedSection section : SimResourceManagers.SIMULATED_SECTION.sortedEntries()) {
            ResourceLocation id = SimResourceManagers.SIMULATED_SECTION.getId(section);
            if (id != null) {
                out.add(describe(id, section));
            }
        }
        return out;
    }

    public static Declared declared(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        SimulatedSection section = SimResourceManagers.SIMULATED_SECTION.get(id);
        return section == null ? null : describe(id, section);
    }

    public static ResourceLocation sectionOf(Item item) {
        return item == null ? null : SimulatedRegistrate.ITEM_TO_SECTION.get(BuiltInRegistries.ITEM.getKey(item));
    }

    public static Set<ResourceLocation> sectionsInUse() {
        return new HashSet<>(SimulatedRegistrate.ITEM_TO_SECTION.values());
    }

    public static boolean isCapturing() {
        return capturing;
    }

    public static void captureHub(List<ItemStack> display, List<ItemStack> search) {
        capturing = true;
        try {
            SimulatedCreativeTab.processItems(display::add, search::add);
            OriginalTabContents.recordStacks(SimTabService.INSTANCE.getCreativeTab(), search);
        } finally {
            capturing = false;
        }
        Method pad = padMethod();
        if (pad != null) {
            try {
                pad.invoke(null, display);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Simulated's padMenuItems failed", e);
            }
        }
    }

    private static Method padMethod() {
        if (!padResolved) {
            padResolved = true;
            try {
                padMenuItems = SimulatedCreativeTab.class.getMethod("padMenuItems", List.class);
            } catch (NoSuchMethodException e) {
                padMenuItems = null;
            }
        }
        return padMenuItems;
    }

    // Banner animation
    public static void setPlaying(ResourceLocation sprite, boolean playing) {
        if (sprite != null) {
            SimulatedCreativeTab.setPlaying(sprite, playing);
        }
    }

    // Row parking
    public static int parkRows() {
        int previous = SimulatedCreativeTab.CURRENT_ROW;
        SimulatedCreativeTab.CURRENT_ROW = PARKED_ROW;
        return previous;
    }

    public static void restoreRows(int previous) {
        SimulatedCreativeTab.CURRENT_ROW = previous;
    }

    public static void scrollKeepingPark(Runnable scroll) {
        boolean parked = SimulatedCreativeTab.CURRENT_ROW == PARKED_ROW;
        scroll.run();
        if (parked) {
            SimulatedCreativeTab.CURRENT_ROW = PARKED_ROW;
        }
    }

    // Helpers
    private static Declared describe(ResourceLocation id, SimulatedSection section) {
        SimulatedSection.Title title = section.title();
        Colorc light = title.color();
        Colorc dark = title.secondaryColor().orElse(light.darken(0.2F, new Color()));
        return new Declared(id, section.priority(), section.sprite(), section.animateOnHover(), title.text(),
                light.argb(), dark.argb(), title.background().argb());
    }
}
