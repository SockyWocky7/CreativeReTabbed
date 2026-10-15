package com.sockywocky.creativeretabbed.mixin.emi;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.IconAtlas;

import dev.emi.emi.api.stack.ItemEmiStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

@Mixin(value = ItemEmiStack.class, remap = false)
public class EmiItemIconMixin {

    // Draw EMI icons from the atlas
    @WrapOperation(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIFI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private void creativeretabbed$cachedIcon(GuiGraphics graphics, ItemStack stack, int x, int y,
            Operation<Void> original) {
        if (!IconAtlas.draw(graphics, stack, x, y, Config.IconSurface.EMI)) {
            original.call(graphics, stack, x, y);
        }
    }
}
