package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.client.RecipeTabMotion;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@Mixin(RecipeBookTabButton.class)
public abstract class RecipeBookTabButtonMixin {

    // Animate the whole tab button
    @WrapMethod(method = "renderWidget")
    private void creativeretabbed$tabMotion(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            Operation<Void> original) {
        RecipeTabMotion.render((RecipeBookTabButton) (Object) this,
                () -> original.call(graphics, mouseX, mouseY, partialTick));
    }

    // Animate the tab sprite
    @WrapOperation(
            method = "renderWidget",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"),
            require = 0)
    private void creativeretabbed$tabSpriteMotion(GuiGraphics graphics, ResourceLocation sprite, int x, int y,
            int width, int height, Operation<Void> original) {
        RecipeTabMotion.sprite(graphics, () -> original.call(graphics, sprite, x, y, width, height));
    }

    // Animate the tab icon
    @WrapOperation(
            method = "renderIcon",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;II)V"),
            require = 0)
    private void creativeretabbed$tabIconMotion(GuiGraphics graphics, ItemStack stack, int x, int y,
            Operation<Void> original) {
        RecipeTabMotion.icon(graphics, () -> original.call(graphics, stack, x, y));
    }
}
