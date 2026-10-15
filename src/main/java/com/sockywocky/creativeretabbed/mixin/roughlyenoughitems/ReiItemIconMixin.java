package com.sockywocky.creativeretabbed.mixin.roughlyenoughitems;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.IconAtlas;

import me.shedaniel.rei.plugin.client.entry.ItemEntryDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

@Mixin(value = ItemEntryDefinition.ItemEntryRenderer.class, remap = false)
public class ReiItemIconMixin {

    // Draw REI icons from the atlas
    @WrapOperation(method = {
            "render(Lme/shedaniel/rei/api/common/entry/EntryStack;Lnet/minecraft/client/gui/GuiGraphics;Lme/shedaniel/math/Rectangle;IIF)V",
            "renderBase(Lme/shedaniel/rei/api/common/entry/EntryStack;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lme/shedaniel/math/Rectangle;IIF)V"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V"))
    private void creativeretabbed$cachedIcon(ItemRenderer itemRenderer, ItemStack stack, ItemDisplayContext context,
            boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model,
            Operation<Void> original) {
        if (!IconAtlas.drawUnit(pose, stack, Config.IconSurface.REI)) {
            original.call(itemRenderer, stack, context, leftHand, pose, buffers, light, overlay, model);
        }
    }
}
