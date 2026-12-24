package com.sockywocky.creativeretabbed.client;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class GlassSkin {

    // Colors
    public static final int DEFAULT_ACCENT = 0xFF899BA8;
    public static final int DEFAULT_ACCENT_LIT = 0xFFB9C3CA;
    public static final int DEFAULT_ACCENT_BRIGHT = 0xFFB7CFE0;
    public static final int DEFAULT_ACCENT_PALE = 0xFFDBF0FF;
    public static final int DEFAULT_ACCENT_DEEP = 0xFF0B1E2B;
    public static final int DEFAULT_ACCENT_INK = 0xFF010B12;
    public static final int GLASS_LINE = 0x4DFFFFFF;
    public static final int GLASS_LINE_HOVER = 0x99FFFFFF;
    private static final float RULE_TINT = 0.6f;
    private static final float ROW_WASH = 0.14f;
    public static final int DANGER = 0xFFAA2E24;
    public static final int DANGER_LIT = 0xFFE0776B;

    public static final ResourceLocation VANILLA_BUTTON =
            ResourceLocation.withDefaultNamespace("widget/button");
    public static final ResourceLocation VANILLA_BUTTON_HOVER =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    public static final ResourceLocation VANILLA_BUTTON_DISABLED =
            ResourceLocation.withDefaultNamespace("widget/button_disabled");
    public static final ResourceLocation VANILLA_FIELD =
            ResourceLocation.withDefaultNamespace("widget/text_field");
    public static final ResourceLocation VANILLA_FIELD_FOCUS =
            ResourceLocation.withDefaultNamespace("widget/text_field_highlighted");

    // Construction
    private GlassSkin() {}

    // Shadow and accent
    public static boolean shadow() {
        return true;
    }

    public static int accent() {
        return MenuSkin.accent(DEFAULT_ACCENT);
    }

    public static int accent(int alpha) {
        return (alpha << 24) | (accent() & 0x00FFFFFF);
    }

    public static int accentBright() {
        return MenuSkin.accent(DEFAULT_ACCENT_BRIGHT);
    }

    public static int accentBright(int alpha) {
        return (alpha << 24) | (accentBright() & 0x00FFFFFF);
    }

    public static int accentPale() {
        return MenuSkin.accent(DEFAULT_ACCENT_PALE);
    }

    public static int accentDeep(int alpha) {
        return (alpha << 24) | (MenuSkin.accent(DEFAULT_ACCENT_DEEP) & 0x00FFFFFF);
    }

    public static int accentInk() {
        return MenuSkin.accent(DEFAULT_ACCENT_INK);
    }

    // Text and panel colors
    public static int titleTextColor() {
        return 0xFFFFFFFF;
    }

    public static int bodyTextColor() {
        return 0xFFA0A0A0;
    }

    public static int headingColor() {
        return 0xFFFFFFFF;
    }

    public static int rowTextColor() {
        return 0xFFC6C6C6;
    }

    public static int panelColor() {
        return 0xD0101010;
    }

    public static int cardColor(boolean hovered) {
        return hovered ? 0x70000000 : 0x50000000;
    }

    public static int cardBorder(boolean hovered) {
        return hovered ? 0xFFFFFFFF : 0xFF000000;
    }

    public static int borderColor() {
        return 0xFF6E6E6E;
    }

    public static int ruleColor() {
        return MenuSkin.mixColor(borderColor(), accent(), RULE_TINT);
    }

    public static int hoverLine(boolean lit) {
        return lit ? accent() : borderColor();
    }

    static void well(GuiGraphics g, SwooshPanels.Panel p, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        if (alpha < 0.99f) {
            g.setColor(1f, 1f, 1f, alpha);
        }
        boolean inWorld = Minecraft.getInstance().level != null;
        MenuSkin.contrastArea(g, p.x(), p.y(), p.width(), p.height());
        RenderSystem.enableBlend();
        g.blit(inWorld ? Screen.INWORLD_HEADER_SEPARATOR : Screen.HEADER_SEPARATOR,
                p.x(), p.y() - 2, 0f, 0f, p.width(), 2, 32, 2);
        g.blit(inWorld ? Screen.INWORLD_FOOTER_SEPARATOR : Screen.FOOTER_SEPARATOR,
                p.x(), p.y() + p.height(), 0f, 0f, p.width(), 2, 32, 2);
        RenderSystem.disableBlend();
        if (alpha < 0.99f) {
            g.setColor(1f, 1f, 1f, 1f);
        }
    }

    // Panels and boxes
    public static void outline(GuiGraphics g, int x, int y, int width, int height, int color) {
        g.fill(x, y, x + width, y + 1, color);
        g.fill(x, y + height - 1, x + width, y + height, color);
        g.fill(x, y + 1, x + 1, y + height - 1, color);
        g.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public static void panel(GuiGraphics g, int x, int y, int width, int height) {
        if (ScreenSwoosh.holds(x, y, width, height)) {
            return;
        }
        panel(g, x, y, width, height, 1f);
    }

    public static void panel(GuiGraphics g, int x, int y, int width, int height, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        if (alpha >= 0.99f) {
            MenuSkin.contrastArea(g, x + 1, y + 1, width - 2, height - 2);
        } else {
            g.setColor(1f, 1f, 1f, alpha);
            MenuSkin.contrastArea(g, x + 1, y + 1, width - 2, height - 2);
            g.setColor(1f, 1f, 1f, 1f);
        }
        outline(g, x, y, width, height, MenuSkin.fade(0xFF000000, alpha));
    }

    public static void widgetBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        widgetBox(g, x, y, width, height, hovered, 1f);
    }

    public static void widgetBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        g.setColor(1f, 1f, 1f, alpha);
        g.blitSprite(hovered ? VANILLA_BUTTON_HOVER : VANILLA_BUTTON, x, y, width, height);
        g.setColor(1f, 1f, 1f, 1f);
    }

    public static void disabledBox(GuiGraphics g, int x, int y, int width, int height, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        g.setColor(1f, 1f, 1f, alpha);
        g.blitSprite(VANILLA_BUTTON_DISABLED, x, y, width, height);
        g.setColor(1f, 1f, 1f, 1f);
    }

    public static void textField(GuiGraphics g, int x, int y, int width, int height, boolean focused) {
        g.blitSprite(focused ? VANILLA_FIELD_FOCUS : VANILLA_FIELD, x, y, width, height);
    }

    // Disabled text and accent boxes
    public static int disabledTextColor() {
        return 0xFFA0A0A0;
    }

    public static void accentBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered, float alpha) {
        widgetBox(g, x, y, width, height, hovered, alpha);
    }

    static void markedRow(GuiGraphics g, int x, int y, int width, int height, int accent, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        g.fill(x, y, x + width, y + height, MenuSkin.fade(accent, ROW_WASH * alpha));
    }

    // Headers and dividers
    public static int headerHeight() {
        return 14;
    }

    public static void header(GuiGraphics g, Font font, Component label, int x, int y, int width, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        int textWidth = font.width(label);
        int textX = x + width / 2 - textWidth / 2;
        int lineY = y + 4;
        int line = MenuSkin.fade(ruleColor(), alpha);
        if (textX - 6 > x) {
            g.fill(x, lineY, textX - 6, lineY + 1, line);
            g.fill(textX + textWidth + 6, lineY, x + width, lineY + 1, line);
        }
        g.drawString(font, label, textX, y, MenuSkin.fade(headingColor(), alpha), shadow());
    }

    public static void divider(GuiGraphics g, int x, int y, int width, float alpha) {
        g.fill(x, y, x + width, y + 1, MenuSkin.fade(0x60FFFFFF, alpha));
    }

    // Muted and danger styles
    public static int mutedTextColor() {
        return 0xFF707070;
    }

    public static int dangerTextColor(boolean hovered) {
        return hovered ? DANGER_LIT : titleTextColor();
    }

    public static void dangerBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered, float alpha) {
        widgetBox(g, x, y, width, height, hovered, alpha);
    }
}
