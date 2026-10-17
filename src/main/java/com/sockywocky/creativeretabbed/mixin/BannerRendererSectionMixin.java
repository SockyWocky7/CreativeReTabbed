package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.sockywocky.creativeretabbed.client.SectionBanner;
import com.sockywocky.creativeretabbed.client.SmoothGrid;

import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

@Mixin(value = BannerRenderer.class, remap = false)
public class BannerRendererSectionMixin {
    @WrapMethod(method = "render")
    private static void creativeretabbed$glide(CreativeModeInventoryScreen screen, GuiGraphics g,
            List<Section<?>> sections, int mouseX, int mouseY, Operation<Void> original) {
        SmoothGrid.renderBanners(screen, g, sections, mouseX, mouseY,
                (s, gg, list, mx, my) -> original.call(s, gg, list, mx, my));
    }

    // Restyle foreign section banners
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/mcexpanded/fancytabsections/Section/Section;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;II)V"))
    private static void creativeretabbed$restyleForeign(Section<?> section, GuiGraphics g, Font font, int x, int y,
            Operation<Void> original) {
        SectionBanner.drawSection(g, font, x, y, section, true, () -> original.call(section, g, font, x, y));
    }
}
