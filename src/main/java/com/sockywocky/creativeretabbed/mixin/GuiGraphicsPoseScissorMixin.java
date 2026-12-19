package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphics;

import com.sockywocky.creativeretabbed.client.ScreenSwoosh;
import com.sockywocky.creativeretabbed.client.TourMirror;

@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsPoseScissorMixin {

    // Use the pose-aware scissor when active
    @Inject(method = "enableScissor", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$poseScissor(int minX, int minY, int maxX, int maxY, CallbackInfo ci) {
        if (TourMirror.scissor((GuiGraphics) (Object) this, minX, minY, maxX, maxY)
                || ScreenSwoosh.slideScissor((GuiGraphics) (Object) this, minX, minY, maxX, maxY)) {
            ci.cancel();
        }
    }
}
