package com.sockywocky.creativeretabbed.client;

import java.util.function.IntBinaryOperator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

public class GlassButton extends Button {

    // Visual styles
    public enum Style { BOX, ACCENT, DANGER, TEXT }

    // Constants
    private static final int TEXT_PAD = 6;

    // State
    private Style style = Style.BOX;
    private IntBinaryOperator textTint;

    // Construction
    public GlassButton(int x, int y, int width, int height, Component label, OnPress onPress) {
        super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
    }

    public static Builder of(Component label, OnPress onPress) {
        return new Builder(label, onPress);
    }

    // Options
    public GlassButton style(Style value) {
        this.style = value;
        return this;
    }

    GlassButton textOnly(IntBinaryOperator colors) {
        this.textTint = colors;
        return style(Style.TEXT);
    }

    // Rendering
    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        float a = this.alpha;
        boolean hovered = this.active && isHoveredOrFocused();

        if (!this.active) {
            GlassSkin.disabledBox(g, x, y, w, h, a);
        } else {
            switch (style) {
                case ACCENT -> GlassSkin.accentBox(g, x, y, w, h, hovered, a);
                case DANGER -> GlassSkin.dangerBox(g, x, y, w, h, hovered, a);
                case TEXT -> { }
                default -> GlassSkin.widgetBox(g, x, y, w, h, hovered, a);
            }
        }

        Font font = Minecraft.getInstance().font;
        if (style == Style.TEXT) {
            int textX = x + (w - font.width(getMessage())) / 2;
            int lineY = y + (h - 8) / 2;
            g.drawString(font, UpdateGlow.tint(font, getMessage().getVisualOrderText(), textX, lineY,
                    UpdateGlow.lit(textTint, hovered)), textX, lineY, MenuSkin.fade(0xFFFFFFFF, a),
                    GlassSkin.shadow());
            return;
        }
        int room = Math.max(0, w - TEXT_PAD * 2);
        int color = MenuSkin.fade(textColor(hovered), a);
        int textY = y + (h - 8) / 2;
        Component message = getMessage();
        if (font.width(message) <= room) {
            g.drawString(font, message, x + (w - font.width(message)) / 2, textY, color, GlassSkin.shadow());
        } else {
            int dots = font.width("...");
            String label = room > dots * 2
                    ? font.plainSubstrByWidth(message.getString(), room - dots) + "..."
                    : font.plainSubstrByWidth(message.getString(), room);
            g.drawString(font, label, x + (w - font.width(label)) / 2, textY, color, GlassSkin.shadow());
        }
    }

    // Text color
    private int textColor(boolean hovered) {
        if (!this.active) {
            return GlassSkin.disabledTextColor();
        }
        return switch (style) {
            case ACCENT -> hovered ? 0xFFFFFFA0 : 0xFFFFFFFF;
            case DANGER -> GlassSkin.dangerTextColor(hovered);
            default -> GlassSkin.titleTextColor();
        };
    }

    // Builder
    public static final class Builder {
        private final Component label;
        private final OnPress onPress;
        private int x;
        private int y;
        private int width = 150;
        private int height = 20;
        private Tooltip tooltip;
        private Style style = Style.BOX;

        private Builder(Component label, OnPress onPress) {
            this.label = label;
            this.onPress = onPress;
        }

        // Placement
        public Builder bounds(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public Builder size(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder width(int width) {
            this.width = width;
            return this;
        }

        // Options
        public Builder tooltip(Tooltip value) {
            this.tooltip = value;
            return this;
        }

        public Builder style(Style value) {
            this.style = value;
            return this;
        }

        public Builder accent() {
            return style(Style.ACCENT);
        }

        // Build
        public GlassButton build() {
            GlassButton button = new GlassButton(x, y, width, height, label, onPress).style(style);
            button.setTooltip(tooltip);
            return button;
        }
    }
}
