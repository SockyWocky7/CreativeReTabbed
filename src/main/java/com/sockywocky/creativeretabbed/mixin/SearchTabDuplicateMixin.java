package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mixin(value = BuildCreativeModeTabContentsEvent.class, remap = false)
public abstract class SearchTabDuplicateMixin {

    @Shadow
    @Final
    private ResourceKey<CreativeModeTab> tabKey;

    // Let mods re-add items a layout already made searchable
    @Inject(method = "assertNewEntryDoesNotAlreadyExists", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$allowSearchDuplicates(CallbackInfo ci) {
        if (CreativeModeTabs.SEARCH.equals(tabKey)) {
            ci.cancel();
        }
    }
}
