package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.HiddenStacks;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.minecraft.world.item.CreativeModeTab;

@Mixin(value = FTSInternal.class, remap = false)
public class FTSInternalApplyItemsMixin {

    // Drop hidden stacks from sections
    @Inject(method = "applyItems", at = @At("HEAD"))
    private static void creativeretabbed$leaveOutHiddenStacks(CreativeModeTab tab, CallbackInfo ci) {
        try {
            HiddenStacks.pruneSections(tab);
        } catch (Throwable t) {
            GuardLog.report("could not check which creative tab items another mod hides", t);
        }
    }
}
