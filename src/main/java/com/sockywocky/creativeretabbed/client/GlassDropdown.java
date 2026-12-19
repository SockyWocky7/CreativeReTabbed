package com.sockywocky.creativeretabbed.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;

final class GlassDropdown {

    // Constants
    static final float Z = 200f;
    private static final int HOVER = 0x599A9A9A;
    private static final int EDGE_LIGHT = 0xFF5E5E5E;
    private static final int EDGE_DARK = 0xFF343434;
    private static final float TINT_DARK = 0.55f;

    record Palette(int light, int dark, int fill) {

        static Palette standard() {
            return new Palette(EDGE_LIGHT, EDGE_DARK, WhiteTooltip.BACKGROUND);
        }

        static Palette of(int argb) {
            int dark = FastColor.ARGB32.lerp(TINT_DARK, argb, argb & 0xFF000000);
            return new Palette(argb, dark, WhiteTooltip.BACKGROUND);
        }
    }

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
        panel(g, x, y, width, height, Palette.standard());
    }

    static void panel(GuiGraphics g, int x, int y, int width, int height, Palette palette) {
        int right = x + width;
        int bottom = y + height;
        int fill = palette.fill();
        g.fill(x, y, right, bottom, fill);
        g.fill(x, y - 1, right, y, fill);
        g.fill(x, bottom, right, bottom + 1, fill);
        g.fill(x - 1, y, x, bottom, fill);
        g.fill(right, y, right + 1, bottom, fill);
        edge(g, x, y, width, height, palette);
    }

    static void row(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        if (hovered) {
            g.fill(x + 1, y, x + width - 1, y + height, HOVER);
        }
    }

    // Diagonal edge gradient
    private static void edge(GuiGraphics g, int x, int y, int width, int height, Palette palette) {
        int right = x + width;
        int bottom = y + height;
        int light = palette.light();
        int dark = palette.dark();
        float span = Math.max(1, width + height);
        int topRight = FastColor.ARGB32.lerp(width / span, light, dark);
        int bottomLeft = FastColor.ARGB32.lerp(height / span, light, dark);
        VertexConsumer buffer = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = g.pose().last().pose();
        strip(buffer, pose, x, y, right, y + 1, light, light, topRight, topRight);
        strip(buffer, pose, x, bottom - 1, right, bottom, bottomLeft, bottomLeft, dark, dark);
        strip(buffer, pose, x, y + 1, x + 1, bottom - 1, light, bottomLeft, bottomLeft, light);
        strip(buffer, pose, right - 1, y + 1, right, bottom - 1, topRight, dark, dark, topRight);
        g.flush();
    }

    private static void strip(VertexConsumer buffer, Matrix4f pose, int x1, int y1, int x2, int y2, int topLeft,
            int bottomLeft, int bottomRight, int topRight) {
        buffer.addVertex(pose, x1, y1, 0f).setColor(topLeft);
        buffer.addVertex(pose, x1, y2, 0f).setColor(bottomLeft);
        buffer.addVertex(pose, x2, y2, 0f).setColor(bottomRight);
        buffer.addVertex(pose, x2, y1, 0f).setColor(topRight);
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
