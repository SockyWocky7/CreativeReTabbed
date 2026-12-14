package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class BannerNotices {
    private static final Component NEW = Component.translatable("creativeretabbed.colors.credits.new");
    private static final int GOLD = 0xFFFFD54F;

    private BannerNotices() {}

    private static BannerSeen history(boolean text) {
        return text ? RemoteBoxTextures.HISTORY : RemoteBanners.HISTORY;
    }

    static int count(boolean text) {
        if (!Config.SHOW_NEW_BANNERS.get()) return 0;
        if (text ? RemoteBoxTextures.isLocalTesting() : RemoteBanners.isLocalTesting()) return 0;
        return history(text).pending().size();
    }

    static int total() {
        return count(false) + count(true);
    }

    static Component sidebar() {
        return total() > 0 ? NEW : null;
    }

    static int previewPixels(int width, Font font, boolean text) {
        return CreditPreview.pixels(count(text) == 0 ? width : width - font.width(NEW) - 18);
    }

    static int previewX(int left, int width, int bannerWidth, Font font, boolean text) {
        int margin = (width - bannerWidth) / 2;
        if (count(text) > 0) margin = Math.min(margin, width - bannerWidth - font.width(NEW) - 6);
        return left + Math.max(0, margin);
    }

    static void render(GuiGraphics g, Font font, boolean text, String file, boolean hovered,
            int right, int centerY, int edge) {
        if (count(text) == 0 || !history(text).pending().contains(file)) return;
        if (hovered) {
            history(text).hover(file);
            return;
        }
        if (right + 5 + font.width(NEW) > edge) {
            dot(g, edge - 4, centerY - 2);
            return;
        }
        draw(g, font, right + 5, centerY - 4);
    }

    static void dot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, GOLD);
    }

    static void draw(GuiGraphics g, Font font, int x, int y) {
        g.drawString(font, NEW, x, y, GOLD, false);
        TitleShine.subtle(g, font, NEW.getVisualOrderText(), x, y, GOLD, Util.getMillis());
    }
}
