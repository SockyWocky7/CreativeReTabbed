package com.sockywocky.creativeretabbed.client;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

public final class TabMotion {

    // Constants
    private static final float REST = 2f;
    private static final long LIFT_MS = 160L;
    private static final int TAB_W = 26;
    private static final int PANEL_OVERLAP = 4;

    // State
    private static final Map<CreativeModeTab, Float> liftFrom = new IdentityHashMap<>();
    private static long switchStart = -1L;
    private static boolean opening;

    // Drawing state
    private static CreativeModeInventoryScreen drawingScreen;
    private static boolean drawingSelected;
    private static boolean drawingTop;
    private static float drawingShift;
    private static float drawingIconShift;

    // Construction
    private TabMotion() {}

    // Config check
    private static boolean animated() {
        return Config.animOn(Config.ANIM_TAB_MOTION);
    }

    // Init hooks
    public static void beginInit() {
        opening = true;
    }

    public static void endInit() {
        opening = false;
    }

    // Selection changes
    public static void onSelect(CreativeModeTab from, CreativeModeTab to) {
        if (from == to && !opening) {
            return;
        }
        if (opening || from == null || !animated()) {
            switchStart = -1L;
            liftFrom.clear();
            return;
        }
        Map<CreativeModeTab, Float> starts = new IdentityHashMap<>();
        for (CreativeModeTab tab : liftFrom.keySet()) {
            starts.put(tab, lift(tab, tab == from));
        }
        starts.put(from, lift(from, true));
        starts.put(to, lift(to, false));
        liftFrom.clear();
        liftFrom.putAll(starts);
        switchStart = System.currentTimeMillis();
    }

    // Per frame update
    public static void frame() {
        if (switchStart >= 0 && System.currentTimeMillis() - switchStart >= LIFT_MS) {
            switchStart = -1L;
            liftFrom.clear();
        }
    }

    // Easing
    private static float lift(CreativeModeTab tab, boolean selected) {
        float rest = selected ? 0f : REST;
        Float from = switchStart >= 0 ? liftFrom.get(tab) : null;
        if (from == null) {
            return rest;
        }
        float t = Mth.clamp((System.currentTimeMillis() - switchStart) / (float) LIFT_MS, 0f, 1f);
        float inv = 1f - t;
        float eased = 1f - inv * inv * inv;
        return Mth.lerp(eased, from, rest);
    }

    // Rendering
    public static void render(CreativeModeInventoryScreen screen, CreativeModeTab tab, Runnable draw) {
        if (!animated() || screen.getCurrentPage() == null) {
            draw.run();
            return;
        }
        boolean selected = tab == CreativeModeInventoryScreenAccessor.getSelectedTab();
        boolean top = screen.getCurrentPage().isTop(tab);
        float lift = lift(tab, selected);
        float offset = selected ? lift : lift - REST;
        float iconOffset = lift - REST;
        drawingScreen = screen;
        drawingSelected = selected;
        drawingTop = top;
        drawingShift = top ? offset : -offset;
        drawingIconShift = top ? iconOffset : -iconOffset;
        try {
            draw.run();
        } finally {
            drawingScreen = null;
        }
    }

    // Sprite and icon drawing
    public static void sprite(GuiGraphics g, Runnable blit) {
        CreativeModeInventoryScreen screen = drawingScreen;
        if (screen == null || Math.abs(drawingShift) < 0.01f) {
            blit.run();
            return;
        }
        if (!drawingSelected) {
            shifted(g, drawingShift, blit);
            return;
        }
        int left = screen.getGuiLeft() - TAB_W;
        int right = screen.getGuiLeft() + screen.getXSize() + TAB_W;
        int panelLine = drawingTop ? screen.getGuiTop() : screen.getGuiTop() + screen.getYSize();
        int connector = drawingTop ? panelLine + PANEL_OVERLAP : panelLine - PANEL_OVERLAP;
        g.enableScissor(left, Math.min(panelLine, connector), right, Math.max(panelLine, connector));
        try {
            blit.run();
        } finally {
            g.disableScissor();
        }
        if (drawingTop) {
            g.enableScissor(left, 0, right, panelLine);
        } else {
            g.enableScissor(left, panelLine, right, screen.height);
        }
        try {
            shifted(g, drawingShift, blit);
        } finally {
            g.disableScissor();
        }
    }

    public static void icon(GuiGraphics g, Runnable draw) {
        if (drawingScreen == null || Math.abs(drawingIconShift) < 0.01f) {
            draw.run();
            return;
        }
        shifted(g, drawingIconShift, draw);
    }

    private static void shifted(GuiGraphics g, float shift, Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(0f, shift, 0f);
        try {
            draw.run();
        } finally {
            g.pose().popPose();
        }
    }
}
