package com.sockywocky.creativeretabbed.client;

import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public final class ScreenSwoosh {

    // Directions
    public static final int FORWARD = 1;
    public static final int BACK = -1;

    // Timing and travel
    private static final int EXIT_MS = 147;
    private static final int HOLD_MS = 0;
    private static final int ENTER_MS = 170;
    private static final float TRAVEL = 40f;
    private static final boolean DEPTH_VERTICAL = true;
    private static final int DEPTH_SIGN = 1;

    // Own package and arming grace
    private static final String OWN_PACKAGE = "com.sockywocky.creativeretabbed.";
    private static final long ARM_GRACE_MS = 750;

    // Phase
    private enum Phase { IDLE, EXIT, ENTER_ARMED, ENTER }

    // State
    private static Phase phase = Phase.IDLE;
    private static long started;
    private static int direction = FORWARD;
    private static boolean vertical;
    private static Supplier<Screen> pending;
    private static boolean swapScheduled;
    private static boolean fadeOnly;
    private static int enterMs = ENTER_MS;

    // Construction
    private ScreenSwoosh() {
    }

    // Queries
    private static boolean enabled() {
        return Config.animOn(Config.ANIM_MENU_SLIDE);
    }

    public static boolean busy() {
        return phase != Phase.IDLE;
    }

    // Starting transitions
    public static void push(Supplier<Screen> next) {
        start(next, FORWARD, false);
    }

    public static void pull(Supplier<Screen> next) {
        start(next, BACK, false);
    }

    public static void drill(Supplier<Screen> next) {
        start(next, DEPTH_SIGN * FORWARD, DEPTH_VERTICAL);
    }

    public static void surface(Supplier<Screen> next) {
        start(next, DEPTH_SIGN * BACK, DEPTH_VERTICAL);
    }

    // Reveal without a screen swap
    public static void reveal() {
        reveal(ENTER_MS);
    }

    public static void reveal(int fadeMs) {
        if (busy() || !enabled()) {
            return;
        }
        enterMs = fadeMs;
        direction = DEPTH_SIGN * FORWARD;
        vertical = DEPTH_VERTICAL;
        fadeOnly = true;
        pending = null;
        swapScheduled = true;
        phase = Phase.ENTER_ARMED;
        started = System.currentTimeMillis();
    }

    // Start helper
    private static void start(Supplier<Screen> next, int dir, boolean onYAxis) {
        if (next == null) {
            return;
        }
        if (busy()) {
            return;
        }
        if (!enabled()) {
            Minecraft.getInstance().setScreen(next.get());
            return;
        }
        direction = dir;
        vertical = onYAxis;
        fadeOnly = false;
        enterMs = ENTER_MS;
        pending = next;
        swapScheduled = false;
        phase = Phase.EXIT;
        started = System.currentTimeMillis();
    }

    // Per-frame update
    public static void update() {
        if (phase == Phase.IDLE) {
            return;
        }
        long now = System.currentTimeMillis();
        long elapsed = now - started;
        if (phase == Phase.EXIT) {
            if (!swapScheduled && elapsed >= EXIT_MS + HOLD_MS) {
                swapScheduled = true;
                Supplier<Screen> next = pending;
                pending = null;
                Minecraft.getInstance().tell(() -> {
                    phase = Phase.ENTER_ARMED;
                    started = System.currentTimeMillis();
                    Minecraft.getInstance().setScreen(next.get());
                });
            }
        } else if (phase == Phase.ENTER_ARMED) {
            if (ours(Minecraft.getInstance().screen)) {
                phase = Phase.ENTER;
                started = now;
            } else if (elapsed >= ARM_GRACE_MS) {
                phase = Phase.IDLE;
            }
        } else if (elapsed >= enterMs) {
            phase = Phase.IDLE;
        }
    }

    // Screen ownership
    public static boolean appliesTo(Screen screen) {
        return (phase == Phase.EXIT || phase == Phase.ENTER) && ours(screen);
    }

    private static boolean ours(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(OWN_PACKAGE);
    }

    // Render pass flags
    private static boolean backgroundPass;
    private static boolean screenPass;

    public static void setBackgroundPass(boolean value) {
        backgroundPass = value;
    }

    public static void setScreenPass(boolean value) {
        screenPass = value;
    }

    // Fade and offsets
    public static float fadeMultiplier() {
        if (phase == Phase.IDLE || backgroundPass || !screenPass) {
            return 1f;
        }
        if (phase == Phase.ENTER_ARMED) {
            return ours(Minecraft.getInstance().screen) ? 0f : 1f;
        }
        return appliesTo(Minecraft.getInstance().screen) ? opacity() : 1f;
    }

    public static float offsetX() {
        return vertical ? 0f : travelOffset();
    }

    public static float offsetY() {
        return vertical ? travelOffset() : 0f;
    }

    // Travel and opacity
    private static float travelOffset() {
        if (fadeOnly || (phase != Phase.EXIT && phase != Phase.ENTER)) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - started;
        if (phase == Phase.EXIT) {
            float t = progress(elapsed, EXIT_MS);
            return -direction * TRAVEL * exitCurve(t);
        }
        float t = progress(elapsed, enterMs);
        return direction * TRAVEL * (1f - enterCurve(t));
    }

    public static float opacity() {
        if (phase == Phase.ENTER_ARMED) {
            return 0f;
        }
        if (phase == Phase.IDLE) {
            return 1f;
        }
        long elapsed = System.currentTimeMillis() - started;
        if (phase == Phase.EXIT) {
            return 1f - progress(elapsed, EXIT_MS);
        }
        return progress(elapsed, Math.max(1, Math.round(enterMs * 0.8f)));
    }

    // Easing helpers
    private static float progress(long elapsed, long span) {
        return Mth.clamp(elapsed / (float) Math.max(1L, span), 0f, 1f);
    }

    private static float exitCurve(float t) {
        return t * t * t;
    }

    private static float enterCurve(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }
}
