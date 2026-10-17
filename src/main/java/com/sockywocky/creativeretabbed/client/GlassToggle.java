package com.sockywocky.creativeretabbed.client;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public class GlassToggle extends AbstractButton {

    // Constants
    public static final int HEIGHT = 20;

    private static final int TRACK_W = 24;
    private static final int TRACK_H = 12;
    private static final int KNOB_W = 10;
    private static final int LABEL_GAP = 6;
    private static final float SECONDS = 0.14f;

    // State
    private static final Map<String, Float> PROGRESS = new HashMap<>();

    private final Consumer<Boolean> onChange;
    private String key;
    private boolean selected;
    private long frameNanos;

    // Construction
    public GlassToggle(int x, int y, Component label, boolean selected, Consumer<Boolean> onChange) {
        super(x, y, TRACK_W + LABEL_GAP + Minecraft.getInstance().font.width(label), HEIGHT, label);
        this.selected = selected;
        this.key = label.getString();
        this.onChange = onChange;
    }

    // Settings
    public GlassToggle key(String value) {
        this.key = value;
        return this;
    }

    public boolean selected() {
        return selected;
    }

    // Input
    @Override
    public void onPress() {
        selected = !selected;
        onChange.accept(selected);
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }

    // Rendering
    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean hovered = this.active && isHoveredOrFocused();
        int trackX = getX();
        int trackY = getY() + (getHeight() - TRACK_H) / 2;

        drawTrack(g, trackX, trackY, advance(), hovered, this.alpha);

        int labelColor = this.active ? GlassSkin.titleTextColor() : GlassSkin.disabledTextColor();
        g.drawString(Minecraft.getInstance().font, getMessage(), trackX + TRACK_W + LABEL_GAP,
                getY() + (getHeight() - 8) / 2, MenuSkin.fade(labelColor, this.alpha), GlassSkin.shadow());
    }

    // Track and knob drawing
    static void drawTrack(GuiGraphics g, int x, int y, float eased, boolean hovered, float alpha) {
        int off = 0xFF5A5A5A;
        int track = MenuSkin.mixColor(off, GlassSkin.accent(), eased);
        if (hovered) {
            track = MenuSkin.mixColor(track, 0xFFFFFFFF, 0.15f);
        }
        g.fill(x, y, x + TRACK_W, y + TRACK_H, MenuSkin.fade(track, alpha));
        GlassSkin.outline(g, x, y, TRACK_W, TRACK_H, MenuSkin.fade(MenuSkin.mixColor(track, 0xFF000000, 0.35f), alpha));
        int knobX = x + 1 + Math.round(eased * (TRACK_W - 2 - KNOB_W));
        g.fill(knobX, y + 1, knobX + KNOB_W, y + TRACK_H - 1, MenuSkin.fade(hovered ? 0xFFFFFFFF : 0xFFF0F0F0, alpha));
    }

    // Animation
    private float advance() {
        float target = selected ? 1f : 0f;
        if (!Config.ANIM_ENABLED.get()) {
            PROGRESS.put(key, target);
            return target;
        }
        float progress = PROGRESS.getOrDefault(key, target);
        long now = System.nanoTime();
        float delta = frameNanos == 0L ? 0f : Math.min(0.25f, (now - frameNanos) / 1_000_000_000f);
        frameNanos = now;
        float step = delta / SECONDS;
        progress = progress < target ? Math.min(target, progress + step) : Math.max(target, progress - step);
        PROGRESS.put(key, progress);
        return progress * progress * (3f - 2f * progress);
    }
}
