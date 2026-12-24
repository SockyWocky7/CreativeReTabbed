package com.sockywocky.creativeretabbed.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

final class PanelSlide {

    // Constants
    private static final long MS = 210L;
    private static final float TRAVEL = 16f;

    // State
    private long start;
    private int direction;
    private boolean open;
    private static float shift;

    // Starting
    void play(int fromIndex, int toIndex) {
        play(Integer.compare(toIndex, fromIndex));
    }

    void play(int towards) {
        if (!Config.animOn(Config.ANIM_MENU_ENTRANCE)) {
            start = 0L;
            return;
        }
        direction = towards;
        start = System.currentTimeMillis();
    }

    // Progress
    boolean running() {
        return start != 0L && System.currentTimeMillis() - start < MS;
    }

    float progress() {
        if (start == 0L) {
            return 1f;
        }
        float t = Mth.clamp((System.currentTimeMillis() - start) / (float) MS, 0f, 1f);
        if (t >= 1f) {
            start = 0L;
            return 1f;
        }
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    float offset() {
        return direction * TRAVEL * (1f - progress());
    }

    static float shift() {
        return shift;
    }

    void begin(GuiGraphics g, SwooshPanels.Panel panel) {
        if (!running()) {
            return;
        }
        float eased = progress();
        open = true;
        g.flush();
        g.enableScissor(panel.x() + 1, panel.y() + 1, panel.x() + panel.width() - 1, panel.y() + panel.height() - 1);
        shift = direction * TRAVEL * (1f - eased);
        g.pose().pushPose();
        g.pose().translate(0f, shift, 0f);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, eased);
    }

    void end(GuiGraphics g) {
        if (!open) {
            return;
        }
        open = false;
        shift = 0f;
        g.flush();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
        g.disableScissor();
    }
}
