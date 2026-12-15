package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.Window;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;
import com.sockywocky.creativeretabbed.mixin.ItemPickerMenuAccessor;

public final class SmoothGrid {

    // Constants
    private static final int ROW = 18;
    private static final int COLS = 9;
    private static final int ROWS = 5;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 17;
    private static final int SLOT_X = 9;
    private static final int SLOT_Y = 18;
    private static final int MAX_GLIDE_ROWS = 60;

    // State
    private static final SmoothScroll glide = new SmoothScroll();
    private static CreativeModeTab tab;
    private static int row;
    private static int shift;
    private static boolean snapPending;
    private static StickyPin pin;
    private static int clipDepth;
    private static int clipX;
    private static int clipY;
    private static int clipW;
    private static int clipH;

    // Construction
    private SmoothGrid() {}

    // Per frame update
    public static void frame(CreativeModeInventoryScreen screen) {
        clipDepth = 0;
        pin = null;
        CreativeModeTab selected = CreativeModeInventoryScreenAccessor.getSelectedTab();
        if (!enabled() || selected == null || !selected.canScroll()) {
            reset(selected);
            return;
        }
        int now = topRow(screen);
        if (selected != tab || snapPending || Math.abs(now - glide.displayed()) > MAX_GLIDE_ROWS) {
            tab = selected;
            snapPending = false;
            row = now;
            glide.jumpTo(now);
            shift = 0;
            return;
        }
        row = now;
        glide.setTarget(now);
        glide.advance();
        if (glide.isSettled()) {
            glide.jumpTo(now);
        }
        shift = Math.round((float) ((row - glide.displayed()) * ROW));
        if (gliding() && Config.stickySectionBanners() && !CreativeTabTools.filtering()) {
            pin = FastSectionRows.pinAt(row * ROW - shift);
        }
    }

    // Snapping
    public static void snap() {
        snapPending = true;
        shift = 0;
    }

    private static void reset(CreativeModeTab selected) {
        tab = selected;
        shift = 0;
        glide.jumpTo(row);
    }

    // Queries
    private static boolean enabled() {
        return Config.smoothCreativeGrid();
    }

    public static boolean gliding() {
        return shift != 0;
    }

    // Row helpers
    private static int topRow(CreativeModeInventoryScreen screen) {
        float offs = ((CreativeModeInventoryScreenAccessor) screen).getScrollOffs();
        return ((ItemPickerMenuAccessor) screen.getMenu()).invokeGetRowIndexForScroll(offs);
    }

    // Clip stack
    private static void scissor(GuiGraphics g, CreativeModeInventoryScreen screen) {
        beginClip(g, screen.getGuiLeft() + GRID_X, screen.getGuiTop() + GRID_Y, COLS * ROW, ROWS * ROW);
    }

    private static void scissorItems(GuiGraphics g, CreativeModeInventoryScreen screen) {
        int cover = pin == null ? 0 : pin.cover();
        beginClip(g, screen.getGuiLeft() + GRID_X, screen.getGuiTop() + GRID_Y + cover, COLS * ROW,
                ROWS * ROW - cover);
    }

    private static void unscissor(GuiGraphics g) {
        endClip(g);
    }

    public static void beginClip(GuiGraphics g, int x, int y, int w, int h) {
        if (clipDepth++ == 0) {
            Window window = Minecraft.getInstance().getWindow();
            double scale = window.getGuiScale();
            clipX = (int) (x * scale);
            clipY = (int) (window.getHeight() - (y + h) * scale);
            clipW = Math.max(0, (int) (w * scale));
            clipH = Math.max(0, (int) (h * scale));
        }
        g.enableScissor(x, y, x + w, y + h);
    }

    public static void endClip(GuiGraphics g) {
        clipDepth = Math.max(0, clipDepth - 1);
        g.disableScissor();
    }

    public static boolean clipping() {
        return clipDepth > 0;
    }

    // Scissor helpers
    public static void clipScissor(int x, int y, int w, int h, ScissorCall call) {
        int left = Math.max(x, clipX);
        int bottom = Math.max(y, clipY);
        int right = Math.min(x + w, clipX + clipW);
        int top = Math.min(y + h, clipY + clipH);
        call.apply(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
    }

    public static void restoreScissor(ScissorCall call) {
        call.apply(clipX, clipY, clipW, clipH);
    }

    // Scissor callback
    @FunctionalInterface
    public interface ScissorCall {
        void apply(int x, int y, int w, int h);
    }

    // Grid hit testing
    public static boolean overGrid(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        double x = mouseX - screen.getGuiLeft() - GRID_X;
        double y = mouseY - screen.getGuiTop() - GRID_Y;
        return x >= 0 && x < COLS * ROW && y >= 0 && y < ROWS * ROW;
    }

    // Slot helpers
    public static boolean isGridSlot(Slot slot) {
        return slot != null && slot.container == CreativeModeInventoryScreenAccessor.getContainer();
    }

    public static boolean slotOutOfView(Slot slot) {
        int y = slot.y + shift;
        return y + ROW <= GRID_Y || y >= GRID_Y + ROWS * ROW;
    }

    // Drawing with the glide offset
    public static void push(GuiGraphics g, CreativeModeInventoryScreen screen) {
        scissorItems(g, screen);
        g.pose().pushPose();
        g.pose().translate(0f, shift, 0f);
    }

    public static void pop(GuiGraphics g) {
        g.pose().popPose();
        unscissor(g);
    }

    // Row frames and incoming rows
    public static void renderFrames(GuiGraphics g, CreativeModeInventoryScreen screen, ResourceLocation texture) {
        if (!gliding()) {
            return;
        }
        int x = screen.getGuiLeft() + GRID_X;
        int top = screen.getGuiTop() + GRID_Y;
        int offset = Math.floorMod(shift, ROW);
        if (pin != null && pin.y() == 0) {
            scissorItems(g, screen);
        } else {
            scissor(g, screen);
        }
        for (int r = -1; r <= ROWS; r++) {
            g.blit(texture, x, top + r * ROW + offset, GRID_X, GRID_Y, COLS * ROW, ROW);
        }
        unscissor(g);
    }

    public static void renderIncomingRows(GuiGraphics g, CreativeModeInventoryScreen screen) {
        if (!gliding()) {
            return;
        }
        List<ItemStack> items = screen.getMenu().items;
        int total = (items.size() + COLS - 1) / COLS;
        int first;
        int last;
        if (shift > 0) {
            first = row - (shift + ROW - 1) / ROW;
            last = row - 1;
        } else {
            first = row + ROWS;
            last = row + ROWS - 1 + (-shift + ROW - 1) / ROW;
        }
        first = Math.max(first, row + Math.floorDiv(-shift, ROW));
        last = Math.min(last, row + Math.floorDiv(ROWS * ROW - 1 - shift, ROW));
        ResourceLocation tabId = BannerRenderer.CURRENT_TAB;
        boolean sectioned = tabId != null && !CreativeTabTools.filtering()
                && FancyTabSections.REGISTERED_TABS.containsKey(tabId);
        Font font = Minecraft.getInstance().font;
        int left = screen.getGuiLeft() + SLOT_X;
        int top = screen.getGuiTop() + SLOT_Y + shift;
        scissorItems(g, screen);
        for (int r = Math.max(0, first); r <= last && r < total; r++) {
            if (!sectioned || !FastSectionRows.isBannerRow(tabId, r)) {
                renderRow(g, font, items, r, left, top + (r - row) * ROW);
            }
        }
        if (sectioned && FastSectionRows.isBannerRow(tabId, row)) {
            renderRow(g, font, items, row, left, top);
        }
        unscissor(g);
    }

    private static void renderRow(GuiGraphics g, Font font, List<ItemStack> items, int r, int left, int y) {
        for (int c = 0; c < COLS; c++) {
            int index = r * COLS + c;
            if (index >= items.size()) {
                break;
            }
            ItemStack stack = items.get(index);
            if (stack.isEmpty()) {
                continue;
            }
            int x = left + c * ROW;
            g.renderItem(stack, x, y, index);
            g.renderItemDecorations(font, stack, x, y);
        }
    }

    // Banner rendering with the glide
    public static void renderBanners(CreativeModeInventoryScreen screen, GuiGraphics g,
            List<Section<?>> sections, int mouseX, int mouseY, BannerPass original) {
        if (!gliding()) {
            original.render(screen, g, sections, mouseX, mouseY);
            return;
        }
        int current = BannerRenderer.CURRENT_ROW;
        Section<?> pinned = pin == null ? null : FastSectionRows.sectionAt(pin.index());
        List<Section<?>> moving = new ArrayList<>(sections);
        moving.removeIf(section -> section == pinned);

        int extra = (Math.abs(shift) + ROW - 1) / ROW;
        int passes = (extra + ROWS - 1) / ROWS;
        int direction = shift > 0 ? -1 : 1;
        scissor(g, screen);
        FastSectionRows.unpinned(true);
        TwoToneText.setPoseAwareScissor(true);
        try {
            for (int pass = 0; pass <= passes; pass++) {
                int step = direction * ROWS * pass;
                int offset = step * ROW + shift;
                if (offset <= -ROWS * ROW || offset >= ROWS * ROW) {
                    continue;
                }
                renderAt(screen, g, moving, current + step, offset, mouseX, mouseY, original);
            }
            if (pinned != null) {
                renderAt(screen, g, List.of(pinned), FastSectionRows.startAt(pin.index()), pin.y(), mouseX,
                        mouseY - pin.y(), original);
            }
        } finally {
            TwoToneText.setPoseAwareScissor(false);
            FastSectionRows.unpinned(false);
            BannerRenderer.CURRENT_ROW = current;
            unscissor(g);
        }
    }

    private static void renderAt(CreativeModeInventoryScreen screen, GuiGraphics g, List<Section<?>> sections,
            int topRow, int offset, int mouseX, int mouseY, BannerPass original) {
        BannerRenderer.CURRENT_ROW = topRow;
        g.pose().pushPose();
        g.pose().translate(0f, offset, 0f);
        original.render(screen, g, sections, mouseX, mouseY);
        g.pose().popPose();
    }

    // Banner pass callback
    @FunctionalInterface
    public interface BannerPass {
        void render(CreativeModeInventoryScreen screen, GuiGraphics g, List<Section<?>> sections, int mouseX,
                int mouseY);
    }
}
