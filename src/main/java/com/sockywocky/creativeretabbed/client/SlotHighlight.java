package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;

import com.sockywocky.creativeretabbed.Config;

public final class SlotHighlight {

    // Constants
    private static final int SIZE = 16;

    // State
    private static final HoverFade FADE = new HoverFade();

    // Construction
    private SlotHighlight() {}

    // Hover tracking
    public static void reset() {
        FADE.reset();
    }

    public static void frame(CreativeModeInventoryScreen screen, int mouseX, int mouseY) {
        FADE.frame(slotAt(screen, mouseX, mouseY));
    }

    // Helpers
    private static Slot slotAt(CreativeModeInventoryScreen screen, int mouseX, int mouseY) {
        double x = mouseX - screen.getGuiLeft();
        double y = mouseY - screen.getGuiTop();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive() && x >= slot.x - 1 && x < slot.x + SIZE + 1 && y >= slot.y - 1
                    && y < slot.y + SIZE + 1) {
                return slot;
            }
        }
        return null;
    }

    // Rendering
    public static void render(GuiGraphics g, Slot slot) {
        if (!slot.isActive() || !slot.isHighlightable()) {
            return;
        }
        int color = FADE.tint(Config.itemHighlightColor(), slot);
        if (color != 0) {
            AbstractContainerScreen.renderSlotHighlight(g, slot.x, slot.y, 0, color);
        }
    }
}
