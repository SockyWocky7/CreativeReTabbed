package com.sockywocky.creativeretabbed.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.util.FormattedCharSequence;

import com.sockywocky.creativeretabbed.client.TourMirror;

@Mixin(Screen.class)
public abstract class ScreenTooltipCaptureMixin {

    // Capture mirror tooltips
    @Inject(method = "setTooltipForNextRenderPass(Ljava/util/List;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$captureMirrorTooltip(List<FormattedCharSequence> tooltip,
            ClientTooltipPositioner positioner, boolean override, CallbackInfo ci) {
        if (TourMirror.captureTooltip(tooltip)) {
            ci.cancel();
        }
    }
}
