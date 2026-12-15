package com.sockywocky.creativeretabbed.mixin.create;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.OriginalTabContents;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(targets = "com.simibubi.create.content.logistics.item.filter.attribute.attributes.InItemGroupAttribute",
        remap = false)
public class InItemGroupAttributeMixin {

    // Match the original contents
    @WrapOperation(method = "tabContainsItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CreativeModeTab;contains(Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean creativeretabbed$originalContents(CreativeModeTab tab, ItemStack stack,
            Operation<Boolean> original) {
        return OriginalTabContents.contains(tab, stack, () -> original.call(tab, stack));
    }

    // Show the original name
    @WrapOperation(method = "getTranslationParameters", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CreativeModeTab;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component creativeretabbed$originalName(CreativeModeTab tab, Operation<Component> original) {
        return AbsorbedTabs.unfiltered(() -> original.call(tab));
    }
}
