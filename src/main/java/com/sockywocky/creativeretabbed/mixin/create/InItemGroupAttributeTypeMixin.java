package com.sockywocky.creativeretabbed.mixin.create;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;

import net.minecraft.world.item.CreativeModeTab;

@Mixin(targets = "com.simibubi.create.content.logistics.item.filter.attribute.attributes.InItemGroupAttribute$Type",
        remap = false)
public class InItemGroupAttributeTypeMixin {

    // Include folded tabs in filter attributes
    @WrapOperation(method = "getAllAttributes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CreativeModeTabs;tabs()Ljava/util/List;"))
    private List<CreativeModeTab> creativeretabbed$includeFoldedTabs(Operation<List<CreativeModeTab>> original) {
        return AbsorbedTabs.unfiltered(original::call);
    }
}
