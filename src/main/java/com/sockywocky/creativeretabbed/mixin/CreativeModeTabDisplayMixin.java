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

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.ReTabbed;

@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabDisplayMixin {

    // Override the tab name
    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$nameOverride(CallbackInfoReturnable<Component> cir) {
        if (AbsorbedTabs.unfiltered()) {
            return;
        }
        ResourceLocation id = creativeretabbed$id();
        Component override = TabLayoutStore.hasOverrides() ? TabLayoutStore.nameOverride(id) : null;
        if (override == null) {
            override = ReTabbed.autoTabName(id);
        }
        if (override != null) {
            cir.setReturnValue(override);
        }
    }

    // Override the tab icon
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

    // Helpers
    private ResourceLocation creativeretabbed$id() {
        return BuiltInRegistries.CREATIVE_MODE_TAB.getKey((CreativeModeTab) (Object) this);
    }
}
