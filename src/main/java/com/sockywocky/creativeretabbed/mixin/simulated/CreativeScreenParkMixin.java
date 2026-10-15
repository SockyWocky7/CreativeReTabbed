package com.sockywocky.creativeretabbed.mixin.simulated;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;

@Mixin(CreativeModeInventoryScreen.class)
public class CreativeScreenParkMixin {
    // Park native painter rows during render
    @WrapMethod(method = "render")
    private void creativeretabbed$parkNativePainters(GuiGraphics graphics, int mouseX, int mouseY,
            float partialTick, Operation<Void> original) {
        CreativeModeTab selected = CreativeModeInventoryScreenAccessor.getSelectedTab();
        boolean park = selected != null && SimulatedSupport.isLoaded()
                && NativeRegistry.isConvertedHost(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selected));
        if (!park) {
            original.call(graphics, mouseX, mouseY, partialTick);
            return;
        }
        int previous = SimulatedSource.parkRows();
        try {
            original.call(graphics, mouseX, mouseY, partialTick);
        } finally {
            SimulatedSource.restoreRows(previous);
        }
    }
}
