package com.sockywocky.creativeretabbed.client;

import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

final class CreditPreview {

    // Construction
    private CreditPreview() {}

    // Sizing
    static int guiScale() {
        return Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()));
    }

    static int pixels(int available) {
        int gui = guiScale();
        int pixels = Math.max(gui, gui * 3 / 2);
        while (pixels > gui && BannerTextures.WIDTH * pixels > available * gui) {
            pixels--;
        }
        return pixels;
    }

    static int size(int texels, int pixels) {
        return Mth.ceil(texels * pixels / (float) guiScale());
    }

    // Drawing
    static void draw(GuiGraphics g, int x, int y, int texW, int texH, int pixels, Consumer<GuiGraphics> blit) {
        int gui = guiScale();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1f / gui, 1f / gui, 1f);
        g.fill(-gui, -gui, texW * pixels + gui, texH * pixels + gui, 0xFF000000);
        g.pose().scale(pixels, pixels, 1f);
        blit.accept(g);
        g.pose().popPose();
    }
}
