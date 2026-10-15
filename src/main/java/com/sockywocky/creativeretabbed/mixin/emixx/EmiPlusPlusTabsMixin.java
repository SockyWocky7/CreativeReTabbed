package com.sockywocky.creativeretabbed.mixin.emixx;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;

import net.minecraft.world.item.CreativeModeTab;

@Mixin(targets = "concerrox.minecraft.emiplusplus.creativetabs.CreativeTabController", remap = false)
public class EmiPlusPlusTabsMixin {

    // Hide folded tabs from the EMI++ list
    @WrapOperation(method = "reload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CreativeModeTab;shouldDisplay()Z"))
    private boolean creativeretabbed$hideFoldedTabs(CreativeModeTab tab, Operation<Boolean> original) {
        return !AbsorbedTabs.contains(tab) && original.call(tab);
    }
}
