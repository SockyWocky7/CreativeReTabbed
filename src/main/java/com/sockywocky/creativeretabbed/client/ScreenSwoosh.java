package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public final class ScreenSwoosh {

    // Directions
    public static final int FORWARD = 1;
    public static final int BACK = -1;

    // Timing and travel
    private static final int EXIT_MS = 90;
    private static final int ENTER_MS = 200;
    private static final float TRAVEL = 24f;
    private static final float HELD_TRAVEL = 16f;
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

    private static boolean keepPanels;
    private static List<SwooshPanels.Panel> fromPanels = List.of();
    private static List<HeldPanel> heldPanels = List.of();

    private record HeldPanel(SwooshPanels.Panel rest, SwooshPanels.Panel drawn) {}

    private static GuiGraphics frame;
    private static float frameOffset;
    private static float frameOpacity = 1f;
    private static HeldPanel contentPanel;
    private static boolean rawScissor;
    private static final List<Runnable> PINNED = new ArrayList<>();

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
        push(next, false);
    }

    public static void pull(Supplier<Screen> next) {
        pull(next, false);
    }

    public static void push(Supplier<Screen> next, boolean keepPanels) {
        start(next, FORWARD, false, keepPanels);
    }

    public static void pull(Supplier<Screen> next, boolean keepPanels) {
        start(next, BACK, false, keepPanels);
    }

    public static void drill(Supplier<Screen> next) {
        start(next, DEPTH_SIGN * FORWARD, DEPTH_VERTICAL, false);
    }

    public static void surface(Supplier<Screen> next) {
        start(next, DEPTH_SIGN * BACK, DEPTH_VERTICAL, false);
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
        keepPanels = false;
        fromPanels = List.of();
        pending = null;
        swapScheduled = true;
        phase = Phase.ENTER_ARMED;
        started = System.currentTimeMillis();
    }

    // Start helper
    private static void start(Supplier<Screen> next, int dir, boolean onYAxis, boolean keep) {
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
        fromPanels = keep ? panelsOf(Minecraft.getInstance().screen) : List.of();
        keepPanels = !fromPanels.isEmpty();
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
            if (!swapScheduled && elapsed >= EXIT_MS) {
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
            if (!ours(Minecraft.getInstance().screen) && elapsed >= ARM_GRACE_MS) {
                phase = Phase.IDLE;
            }
        } else if (elapsed >= enterMs) {
            phase = Phase.IDLE;
        }
    }

    private static void frameDrawn() {
        if (phase == Phase.ENTER_ARMED) {
            phase = Phase.ENTER;
            started = System.currentTimeMillis();
        }
    }

    // Screen ownership
    public static boolean appliesTo(Screen screen) {
        return busy() && ours(screen);
    }

    private static boolean ours(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(OWN_PACKAGE);
    }

    // Frame passes
    public static void beginFrame(GuiGraphics g) {
        frame = g;
        frameOpacity = fade();
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        frameOffset = (float) (Math.round(travelOffset() * scale) / scale);
    }

    public static void endFrame(GuiGraphics g, boolean captured) {
        endClip(g);
        frame = null;
        heldPanels = List.of();
        g.flush();
        if (captured) {
            SwooshBackdrop.cover(g, 1f - frameOpacity);
        }
        if (!PINNED.isEmpty()) {
            if (captured) {
                SwooshBackdrop.capture(g);
            }
            List<Runnable> draws = List.copyOf(PINNED);
            PINNED.clear();
            draws.forEach(Runnable::run);
            g.flush();
            if (captured) {
                SwooshBackdrop.cover(g, 1f - frameOpacity);
            }
        }
        frameOffset = 0f;
        frameOpacity = 1f;
        frameDrawn();
    }

    static void pinned(GuiGraphics g, Runnable draw) {
        if (frame == g) {
            PINNED.add(draw);
        } else {
            draw.run();
        }
    }

    static void tooltip(GuiGraphics g, Font font, Component tip, int mouseX, int mouseY) {
        pinned(g, () -> g.renderTooltip(font, font.split(tip, 200), mouseX, mouseY));
    }

    // Clipping to the held panels
    public static void beginClip(GuiGraphics g, Screen screen) {
        if (heldPanels.isEmpty() || !(screen instanceof SwooshPanels host)) {
            return;
        }
        HeldPanel content = heldAt(host.swooshPanels().getLast());
        if (content != null) {
            clipTo(g, content);
            contentPanel = content;
        }
    }

    public static void endClip(GuiGraphics g) {
        if (contentPanel != null) {
            contentPanel = null;
            g.flush();
            g.disableScissor();
        }
    }

    static void inPanel(GuiGraphics g, int x, int y, int width, int height, Runnable draw) {
        HeldPanel panel = frame == g && contentPanel != null ? heldAt(new SwooshPanels.Panel(x, y, width, height)) : null;
        if (panel == null) {
            draw.run();
            return;
        }
        g.flush();
        g.disableScissor();
        clipTo(g, panel);
        draw.run();
        g.flush();
        g.disableScissor();
        clipTo(g, contentPanel);
    }

    private static void clipTo(GuiGraphics g, HeldPanel panel) {
        SwooshPanels.Panel p = panel.drawn();
        rawScissor(g, p.x() + 1, p.y() + 1, p.x() + p.width() - 1, p.y() + p.height() - 1);
    }

    public static boolean slideScissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (frame != g || rawScissor || frameOffset == 0f) {
            return false;
        }
        int dx = Math.round(offsetX());
        int dy = Math.round(offsetY());
        rawScissor(g, x0 + dx, y0 + dy, x1 + dx, y1 + dy);
        return true;
    }

    static void rawScissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        boolean before = rawScissor;
        rawScissor = true;
        try {
            g.enableScissor(x0, y0, x1, y1);
        } finally {
            rawScissor = before;
        }
    }

    // Held panels
    public static void drawPanels(GuiGraphics g, Screen screen) {
        heldPanels = List.of();
        if (!keepPanels) {
            return;
        }
        List<SwooshPanels.Panel> own = panelsOf(screen);
        if (own.size() != fromPanels.size()) {
            for (SwooshPanels.Panel p : fromPanels) {
                GlassSkin.panel(g, p.x(), p.y(), p.width(), p.height(), 1f - opacity());
            }
            return;
        }
        List<HeldPanel> held = new ArrayList<>();
        float glide = phase == Phase.EXIT ? 1f : opacity();
        for (int i = 0; i < own.size(); i++) {
            SwooshPanels.Panel a = fromPanels.get(i);
            SwooshPanels.Panel b = own.get(i);
            int left = Math.round(Mth.lerp(glide, a.x(), b.x()));
            int top = Math.round(Mth.lerp(glide, a.y(), b.y()));
            int right = Math.round(Mth.lerp(glide, a.x() + a.width(), b.x() + b.width()));
            int bottom = Math.round(Mth.lerp(glide, a.y() + a.height(), b.y() + b.height()));
            GlassSkin.panel(g, left, top, right - left, bottom - top);
            held.add(new HeldPanel(b, new SwooshPanels.Panel(left, top, right - left, bottom - top)));
        }
        heldPanels = held;
    }

    static boolean holds(int x, int y, int width, int height) {
        return heldAt(new SwooshPanels.Panel(x, y, width, height)) != null;
    }

    private static HeldPanel heldAt(SwooshPanels.Panel rest) {
        for (HeldPanel p : heldPanels) {
            if (p.rest().equals(rest)) {
                return p;
            }
        }
        return null;
    }

    private static List<SwooshPanels.Panel> panelsOf(Screen screen) {
        if (!(screen instanceof SwooshPanels host)) {
            return List.of();
        }
        return host.swooshPanels().stream().sorted(Comparator.comparingInt(SwooshPanels.Panel::x)).toList();
    }

    // Offsets
    public static float offsetX() {
        return vertical ? 0f : frameOffset;
    }

    public static float offsetY() {
        return vertical ? frameOffset : 0f;
    }

    // Travel and opacity
    private static float travelOffset() {
        if (fadeOnly || (phase != Phase.EXIT && phase != Phase.ENTER)) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - started;
        if (phase == Phase.EXIT) {
            float t = progress(elapsed, EXIT_MS);
            return -direction * travel() * exitCurve(t);
        }
        float t = progress(elapsed, enterMs);
        return direction * travel() * (1f - enterCurve(t));
    }

    public static float opacity() {
        return frameOpacity;
    }

    private static float fade() {
        if (phase == Phase.ENTER_ARMED) {
            return 0f;
        }
        if (phase == Phase.IDLE) {
            return 1f;
        }
        long elapsed = System.currentTimeMillis() - started;
        if (phase == Phase.EXIT) {
            return 1f - exitCurve(progress(elapsed, EXIT_MS));
        }
        return enterCurve(progress(elapsed, enterMs));
    }

    private static float travel() {
        return keepPanels ? HELD_TRAVEL : TRAVEL;
    }

    // Easing helpers
    private static float progress(long elapsed, long span) {
        return Mth.clamp(elapsed / (float) Math.max(1L, span), 0f, 1f);
    }

    private static float exitCurve(float t) {
        return t * t;
    }

    private static float enterCurve(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }
}
