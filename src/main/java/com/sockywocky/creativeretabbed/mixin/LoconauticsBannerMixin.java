package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.sockywocky.creativeretabbed.NativeHostHooks;
import com.sockywocky.creativeretabbed.client.nativesections.RowBanners;

@Pseudo
@Mixin(targets = {"com.lycoris.loconautics.client.gui.CreativeTabBanner",
        "com.lycoris.loconautics.client.gui.CreativeSectionBanners"}, remap = false)
public abstract class LoconauticsBannerMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private static void creativeretabbed$skipConvertedBanner(CallbackInfo ci) {
        if (NativeHostHooks.isConverted(RowBanners.LOCONAUTICS)) {
            ci.cancel();
        }
    }
}
