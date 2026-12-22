package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import com.sockywocky.creativeretabbed.Config;

public final class Sfx {

    // Constants
    private static final long STEP_THROTTLE_MS = 45L;
    private static final long SLIDE_THROTTLE_MS = 55L;
    private static final int PICKUP_STEPS = 20;

    // State
    private static long lastStep;
    private static long lastSlide;

    private Sfx() {}

    // Helpers
    private static void play(SoundEvent sound, float pitch, float volume) {
        if (!Config.SFX_ENABLED.get() || TourMirror.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // Sound effects
    public static void grab() {
        play(SoundEvents.LEVER_CLICK, 0.90f, 0.35f);
    }

    public static void drop() {
        play(SoundEvents.LEVER_CLICK, 0.70f, 0.35f);
    }

    public static void snap() {
        play(SoundEvents.LEVER_CLICK, 1.5f, 0.30f);
    }

    public static void thud() {
        play(SoundEvents.BARREL_CLOSE, 1.35f, 0.45f);
    }

    public static void spill() {
        play(SoundEvents.BUNDLE_DROP_CONTENTS, 0.9f, 0.9f);
    }

    public static void crack() {
        play(SoundEvents.ITEM_BREAK, 0.8f, 0.7f);
    }

    public static void step() {
        long now = System.currentTimeMillis();
        if (now - lastStep < STEP_THROTTLE_MS) {
            return;
        }
        lastStep = now;
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.7f, 0.18f);
    }

    public static void slide(double fraction) {
        long now = System.currentTimeMillis();
        if (now - lastSlide < SLIDE_THROTTLE_MS) {
            return;
        }
        lastSlide = now;
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.09f);
    }

    public static void pickup(int index) {
        int step = Math.min(Math.max(index, 0), PICKUP_STEPS);
        play(SoundEvents.ITEM_PICKUP, 1.00f + 0.045f * step, 0.22f);
    }
}
