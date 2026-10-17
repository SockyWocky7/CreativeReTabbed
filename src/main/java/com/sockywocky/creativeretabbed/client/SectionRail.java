package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.Config;

public final class SectionRail {
    // Construction
    private SectionRail() {}

    // Layout constants
    public static final int VANILLA_W = 195;
    public static final int TRACK_X = 174;
    public static final int TRACK_Y = 17;
    public static final int TRACK_H = 112;
    public static final int RAIL_W = 18;
    public static final int EXTRA = RAIL_W - 14;

    // Inner track metrics
    static final int INNER_X = TRACK_X + 1;
    static final int INNER_Y = TRACK_Y + 1;
    static final int INNER_W = RAIL_W - 2;
    static final int INNER_H = TRACK_H - 2;
    static final int CELL = 18;

    // Button metrics
    static final int BUTTON_W = 9;
    static final int BUTTON_H = 10;
    static final int BUTTON_Y = 5;
    private static final int BUTTON_GAP = 2;
    private static final int ARROWS_X = 171;
    private static final int ARROWS_W = 20;
    private static final int GRID_RIGHT = 170;

    // Split and scroller metrics
    private static final int SCROLL_SPLIT = 181;
    private static final int FIXED_SPLIT = 191;
    private static final int SCROLLER_W = 12;
    private static final int SCROLLER_H = 15;
    private static final int SCROLLER_HALF = 6;

    // Window sizing
    public static int windowWidth() {
        return Config.classicSectionSidebar() ? VANILLA_W : VANILLA_W + EXTRA;
    }

    public static boolean wide(CreativeModeInventoryScreen screen) {
        return screen.getXSize() == VANILLA_W + EXTRA;
    }

    public static int split(boolean scrolls) {
        return scrolls ? SCROLL_SPLIT : FIXED_SPLIT;
    }

    // Button and arrow placement
    static boolean arrowsShown(CreativeModeInventoryScreen screen) {
        return Config.fabricPageArrows() && CreativePageButton.pages(screen).size() > 1;
    }

    static int arrowsX(CreativeModeInventoryScreen screen) {
        return wide(screen) ? TRACK_X - (ARROWS_W - RAIL_W) / 2 : ARROWS_X;
    }

    static int buttonX(CreativeModeInventoryScreen screen) {
        if (arrowsShown(screen)) {
            return Math.min(arrowsX(screen) - BUTTON_GAP, GRID_RIGHT) - BUTTON_W;
        }
        return TRACK_X + (RAIL_W - BUTTON_W + 1) / 2;
    }

    static boolean sectionButtonShown(CreativeModeInventoryScreen screen) {
        return wide(screen) && Config.creativeSectionButton() && SectionIndexPanel.active();
    }

    static int toolSlotX(CreativeModeInventoryScreen screen, int slot) {
        return buttonX(screen) - slot * (BUTTON_GAP + BUTTON_W);
    }

    // Hit testing
    static boolean overTrack(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        int x = screen.getGuiLeft() + TRACK_X;
        int y = screen.getGuiTop() + TRACK_Y;
        return mouseX >= x && mouseX < x + RAIL_W && mouseY >= y && mouseY < y + TRACK_H;
    }

    public static boolean insideScrollbar(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        int x = screen.getGuiLeft() + INNER_X;
        int y = screen.getGuiTop() + INNER_Y;
        return mouseX >= x && mouseX < x + INNER_W && mouseY >= y && mouseY < y + INNER_H;
    }

    // Drawing
    public static void drawScroller(GuiGraphics g, ResourceLocation sprite, int x, int y) {
        var sprites = Minecraft.getInstance().getGuiSprites();
        TextureAtlasSprite atlasSprite = sprites.getSprite(sprite);
        if (!(sprites.getSpriteScaling(atlasSprite) instanceof GuiSpriteScaling.Stretch)) {
            g.blitSprite(sprite, x, y, INNER_W, SCROLLER_H);
            return;
        }
        g.blitSprite(sprite, SCROLLER_W, SCROLLER_H, 0, 0, x, y, SCROLLER_HALF, SCROLLER_H);
        for (int i = 0; i < INNER_W - SCROLLER_W; i++) {
            g.blitSprite(sprite, SCROLLER_W, SCROLLER_H, SCROLLER_HALF - 1, 0, x + SCROLLER_HALF + i, y, 1,
                    SCROLLER_H);
        }
        g.blitSprite(sprite, SCROLLER_W, SCROLLER_H, SCROLLER_HALF, 0, x + INNER_W - SCROLLER_HALF, y,
                SCROLLER_HALF, SCROLLER_H);
    }
}
