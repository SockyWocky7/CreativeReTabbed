package com.sockywocky.creativeretabbed.client;

import java.util.Set;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class BannerNotices {
    static final int GOLD = 0xFFFFD54F;
    private static final Component NEW = Component.translatable("creativeretabbed.colors.credits.new");

    private BannerNotices() {}

    private static BannerSeen history(boolean text) {
        return text ? RemoteBoxTextures.HISTORY : RemoteBanners.HISTORY;
    }

    // Counts
    static int count(boolean text) {
        BannerSeen history = history(text);
        if (!history.testing()) {
            if (!Config.SHOW_NEW_BANNERS.get()) return 0;
            if (text ? RemoteBoxTextures.isLocalTesting() : RemoteBanners.isLocalTesting()) return 0;
        }
        return history.pending().size();
    }

    static int total() {
        return unvisited(false) + unvisited(true);
    }

    private static int unvisited(boolean text) {
        return count(text) == 0 ? 0 : history(text).unvisited();
    }

    static void visitCredits() {
        RemoteBanners.HISTORY.visit();
        RemoteBoxTextures.HISTORY.visit();
    }

    static Component sidebar() {
        return total() > 0 ? NEW : null;
    }

    // Preview layout
    static int previewPixels(int width, Font font, boolean text) {
        return CreditPreview.pixels(count(text) == 0 ? width : width - font.width(NEW) - 18);
    }

    static int previewX(int left, int width, int bannerWidth, Font font, boolean text) {
        int margin = (width - bannerWidth) / 2;
        if (count(text) > 0) margin = Math.min(margin, width - bannerWidth - font.width(NEW) - 6);
        return left + Math.max(0, margin);
    }

    // Drawing
    static void render(GuiGraphics g, Font font, boolean text, String file, boolean hovered,
            int right, int centerY, int edge) {
        if (file == null || count(text) == 0 || !history(text).pending().contains(file)) return;
        if (hovered) {
            history(text).hover(file);
            return;
        }
        draw(g, font, Math.min(right + 5, edge - font.width(NEW)), centerY - 4);
    }

    static void draw(GuiGraphics g, Font font, int x, int y) {
        g.drawString(font, NEW, x, y, GOLD, true);
    }

    static boolean testing() {
        return RemoteBanners.HISTORY.testing() || RemoteBoxTextures.HISTORY.testing();
    }

    static void toggleTest() {
        boolean on = !testing();
        RemoteBanners.HISTORY.test(on ? RemoteBanners.availableFilenames() : Set.of());
        RemoteBoxTextures.HISTORY.test(on ? RemoteBoxTextures.availableFilenames() : Set.of());
        if (on && !testing()) {
            Feedback.error(Component.translatable("creativeretabbed.devmode.markAllNew.none"));
        }
    }
}
