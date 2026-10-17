package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.IconAtlas;
import com.sockywocky.creativeretabbed.client.SlotHighlight;
import com.sockywocky.creativeretabbed.client.SmoothGrid;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {

    // Skip the vanilla slot highlight
    @Inject(
            method = "renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;IIF)V",
            at = @At("HEAD"),
            cancellable = true)
    private void creativeretabbed$noDividerHighlight(GuiGraphics guiGraphics, Slot slot, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        if ((Object) this instanceof CreativeModeInventoryScreen) {
            ci.cancel();
        }
    }

    // Highlight helper
    private static boolean creativeretabbed$skipsHighlight(Slot slot) {
        return SmoothGrid.gliding() && SmoothGrid.isGridSlot(slot)
                || slot.getClass().getName().endsWith("CustomCreativeSlot") && !slot.hasItem();
    }

    // Glide grid slots while scrolling
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V"))
    private void creativeretabbed$glideGridSlot(AbstractContainerScreen<?> self, GuiGraphics guiGraphics,
            Slot slot, Operation<Void> original) {
        if (!(self instanceof CreativeModeInventoryScreen screen) || !SmoothGrid.gliding()
                || !SmoothGrid.isGridSlot(slot)) {
            original.call(self, guiGraphics, slot);
            return;
        }
        if (SmoothGrid.slotOutOfView(slot)) {
            return;
        }
        SmoothGrid.push(guiGraphics, screen);
        try {
            original.call(self, guiGraphics, slot);
        } finally {
            SmoothGrid.pop(guiGraphics);
        }
    }
    @WrapOperation(method = "renderSlotContents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;III)V"),
            require = 0)
    private void creativeretabbed$cachedSlotIcon(GuiGraphics guiGraphics, ItemStack stack, int x, int y, int seed,
            Operation<Void> original) {
        if (!((Object) this instanceof CreativeModeInventoryScreen) || !IconAtlas.draw(guiGraphics, stack, x, y, Config.IconSurface.CREATIVE_GRID)) {
            original.call(guiGraphics, stack, x, y, seed);
        }
    }
    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void creativeretabbed$slotHighlight(GuiGraphics guiGraphics, Slot slot, CallbackInfo ci) {
        if ((Object) this instanceof CreativeModeInventoryScreen && !creativeretabbed$skipsHighlight(slot)) {
            SlotHighlight.render(guiGraphics, slot);
        }
    }
}
