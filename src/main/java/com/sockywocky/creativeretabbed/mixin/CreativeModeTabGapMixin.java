package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.item.CreativeModeTab;

import com.sockywocky.creativeretabbed.GapTabs;

@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabGapMixin {

    // Hide gap tabs
    @Inject(method = "shouldDisplay", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$gapHidden(CallbackInfoReturnable<Boolean> cir) {
        if (GapTabs.is((CreativeModeTab) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
