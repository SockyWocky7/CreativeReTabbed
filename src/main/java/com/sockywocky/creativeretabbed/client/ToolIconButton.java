package com.sockywocky.creativeretabbed.client;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class ToolIconButton extends Button {

    // Types
    public enum Look { BOXED, GHOST }

    // Constants
    private static final long SPIN_PERIOD_MS = 4000;

    // State
    private final ToolGlyph glyph;
    private Look look = Look.BOXED;
    private BooleanSupplier lit;
    private IntSupplier badge;
    private int tint = 0xFFFFFFFF;
    private int hoverTint;
    private BooleanSupplier spinning;
    private IntSupplier second;
    private ResourceLocation sprite;
    private ResourceLocation spriteHot;
    private ResourceLocation icon;
    private int iconSize;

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

    ToolIconButton spinning(BooleanSupplier value) {
        this.spinning = value;
        return this;
    }

    ToolIconButton second(IntSupplier value) {
        this.second = value;
        return this;
    }

    ToolIconButton sprite(ResourceLocation normal, ResourceLocation hot) {
        this.sprite = normal;
        this.spriteHot = hot;
        return this;
    }

    ToolIconButton icon(ResourceLocation value, int size) {
        this.icon = value;
        this.iconSize = size;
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

        if (sprite != null) {
            RenderSystem.enableBlend();
            g.setColor(1f, 1f, 1f, this.active ? a : a * 0.5f);
            g.blitSprite(hovered || on ? spriteHot : sprite, x, y, w, h);
            g.setColor(1f, 1f, 1f, 1f);
            return;
        }

        if (look == Look.BOXED) {
            if (this.active) {
                GlassSkin.widgetBox(g, x, y, w, h, hovered || on, a);
            } else {
                GlassSkin.disabledBox(g, x, y, w, h, a);
            }
        } else if (hovered || on) {
            GlassSkin.widgetBox(g, x, y, w, h, hovered, a);
        }
        if (on && look == Look.GHOST) {
            g.fill(x - 3, y + 3, x - 1, y + h - 3, MenuSkin.fade(GlassSkin.accent(), a));
        }

        if (icon != null) {
            RenderSystem.enableBlend();
            g.setColor(1f, 1f, 1f, this.active ? a : a * 0.5f);
            g.blitSprite(icon, x + (w - iconSize) / 2, y + (h - iconSize) / 2, iconSize, iconSize);
            g.setColor(1f, 1f, 1f, 1f);
            return;
        }

        int shade = hovered && hoverTint != 0 ? hoverTint : tint;
        int color = MenuSkin.fade(this.active ? shade : GlassSkin.disabledTextColor(), a);
        int ring = this.active && second != null ? MenuSkin.fade(second.getAsInt(), a) : color;
        boolean shadow = GlassSkin.shadow();
        int gx = x + (w - glyph.width()) / 2;
        int gy = y + (h - glyph.height()) / 2;
        if (this.active && spinning != null && spinning.getAsBoolean()) {
            float degrees = (System.currentTimeMillis() % SPIN_PERIOD_MS) * 360f / SPIN_PERIOD_MS;
            glyph.drawSpun(g, gx, gy, degrees, color, ring, shadow);
        } else {
            glyph.draw(g, gx, gy, color, ring, shadow);
        }

        int count = badge == null ? 0 : badge.getAsInt();
        if (count > 0) {
            renderBadge(g, x, y, w, count, a);
        }
    }

    // Badge
    private static void renderBadge(GuiGraphics g, int x, int y, int w, int count, float a) {
        Font font = Minecraft.getInstance().font;
        String text = count > 99 ? "99+" : Integer.toString(count);
        int bw = font.width(text) + 4;
        int bx = x + w - bw + 3;
        int by = y - 3;
        g.fill(bx, by, bx + bw, by + 11, MenuSkin.fade(0xFF000000, a));
        g.fill(bx + 1, by + 1, bx + bw - 1, by + 10, MenuSkin.fade(GlassSkin.accent(), a));
        g.drawString(font, text, bx + 2, by + 2, MenuSkin.fade(0xFFFFFFFF, a), false);
    }
}
