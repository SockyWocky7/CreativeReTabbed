package com.sockywocky.creativeretabbed.mixin.jei;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.client.IconAtlas;

import mezz.jei.library.render.ItemStackRenderer;
import mezz.jei.library.render.batch.ItemStackBatchRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;

@Mixin(value = ItemStackBatchRenderer.class, remap = false)
public class JeiBatchIconMixin {

    // State
    @Unique
    private static boolean creativeretabbed$flushHooked;

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lmezz/jei/library/render/batch/ItemStackBatchRenderer;renderItem(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/entity/ItemRenderer;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;II)V"))
    private static void creativeretabbed$cachedIcon(ItemStackBatchRenderer self, GuiGraphics graphics,
            ItemRenderer itemRenderer, BakedModel model, ItemStack stack, int x, int y, Operation<Void> original) {
        if (!creativeretabbed$flushHooked || !IconAtlas.queue(stack, x, y)) {
            original.call(self, graphics, itemRenderer, model, stack, x, y);
        }
    }

    // Flush queued JEI icons. Wraps the call because newer JEI builds overwrite the arguments mid-method
    @WrapMethod(method = "render")
    private void creativeretabbed$flushIcons(GuiGraphics graphics, Minecraft minecraft, ItemRenderer itemRenderer,
            ItemStackRenderer stackRenderer, Operation<Void> original) {
        original.call(graphics, minecraft, itemRenderer, stackRenderer);
        creativeretabbed$flushHooked = true;
        IconAtlas.flushQuads(graphics);
    }
}
