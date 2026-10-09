package com.sockywocky.creativeretabbed.client;

import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

final class SliderGlide {

    // Constants
    private static final double SMOOTHNESS = 0.5d;
    private static final double TICKS_PER_SECOND = 20d;
    private static final double SETTLED = 1.0e-4d;

    // State
    private boolean held;
    private double raw;
    private double displayed = Double.NaN;
    private long lastNanos = -1L;

    // Input
    void hold(double fraction) {
        held = true;
        raw = Mth.clamp(fraction, 0d, 1d);
    }

    void release() {
        held = false;
    }

    boolean held() {
        return held;
    }

    // Per-frame easing
    double frame(double committed) {
        long now = System.nanoTime();
        double dtSeconds = lastNanos < 0L ? 0d : Math.min(0.25d, (now - lastNanos) / 1_000_000_000d);
        lastNanos = now;
        if (held) {
            displayed = raw;
            return displayed;
        }
        if (Double.isNaN(displayed) || !Config.ANIM_ENABLED.get()) {
            displayed = committed;
            return displayed;
        }
        double decay = Math.pow(SMOOTHNESS, dtSeconds * TICKS_PER_SECOND);
        displayed = (displayed - committed) * decay + committed;
        if (Math.abs(displayed - committed) < SETTLED) {
            displayed = committed;
        }
        return displayed;
    }
}
