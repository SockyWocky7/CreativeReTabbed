package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.sockywocky.creativeretabbed.client.CollapseSync;
import com.sockywocky.creativeretabbed.client.CreativeTabTools;
import com.sockywocky.creativeretabbed.client.FastSectionRows;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.resources.ResourceLocation;

@Mixin(value = FTSInternal.class, remap = false)
public class FTSInternalSearchMixin {

    @Inject(method = "collapse", at = @At("RETURN"))
    private static void creativeretabbed$collapsed(Section<?> section, boolean playSound, CallbackInfo ci) {
        CollapseSync.changed(section, true);
    }

    @Inject(method = "expand", at = @At("RETURN"))
    private static void creativeretabbed$expanded(Section<?> section, boolean playSound, CallbackInfo ci) {
        CollapseSync.changed(section, false);
    }

    // Look up a section row quickly
    @Inject(method = "getRowForSection", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$rowForSection(Section<?> section,
            CallbackInfoReturnable<Integer> cir) {
        if (CreativeTabTools.filtering()) {
            cir.setReturnValue(-1);
            return;
        }
        cir.setReturnValue(FastSectionRows.rowFor(section));
    }

    // Check banner rows quickly
    @Inject(method = "isBannerRow", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$fastBannerRow(ResourceLocation tab, int row,
            CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(!CreativeTabTools.filtering() && FastSectionRows.isBannerRow(tab, row));
    }
}
