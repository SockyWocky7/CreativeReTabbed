package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.Config.PageTransition;

import net.minecraft.client.gui.GuiGraphics;

final class PageMotion {

    record Pose(float oldAlpha, float oldShift, float newAlpha, float newShift, boolean done) {}

    // State
    private boolean running;
    private PageTransition style = PageTransition.FADE;
    private int direction;
    private long started;
    private Pose pose;

    private static GuiGraphics canvas;
    private static float shift;

    void play(int from, int to) {
        running = Config.animOn(Config.ANIM_MENU_SLIDE) && !ScreenSwoosh.busy();
        if (!running) {
            return;
        }
        direction = Integer.compare(to, from);
        style = direction == 0 ? PageTransition.FADE : Config.PAGE_TRANSITION.get();
        started = 0L;
        SwooshBackdrop.LAST_PANEL.captureShown();
    }

    // Timing
    static Pose at(PageTransition style, int direction, long elapsed) {
        if (style == PageTransition.FADE) {
            float in = ScreenSwoosh.enterCurve(ScreenSwoosh.progress(elapsed, ScreenSwoosh.ENTER_MS));
            return new Pose(1f - in, 0f, 1f, 0f, elapsed >= ScreenSwoosh.ENTER_MS);
        }
        float travel = direction * ScreenSwoosh.HELD_TRAVEL;
        if (elapsed < ScreenSwoosh.EXIT_MS) {
            float out = ScreenSwoosh.exitCurve(ScreenSwoosh.progress(elapsed, ScreenSwoosh.EXIT_MS));
            return new Pose(1f - out, -travel * out, 0f, travel, false);
        }
        long entering = elapsed - ScreenSwoosh.EXIT_MS;
        float in = ScreenSwoosh.enterCurve(ScreenSwoosh.progress(entering, ScreenSwoosh.ENTER_MS));
        return new Pose(0f, 0f, in, travel * (1f - in), entering >= ScreenSwoosh.ENTER_MS);
    }

    static float shift(GuiGraphics g) {
        return canvas == g ? shift : 0f;
    }

    void begin(GuiGraphics g, SwooshPanels.Panel area) {
        if (!running) {
            return;
        }
        long now = System.currentTimeMillis();
        if (started == 0L) {
            started = now;
        }
        pose = at(style, direction, now - started);
        if (pose.done() || ScreenSwoosh.busy()) {
            running = false;
            return;
        }
        g.flush();
        if (pose.newAlpha() < 1f) {
            SwooshBackdrop.BEHIND.capture(g);
        }
        g.enableScissor(area.x(), area.y(), area.x() + area.width(), area.y() + area.height());
        canvas = g;
        shift = ScreenSwoosh.wholePixels(pose.newShift());
        g.pose().pushPose();
        g.pose().translate(0f, shift, 0f);
    }

    void end(GuiGraphics g) {
        if (canvas != g) {
            return;
        }
        canvas = null;
        shift = 0f;
        g.pose().popPose();
        g.flush();
        if (pose.newAlpha() < 1f) {
            SwooshBackdrop.BEHIND.cover(g, 1f - pose.newAlpha());
        }
        if (pose.oldAlpha() > 0f) {
            g.pose().pushPose();
            g.pose().translate(0f, ScreenSwoosh.wholePixels(pose.oldShift()), 0f);
            SwooshBackdrop.LAST_PANEL.cover(g, pose.oldAlpha());
            g.pose().popPose();
        }
        g.disableScissor();
    }
}
