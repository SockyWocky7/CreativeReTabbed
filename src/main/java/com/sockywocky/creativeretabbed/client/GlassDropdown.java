package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class GlassDropdown {

    // Constants
    static final float Z = 200f;
    static final int FILL = 0xF0100010;
    private static final float HOVER_WASH = 0.35f;

    // Construction
    private GlassDropdown() {
    }

    // Frame
    static void begin(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0f, 0f, Z);
    }

    static void end(GuiGraphics g) {
        g.pose().popPose();
    }

    // Panels and rows
    static void panel(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, FILL);
        GlassSkin.outline(g, x, y, width, height, GlassSkin.accent());
    }

    static void row(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        if (hovered) {
            g.fill(x + 1, y, x + width - 1, y + height, MenuSkin.fade(GlassSkin.accent(), HOVER_WASH));
        }
    }

    static int rowText(boolean current, boolean enabled) {
        if (!enabled) {
            return GlassSkin.disabledTextColor();
        }
        return current ? GlassSkin.accent() : GlassSkin.titleTextColor();
    }

    // Dropdown box
    static void box(GuiGraphics g, Font font, int x, int y, int width, int height, Component label,
            boolean hovered, boolean open) {
        GlassSkin.widgetBox(g, x, y, width, height, hovered || open);
        String text = font.plainSubstrByWidth(label.getString(), Math.max(0, width - 18));
        g.drawString(font, text, x + 5, y + (height - 8) / 2, GlassSkin.titleTextColor(), GlassSkin.shadow());
        ToolGlyph.DROPDOWN.draw(g, x + width - 10, y + (height - 3) / 2, GlassSkin.titleTextColor(), false);
    }
}
