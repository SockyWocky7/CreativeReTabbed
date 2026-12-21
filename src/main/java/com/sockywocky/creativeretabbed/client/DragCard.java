package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

final class DragCard {

    // Constants
    static final int COLUMNS = 9;
    private static final int ITEM_ROWS = 3;
    private static final int SECTION_ROWS = 2;
    private static final int CELL = 18;
    private static final int PAD = 4;
    private static final int TEXT_ROW = 11;
    private static final int OFFSET = 8;
    private static final int MARGIN = 3;
    private static final float Z = 400f;

    // Sizes
    static int capacity(boolean banner) {
        return COLUMNS * (banner ? SECTION_ROWS : ITEM_ROWS);
    }

    record Size(int columns, int rows, int hidden, int width, int height) {

        static Size of(int count, boolean banner) {
            int shown = Math.min(count, capacity(banner));
            int columns = banner ? COLUMNS : Math.max(1, Math.min(shown, COLUMNS));
            int rows = (shown + COLUMNS - 1) / COLUMNS;
            int hidden = count - shown;
            int height = PAD * 2 + rows * CELL + (banner ? SectionBanner.ROW_H : 0) + (hidden > 0 ? TEXT_ROW : 0);
            return new Size(columns, rows, hidden, PAD * 2 + columns * CELL, height);
        }
    }

    private DragCard() {}

    // Dragged items
    static void items(GuiGraphics g, Font font, int mouseX, int mouseY, List<ItemStack> stacks, int total) {
        if (total > 0) {
            render(g, font, mouseX, mouseY, null, null, stacks, total);
        }
    }

    static void section(GuiGraphics g, Font font, int mouseX, int mouseY, ResourceLocation id, Component title,
            List<ItemStack> stacks, int total) {
        render(g, font, mouseX, mouseY, id, title, stacks, total);
    }

    // Rendering
    private static void render(GuiGraphics g, Font font, int mouseX, int mouseY, ResourceLocation id,
            Component title, List<ItemStack> stacks, int total) {
        Size size = Size.of(total, id != null);
        int x = Mth.clamp(mouseX + OFFSET, MARGIN, Math.max(MARGIN, g.guiWidth() - size.width() - MARGIN));
        int y = mouseY - OFFSET - size.height();
        if (y < MARGIN) {
            y = mouseY + OFFSET * 2;
        }

        g.pose().pushPose();
        g.pose().translate(0f, 0f, Z);
        GlassDropdown.panel(g, x, y, size.width(), size.height(), palette(id));
        int top = y + PAD;
        if (id != null) {
            SectionBanner.drawFor(g, font, x + PAD, top, id, title, false);
            top += SectionBanner.ROW_H;
        }
        for (int i = 0; i < stacks.size(); i++) {
            SafeIcon.render(g, stacks.get(i), x + PAD + 1 + i % COLUMNS * CELL, top + 1 + i / COLUMNS * CELL);
        }
        if (size.hidden() > 0) {
            Component more = Component.translatable("creativeretabbed.editor.drag.more", size.hidden());
            g.drawString(font, more, x + PAD + 1, top + size.rows() * CELL + 2, GlassSkin.titleTextColor(),
                    GlassSkin.shadow());
        }
        g.pose().popPose();
    }

    private static GlassDropdown.Palette palette(ResourceLocation id) {
        if (id == null) {
            return GlassDropdown.Palette.standard();
        }
        WhiteTooltip.Palette edge = WhiteTooltip.forSection(id);
        return new GlassDropdown.Palette(edge.top(), edge.bottom(), WhiteTooltip.BACKGROUND);
    }
}
