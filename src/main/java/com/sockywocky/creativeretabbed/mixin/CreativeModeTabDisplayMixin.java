package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.TabLayoutStore;

@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabDisplayMixin {

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$nameOverride(CallbackInfoReturnable<Component> cir) {
        if (!TabLayoutStore.hasOverrides()) {
            return;
        }
        Component override = TabLayoutStore.nameOverride(creativeretabbed$id());
        if (override != null) {
            cir.setReturnValue(override);
        }
    }

    @Inject(method = "getIconItem", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$iconOverride(CallbackInfoReturnable<ItemStack> cir) {
        if (!TabLayoutStore.hasOverrides()) {
            return;
        }
        ItemStack override = TabLayoutStore.iconOverride(creativeretabbed$id());
        if (override != null) {
            cir.setReturnValue(override);
        }
    }

    private ResourceLocation creativeretabbed$id() {
        return BuiltInRegistries.CREATIVE_MODE_TAB.getKey((CreativeModeTab) (Object) this);
    }
}
