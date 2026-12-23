package com.sockywocky.creativeretabbed.client;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

public class ToolIconButton extends Button {

    // Types
    public enum Look { BOXED, GHOST, PLAIN }

    // State
    private final ToolGlyph glyph;
    private Look look = Look.BOXED;
    private BooleanSupplier lit;
    private IntSupplier badge;
    private int tint = 0xFFFFFFFF;
    private int hoverTint;

    // Construction
    ToolIconButton(int x, int y, int size, ToolGlyph glyph, Component label, OnPress onPress) {
        super(x, y, size, size, label, onPress, DEFAULT_NARRATION);
        this.glyph = glyph;
    }

    // Builder setters
    ToolIconButton look(Look value) {
        this.look = value;
        return this;
    }

    ToolIconButton lit(BooleanSupplier value) {
        this.lit = value;
        return this;
    }

    ToolIconButton badge(IntSupplier value) {
        this.badge = value;
        return this;
    }

    ToolIconButton tint(int argb) {
        this.tint = argb;
        return this;
    }

    ToolIconButton hoverTint(int argb) {
        this.hoverTint = argb;
        return this;
    }

    ToolIconButton tooltip(Component text) {
        setTooltip(Tooltip.create(text));
        return this;
    }

    // Rendering
    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        float a = this.alpha;
        boolean hovered = this.active && (isHovered()
                || (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()));
        boolean on = this.active && lit != null && lit.getAsBoolean();

        if (look == Look.BOXED) {
            if (this.active) {
                GlassSkin.widgetBox(g, x, y, w, h, hovered || on, a);
            } else {
                GlassSkin.disabledBox(g, x, y, w, h, a);
            }
        } else if (look == Look.GHOST && (hovered || on)) {
            GlassSkin.widgetBox(g, x, y, w, h, hovered, a);
        }
        if (on && look == Look.GHOST) {
            g.fill(x - 3, y + 3, x - 1, y + h - 3, MenuSkin.fade(GlassSkin.accent(), a));
        }

        int shade = hovered && hoverTint != 0 ? hoverTint : tint;
        int color = MenuSkin.fade(this.active ? shade : GlassSkin.disabledTextColor(), a);
        int gx = x + (w - glyph.width()) / 2;
        int gy = y + (h - glyph.height()) / 2;
        glyph.draw(g, gx, gy, color, GlassSkin.shadow());

        int count = badge == null ? 0 : badge.getAsInt();
        if (count > 0) {
            renderBadge(g, x, y, w, count, a);
        }
    }

    // Badge
    private static void renderBadge(GuiGraphics g, int x, int y, int w, int count, float a) {
        Font font = Minecraft.getInstance().font;
        String text = count > 99 ? "99+" : Integer.toString(count);
        g.drawString(font, text, x + w - font.width(text) + 1, y - 1, MenuSkin.fade(BannerNotices.GOLD, a), true);
    }
}
