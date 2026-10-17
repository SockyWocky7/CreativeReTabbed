package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

public final class UiSound {

    // Construction
    private UiSound() {}

    // Playback
    public static void click() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() != null && !TourMirror.active()) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }
}
