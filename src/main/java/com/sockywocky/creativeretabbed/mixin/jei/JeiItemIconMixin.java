package com.sockywocky.creativeretabbed.mixin.jei;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.IconAtlas;

import mezz.jei.library.render.ItemStackRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

@Mixin(value = ItemStackRenderer.class, remap = false)
public class JeiItemIconMixin {

    @WrapOperation(method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private static void creativeretabbed$cachedIcon(GuiGraphics graphics, ItemStack stack, int x, int y,
            Operation<Void> original) {
        if (!IconAtlas.draw(graphics, stack, x, y, Config.IconSurface.JEI)) {
            original.call(graphics, stack, x, y);
        }
    }
}
