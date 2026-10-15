package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.mcexpanded.fancytabsections.FTSExampleMod;

@Mixin(value = FTSExampleMod.class, remap = false)
public class FTSExampleModMixin {

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/fml/loading/FMLLoader;isProduction()Z"))
    private boolean creativeretabbed$skipExampleTabs(Operation<Boolean> original) {
        return true;
    }
}
