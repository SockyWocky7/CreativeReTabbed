package com.sockywocky.creativeretabbed.mixin.create;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.OriginalTabContents;

import net.minecraft.world.item.CreativeModeTab;

@Mixin(targets = "com.simibubi.create.content.logistics.item.filter.attribute.attributes.InItemGroupAttribute$Type",
        remap = false)
public class InItemGroupAttributeTypeMixin {

    // List the original tabs
    @WrapOperation(method = "getAllAttributes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/CreativeModeTabs;tabs()Ljava/util/List;"))
    private List<CreativeModeTab> creativeretabbed$includeFoldedTabs(Operation<List<CreativeModeTab>> original) {
        return OriginalTabContents.tabs(AbsorbedTabs.unfiltered(original::call));
    }
}
