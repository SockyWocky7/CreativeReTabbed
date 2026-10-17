package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.Config;

final class SectionTooltip {

    // Constants
    private static final int Z = 400;
    private static final int TEXT_H = 8;
    private static final int EDGE = 4;

    private SectionTooltip() {}

    // Rendering
    static void render(GuiGraphics g, Font font, ResourceLocation id, Component title, int mouseX, int mouseY) {
        if (id == null) {
            WhiteTooltip.Palette was = WhiteTooltip.arm();
            g.renderTooltip(font, title, mouseX, mouseY);
            WhiteTooltip.restore(was);
            return;
        }
        TwoToneText.Look look = new TwoToneText.Look(Config.textColorFor(id), Config.textSecondaryColorFor(id),
                Config.twoToneSplitFor(id), false, null, 1, 1, Config.textOutlineColorFor(id), false);
        int pad = look.outline() != null ? 1 : 0;
        int shadowX = look.manualShadow() != null ? Math.max(0, look.shadowDx()) : look.vanillaShadow() ? 1 : 0;
        int shadowY = look.manualShadow() != null ? Math.max(0, look.shadowDy()) : 0;
        int w = font.width(title) + pad * 2 + shadowX;
        int h = TEXT_H + pad * 2 + shadowY;

        int x = mouseX + 12;
        int y = mouseY - 12;
        int screenW = g.guiWidth();
        int screenH = g.guiHeight();
        if (x + w > screenW - EDGE) {
            x = Math.max(EDGE, mouseX - 24 - w);
        }
        if (y + h + 3 > screenH) {
            y = screenH - h - 3;
        }
        y = Math.max(EDGE, y);

        g.pose().pushPose();
        WhiteTooltip.background(g, x, y, w, h, Z, WhiteTooltip.forSection(id));
        g.pose().translate(0f, 0f, Z);
        int textX = x + pad;
        TwoToneText.draw(g, font, title, textX, y + pad, textX + font.width(title) + 1, look);
        g.pose().popPose();
    }
}
