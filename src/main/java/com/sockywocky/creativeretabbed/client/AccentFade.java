package com.sockywocky.creativeretabbed.client;

import net.minecraft.util.Mth;

final class AccentFade {

    // Constants
    static final int FADE_MS = 260;
    static final int CLOSED_MS = 1000;
    static final int MAX_STEP_MS = 40;

    // State
    private Shade from;
    private Shade to;
    private float progress = 1f;
    private long lastSeen;

    record Shade(float hue, float saturation, float value) {
        Shade mix(Shade other, float t) {
            return new Shade(Mth.lerp(t, hue, other.hue), Mth.lerp(t, saturation, other.saturation),
                    Mth.lerp(t, value, other.value));
        }
    }

    // Per-draw update
    Shade toward(Shade target, long now, boolean animate) {
        long step = now - lastSeen;
        lastSeen = now;
        if (to == null || !animate || step > CLOSED_MS) {
            from = target;
            to = target;
            progress = 1f;
            return target;
        }
        if (!target.equals(to)) {
            from = shown();
            to = target;
            progress = 0f;
            return from;
        }
        if (progress < 1f) {
            progress = Math.min(1f, progress + Mth.clamp(step, 0, MAX_STEP_MS) / (float) FADE_MS);
        }
        return shown();
    }

    private Shade shown() {
        return progress >= 1f ? to : from.mix(to, progress * progress * (3f - 2f * progress));
    }
}
