package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;

import com.sockywocky.creativeretabbed.client.WhiteTooltip;

@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsWhiteTooltipMixin {

    // Render tooltips with the white look
    @WrapMethod(method = "renderTooltipInternal")
    private void creativeretabbed$whiteTooltip(Font font, List<ClientTooltipComponent> components, int mouseX,
            int mouseY, ClientTooltipPositioner positioner, Operation<Void> original) {
        WhiteTooltip.render(positioner, () -> original.call(font, components, mouseX, mouseY, positioner));
    }
}
