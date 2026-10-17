package com.sockywocky.creativeretabbed.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public final class RecipeTabMotion {

    // Constants
    private static final float REST = 2f;
    private static final long LIFT_MS = 160L;
    private static final int BODY_W = 30;

    // Per button state
    private static final class State {
        boolean selected;
        float from;
        long start = -1L;
    }

    // State
    private static final Map<RecipeBookTabButton, State> states = new WeakHashMap<>();

    private static RecipeBookTabButton drawing;
    private static boolean drawingSelected;
    private static float drawingShift;

    // Construction
    private RecipeTabMotion() {}

    // Rendering
    public static void render(RecipeBookTabButton button, Runnable draw) {
        if (!Config.animOn(Config.ANIM_TAB_MOTION)) {
            states.remove(button);
            draw.run();
            return;
        }
        boolean selected = button.isStateTriggered();
        long now = System.currentTimeMillis();
        State state = states.get(button);
        if (state == null) {
            state = new State();
            state.selected = selected;
            states.put(button, state);
        } else if (state.selected != selected) {
            state.from = lift(state, now);
            state.selected = selected;
            state.start = now;
        }
        float lift = lift(state, now);
        if (state.start >= 0 && now - state.start >= LIFT_MS) {
            state.start = -1L;
        }
        drawingShift = selected ? lift : lift - REST;
        if (Math.abs(drawingShift) < 0.01f) {
            draw.run();
            return;
        }
        RecipeBookTabButton previous = drawing;
        drawing = button;
        drawingSelected = selected;
        try {
            draw.run();
        } finally {
            drawing = previous;
        }
    }

    // Easing
    private static float lift(State state, long now) {
        float rest = state.selected ? 0f : REST;
        if (state.start < 0) {
            return rest;
        }
        float t = Mth.clamp((now - state.start) / (float) LIFT_MS, 0f, 1f);
        float inv = 1f - t;
        float eased = 1f - inv * inv * inv;
        return Mth.lerp(eased, state.from, rest);
    }

    // Sprite and icon drawing
    public static void sprite(GuiGraphics g, Runnable blit) {
        RecipeBookTabButton button = drawing;
        if (button == null) {
            blit.run();
            return;
        }
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int bookEdge = button.getX() + BODY_W;
        if (!drawingSelected) {
            blit.run();
            shifted(g, drawingShift, blit);
            return;
        }
        g.enableScissor(bookEdge, 0, Minecraft.getInstance().getWindow().getGuiScaledWidth(), height);
        try {
            blit.run();
        } finally {
            g.disableScissor();
        }
        g.enableScissor(0, 0, bookEdge, height);
        try {
            shifted(g, drawingShift, blit);
        } finally {
            g.disableScissor();
        }
    }

    public static void icon(GuiGraphics g, Runnable draw) {
        if (drawing == null) {
            draw.run();
            return;
        }
        shifted(g, drawingShift, draw);
    }

    private static void shifted(GuiGraphics g, float shift, Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(shift, 0f, 0f);
        try {
            draw.run();
        } finally {
            g.pose().popPose();
        }
    }
}
