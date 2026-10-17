package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;

import com.sockywocky.creativeretabbed.client.SmoothGrid;

@Mixin(value = RenderSystem.class, remap = false)
public abstract class RenderSystemScissorMixin {

    // Keep the grid clip when scissoring
    @WrapMethod(method = "enableScissor")
    private static void creativeretabbed$keepGridClip(int x, int y, int width, int height,
            Operation<Void> original) {
        if (!SmoothGrid.clipping()) {
            original.call(x, y, width, height);
            return;
        }
        SmoothGrid.clipScissor(x, y, width, height, original::call);
    }

    // Restore the grid clip after scissoring
    @WrapMethod(method = "disableScissor")
    private static void creativeretabbed$restoreGridClip(Operation<Void> original) {
        if (!SmoothGrid.clipping()) {
            original.call();
            return;
        }
        SmoothGrid.restoreScissor(RenderSystem::enableScissor);
    }
}
