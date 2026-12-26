package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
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
    private static final float HELD_TRAVEL = 8f;
    private static final boolean DEPTH_VERTICAL = true;
    private static final int DEPTH_SIGN = 1;

    // Own package and arming grace
    private static final String OWN_PACKAGE = "com.sockywocky.creativeretabbed.";
    private static final long ARM_GRACE_MS = 750;
    private static final long COPY_GRACE_MS = 250;

    // Phase
    private enum Phase { IDLE, EXIT, COPY, ENTER_ARMED, ENTER }

    // State
    private static Phase phase = Phase.IDLE;
    private static long started;
    private static int direction = FORWARD;
    private static boolean vertical;
    private static Supplier<Screen> pending;
    private static boolean swapScheduled;
    private static boolean fadeOnly;
    private static boolean crossfade;
    private static int enterMs = ENTER_MS;

    private static boolean keepPanels;
    private static Outgoing outgoing;
    private static List<SwooshPanels.Panel> fromPanels = List.of();
    private static List<SwooshPanels.Panel> heldPanels = List.of();
    private static List<SwooshPanels.Panel> fromWells = List.of();
    private static List<SwooshPanels.Panel> heldWells = List.of();

    private static final Outgoing[] ARROWS = new Outgoing[2];
    private static Outgoing[] fromArrows = new Outgoing[2];

    interface Outgoing {
        void draw(GuiGraphics g, float opacity);
    }

    private static GuiGraphics frame;
    private static float frameOffset;
    private static float frameOpacity = 1f;
    private static SwooshPanels.Panel contentPanel;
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
        if (!busy()) {
            Screen to = next.get();
            changeDepth(to, Minecraft.getInstance().screen, DEPTH_SIGN * FORWARD);
        }
    }

    public static void surface(Screen previous) {
        changeDepth(previous, previous, DEPTH_SIGN * BACK);
    }

    private static void changeDepth(Screen next, Screen outer, int dir) {
        if (busy() || startCrossfade(() -> next, outer)) {
            return;
        }
        boolean cut = next instanceof SwooshPanels;
        boolean keep = cut || next != null && Minecraft.getInstance().screen instanceof SwooshPanels;
        start(() -> next, dir, DEPTH_VERTICAL, keep);
        if (!busy()) {
            return;
        }
        fadeOnly = keep;
        if (cut) {
            swap();
        }
    }

    private static boolean startCrossfade(Supplier<Screen> next, Screen other) {
        if (busy() || !enabled() || other == null || ours(other) || Minecraft.getInstance().screen == null) {
            return false;
        }
        crossfade = true;
        keepPanels = false;
        enterMs = ENTER_MS;
        pending = next;
        swapScheduled = false;
        phase = Phase.COPY;
        started = System.currentTimeMillis();
        return true;
    }

    // Reveal without a screen swap
    public static void reveal() {
        reveal(ENTER_MS);
    }

    static void settle(int fadeMs, Outgoing loading) {
        if (busy() || !enabled()) {
            return;
        }
        reveal(fadeMs);
        keepPanels = true;
        outgoing = loading;
        fromArrows = ARROWS.clone();
    }

    private static void reveal(int fadeMs) {
        if (busy() || !enabled()) {
            return;
        }
        enterMs = fadeMs;
        crossfade = false;
        outgoing = null;
        direction = DEPTH_SIGN * FORWARD;
        vertical = DEPTH_VERTICAL;
        fadeOnly = true;
        keepPanels = false;
        fromPanels = List.of();
        fromWells = List.of();
        fromArrows = new Outgoing[2];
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
        crossfade = false;
        outgoing = null;
        fromPanels = keep ? panelsOf(Minecraft.getInstance().screen) : List.of();
        fromWells = keep ? wellsOf(Minecraft.getInstance().screen) : List.of();
        fromArrows = ARROWS.clone();
        keepPanels = keep;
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
            if (elapsed >= EXIT_MS) {
                swap();
            }
        } else if (phase == Phase.COPY) {
            if (!swapScheduled && elapsed >= COPY_GRACE_MS) {
                crossfade = false;
                swap();
            }
        } else if (phase == Phase.ENTER_ARMED) {
            if (!ours(Minecraft.getInstance().screen) && elapsed >= ARM_GRACE_MS) {
                stop();
            }
        } else if (elapsed >= enterMs) {
            stop();
        }
    }

    private static void swap() {
        if (swapScheduled) {
            return;
        }
        swapScheduled = true;
        Supplier<Screen> next = pending;
        pending = null;
        Minecraft.getInstance().tell(() -> {
            phase = Phase.ENTER_ARMED;
            started = System.currentTimeMillis();
            Minecraft.getInstance().setScreen(next.get());
        });
    }

    private static void stop() {
        phase = Phase.IDLE;
        crossfade = false;
        outgoing = null;
    }

    public static void crossfadeFrame(GuiGraphics g) {
        if (!crossfade) {
            return;
        }
        if (phase == Phase.COPY) {
            if (!swapScheduled) {
                SwooshBackdrop.LAST_FRAME.capture(g);
                swap();
            }
            return;
        }
        SwooshBackdrop.LAST_FRAME.cover(g, 1f - fade());
        frameDrawn();
    }

    private static void frameDrawn() {
        if (phase == Phase.ENTER_ARMED) {
            phase = Phase.ENTER;
            started = System.currentTimeMillis();
        }
    }

    // Screen ownership
    public static boolean appliesTo(Screen screen) {
        return busy() && !crossfade && ours(screen);
    }

    private static boolean ours(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(OWN_PACKAGE);
    }

    // Frame passes
    public static void newScreenFrame() {
        Arrays.fill(ARROWS, null);
    }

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
        heldWells = List.of();
        g.flush();
        if (captured) {
            SwooshBackdrop.BEHIND.cover(g, 1f - frameOpacity);
        }
        drawArrows(g);
        if (!PINNED.isEmpty()) {
            if (captured) {
                SwooshBackdrop.BEHIND.capture(g);
            }
            List<Runnable> draws = List.copyOf(PINNED);
            PINNED.clear();
            draws.forEach(Runnable::run);
            g.flush();
            if (captured) {
                SwooshBackdrop.BEHIND.cover(g, 1f - frameOpacity);
            }
        }
        frameOffset = 0f;
        frameOpacity = 1f;
        frameDrawn();
    }

    static float shown(boolean here, boolean before, boolean leaving, float entered) {
        if (here) {
            return before || leaving ? 1f : entered;
        }
        return before && !leaving ? 1f - entered : 0f;
    }

    static void edgeArrow(GuiGraphics g, boolean right, Outgoing arrow) {
        ARROWS[right ? 1 : 0] = arrow;
        if (frame != g) {
            arrow.draw(g, 1f);
        }
    }

    private static void drawArrows(GuiGraphics g) {
        for (int side = 0; side < ARROWS.length; side++) {
            Outgoing here = ARROWS[side];
            Outgoing before = fromArrows[side];
            float solid = shown(here != null, before != null, phase == Phase.EXIT, frameOpacity);
            if (solid > 0f) {
                (here != null ? here : before).draw(g, solid);
            }
        }
        g.flush();
    }

    static void still(GuiGraphics g, Runnable draw) {
        float dx = frame == g ? offsetX() : 0f;
        float dy = (frame == g ? offsetY() : 0f) + PanelSlide.shift();
        if (dx == 0f && dy == 0f) {
            draw.run();
            return;
        }
        g.pose().pushPose();
        g.pose().translate(-dx, -dy, 0f);
        draw.run();
        g.pose().popPose();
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

    public static void beginClip(GuiGraphics g) {
        if (heldPanels.isEmpty() || frameOffset == 0f) {
            return;
        }
        contentPanel = heldPanels.getLast();
        clipTo(g, contentPanel);
    }

    public static void endClip(GuiGraphics g) {
        if (contentPanel != null) {
            contentPanel = null;
            g.flush();
            g.disableScissor();
        }
    }

    static void inPanel(GuiGraphics g, int x, int y, int width, int height, Runnable draw) {
        if (frame != g || contentPanel == null || !holds(x, y, width, height)) {
            draw.run();
            return;
        }
        g.flush();
        g.disableScissor();
        clipTo(g, new SwooshPanels.Panel(x, y, width, height));
        draw.run();
        g.flush();
        g.disableScissor();
        clipTo(g, contentPanel);
    }

    private static void clipTo(GuiGraphics g, SwooshPanels.Panel p) {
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
        heldWells = List.of();
        if (!keepPanels) {
            return;
        }
        List<SwooshPanels.Panel> own = panelsOf(screen);
        if (own.isEmpty()) {
            for (SwooshPanels.Panel p : fromPanels) {
                GlassSkin.panel(g, p.x(), p.y(), p.width(), p.height(), 1f - opacity());
            }
            drawWells(g, List.of());
            return;
        }
        for (SwooshPanels.Panel p : own) {
            GlassSkin.panel(g, p.x(), p.y(), p.width(), p.height());
        }
        heldPanels = own;
        heldWells = wellsOf(screen);
        drawWells(g, heldWells);
        if (outgoing != null) {
            outgoing.draw(g, 1f - opacity());
        }
    }

    private static void drawWells(GuiGraphics g, List<SwooshPanels.Panel> own) {
        boolean leaving = phase == Phase.EXIT;
        for (SwooshPanels.Panel w : own) {
            GlassSkin.well(g, w, false, shown(true, fromWells.contains(w), leaving, opacity()));
        }
        for (SwooshPanels.Panel w : fromWells) {
            if (!own.contains(w)) {
                GlassSkin.well(g, w, false, shown(false, true, leaving, opacity()));
            }
        }
    }

    static boolean holdsWell(SwooshPanels.Panel well) {
        return heldWells.contains(well);
    }

    static boolean holds(int x, int y, int width, int height) {
        return heldPanels.contains(new SwooshPanels.Panel(x, y, width, height));
    }

    private static List<SwooshPanels.Panel> panelsOf(Screen screen) {
        return screen instanceof SwooshPanels host ? host.swooshPanels() : List.of();
    }

    private static List<SwooshPanels.Panel> wellsOf(Screen screen) {
        return screen instanceof SwooshPanels host ? host.swooshWells() : List.of();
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
