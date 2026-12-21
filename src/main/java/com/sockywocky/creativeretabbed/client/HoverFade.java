package com.sockywocky.creativeretabbed.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiConsumer;

import com.sockywocky.creativeretabbed.Config;

public final class HoverFade {

    // Fade lengths
    private static final float FADE_IN_MS = 70f;
    private static final float FADE_OUT_MS = 180f;

    // State
    private final Map<Object, Float> strength = new HashMap<>();
    private Object hovered;
    private long lastFrame = -1L;

    // Reset
    public void reset() {
        strength.clear();
        hovered = null;
        lastFrame = -1L;
    }

    // Per-frame update
    public void frame(Object key) {
        long now = System.currentTimeMillis();
        float dt = lastFrame < 0 ? 0f : Math.min(now - lastFrame, 100L);
        lastFrame = now;
        hovered = key;
        if (!Config.animOn(Config.ANIM_ITEM_HIGHLIGHT)) {
            strength.clear();
            if (key != null) {
                strength.put(key, 1f);
            }
            return;
        }
        if (key != null) {
            strength.put(key, Math.min(1f, strength.getOrDefault(key, 0f) + rate(dt, FADE_IN_MS)));
        }
        if (strength.isEmpty()) {
            return;
        }
        float out = rate(dt, FADE_OUT_MS);
        Iterator<Map.Entry<Object, Float>> it = strength.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Object, Float> entry = it.next();
            if (entry.getKey().equals(hovered)) {
                continue;
            }
            float left = entry.getValue() - out;
            if (left <= 0f) {
                it.remove();
            } else {
                entry.setValue(left);
            }
        }
    }

    // Queries
    public float strength(Object key) {
        if (strength.isEmpty()) {
            return 0f;
        }
        Float s = strength.get(key);
        return s == null ? 0f : s;
    }

    public int tint(int argb, Object key) {
        return scale(argb, strength(key));
    }

    public void forEachActive(BiConsumer<Object, Float> action) {
        if (!strength.isEmpty()) {
            strength.forEach(action);
        }
    }

    // Static helpers
    public static float step(float current, boolean on, float dtMs) {
        if (!Config.animOn(Config.ANIM_ITEM_HIGHLIGHT)) {
            return on ? 1f : 0f;
        }
        float dt = Math.min(dtMs, 100f);
        return on ? Math.min(1f, current + rate(dt, FADE_IN_MS))
                : Math.max(0f, current - rate(dt, FADE_OUT_MS));
    }

    private static float rate(float dt, float ms) {
        return ms <= 0f ? 1f : dt / ms;
    }

    public static int scale(int argb, float strength) {
        int alpha = Math.round((argb >>> 24) * strength);
        return alpha <= 0 ? 0 : (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
