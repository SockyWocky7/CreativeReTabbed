package com.sockywocky.creativeretabbed.client;

import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

public final class TourMirror {

    // State
    private static int scissorDepth;
    private static boolean transforming;
    private static int liveDepth;
    private static List<FormattedCharSequence> tooltip;

    // Construction
    private TourMirror() {}

    // Pose-aware scissor
    static void beginPoseScissor() {
        scissorDepth++;
    }

    static void endPoseScissor() {
        scissorDepth = Math.max(0, scissorDepth - 1);
    }

    static boolean poseScissor() {
        return scissorDepth > 0;
    }

    public static boolean scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (scissorDepth <= 0 || transforming) {
            return false;
        }
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(new Vector3f(x0, y0, 0f));
        Vector3f b = m.transformPosition(new Vector3f(x1, y1, 0f));
        transforming = true;
        try {
            ScreenSwoosh.rawScissor(g, (int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)),
                    (int) Math.ceil(Math.max(a.x, b.x)), (int) Math.ceil(Math.max(a.y, b.y)));
        } finally {
            transforming = false;
        }
        return true;
    }

    // Live depth tracking
    static void begin() {
        liveDepth++;
    }

    static void end() {
        liveDepth = Math.max(0, liveDepth - 1);
    }

    public static boolean active() {
        return liveDepth > 0;
    }

    // Tooltip capture
    public static boolean captureTooltip(List<FormattedCharSequence> lines) {
        if (liveDepth <= 0) {
            return false;
        }
        if (tooltip == null && lines != null && !lines.isEmpty()) {
            tooltip = lines;
        }
        return true;
    }

    static List<FormattedCharSequence> takeTooltip() {
        List<FormattedCharSequence> out = tooltip;
        tooltip = null;
        return out;
    }
}
