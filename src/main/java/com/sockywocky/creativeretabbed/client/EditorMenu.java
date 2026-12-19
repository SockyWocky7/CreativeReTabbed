package com.sockywocky.creativeretabbed.client;

import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class EditorMenu {

    // Item record
    record Item(Component label, boolean danger, BooleanSupplier enabled, Runnable action) {

        static Item of(Component label, Runnable action) {
            return new Item(label, false, () -> true, action);
        }
    }

    // Constants
    private static final int ROW_H = 14;
    private static final int PAD = 3;
    private static final int TEXT_PAD = 8;
    private static final int MIN_W = 90;

    // State
    private final List<Item> items;
    private int x;
    private final int y;
    private int width;
    private final int height;
    private GlassDropdown.Palette palette = GlassDropdown.Palette.standard();
    private boolean centered;

    // Construction
    EditorMenu(Font font, int anchorX, int anchorY, boolean alignRight, boolean above, List<Item> items,
            int screenW, int screenH) {
        this.items = items;
        int w = MIN_W;
        for (Item item : items) {
            w = Math.max(w, font.width(item.label()) + TEXT_PAD * 2);
        }
        this.width = w;
        this.height = items.size() * ROW_H + PAD * 2;
        this.x = Mth.clamp(alignRight ? anchorX - w : anchorX, 2, Math.max(2, screenW - w - 2));
        this.y = Mth.clamp(above ? anchorY - height : anchorY, 2, Math.max(2, screenH - height - 2));
    }

    EditorMenu palette(GlassDropdown.Palette value) {
        this.palette = value;
        return this;
    }

    EditorMenu centered(int centerX, int minWidth, int screenW) {
        this.centered = true;
        this.width = Math.max(width, minWidth);
        this.x = Mth.clamp(centerX - width / 2, 2, Math.max(2, screenW - width - 2));
        return this;
    }

    // Hit testing
    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (!contains(mouseX, mouseY)) {
            return -1;
        }
        int row = (int) Math.floor((mouseY - y - PAD) / ROW_H);
        return row >= 0 && row < items.size() ? row : -1;
    }

    // Rendering
    void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        GlassDropdown.panel(g, x, y, width, height, palette);
        int hot = rowAt(mouseX, mouseY);
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            boolean enabled = item.enabled().getAsBoolean();
            int top = y + PAD + i * ROW_H;
            boolean hovered = enabled && i == hot;
            GlassDropdown.row(g, x, top, width, ROW_H, hovered);
            int color = item.danger() && enabled
                    ? GlassSkin.dangerTextColor(hovered)
                    : GlassDropdown.rowText(false, enabled);
            int textX = centered ? x + (width - font.width(item.label())) / 2 : x + TEXT_PAD;
            g.drawString(font, item.label(), textX, top + (ROW_H - 8) / 2, color, GlassSkin.shadow());
        }
    }

    // Input
    boolean click(double mouseX, double mouseY) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        int row = rowAt(mouseX, mouseY);
        if (row >= 0 && items.get(row).enabled().getAsBoolean()) {
            UiSound.click();
            items.get(row).action().run();
        }
        return true;
    }
}
