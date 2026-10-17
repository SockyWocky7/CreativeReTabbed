package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.sounds.SoundManager;

import com.sockywocky.creativeretabbed.client.TourMirror;

@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetMuteMixin {

    // Mute click sound on tour mirrors
    @Inject(method = "playDownSound", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$muteMirror(SoundManager manager, CallbackInfo ci) {
        if (TourMirror.active()) {
            ci.cancel();
        }
    }
}
