package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.IndexPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

@Mixin(value = IndexPanel.class, remap = false)
public class IndexPanelMixin {

    // Skip drawing the index panel
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$suppressNativePanel(CreativeModeInventoryScreen screen, GuiGraphics g,
            List<Section<?>> sections, int mouseX, int mouseY, CallbackInfo ci) {
        ci.cancel();
    }

    // Ignore index panel clicks
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$suppressNativeClick(CreativeModeInventoryScreen screen,
            List<Section<?>> sections, float scrollOffs, double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    // Ignore index panel scrolling
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$suppressNativeScroll(CreativeModeInventoryScreen screen,
            List<Section<?>> sections, double mouseX, double mouseY, double scrollY,
            CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
