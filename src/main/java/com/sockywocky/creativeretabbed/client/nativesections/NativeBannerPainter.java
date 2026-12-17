package com.sockywocky.creativeretabbed.client.nativesections;

import com.mojang.blaze3d.platform.Window;

import com.sockywocky.creativeretabbed.client.SectionBanner;
import com.sockywocky.creativeretabbed.client.TwoToneText;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

public final class NativeBannerPainter {

    private static final int FRAME = 1;
    public static final int CELL_W = SectionBanner.WIDTH + 2 * FRAME;
    public static final int CELL_H = SectionBanner.HEIGHT + 2 * FRAME;
    // Construction
    private NativeBannerPainter() {}

    // Checks
    public static boolean canPaint(ResourceLocation sprite) {
        if (sprite == null || !SimulatedSupport.isLoaded()) {
            return false;
        }
        TextureAtlasSprite found = Minecraft.getInstance().getGuiSprites().getSprite(sprite);
        return found != null && !MissingTextureAtlasSprite.getLocation().equals(found.contents().name());
    }

    // Drawing
    public static void draw(GuiGraphics g, int x, int y, ResourceLocation sprite, boolean hoverOnly, boolean bevels) {
        boolean hovered = SectionBanner.forcedPlaying() || isHoveredNow(x, y);
        if (!TwoToneText.renderTargetActive()) {
            SimulatedSource.setPlaying(sprite, !hoverOnly || hovered);
        }
        g.blitSprite(sprite, CELL_W, CELL_H, FRAME, FRAME, x + FRAME, y + FRAME,
                CELL_W - 2 * FRAME, CELL_H - 2 * FRAME);
        if (bevels) {
            SectionBanner.drawGridBridge(g, x, y);
        }
    }

    // Helpers
    private static boolean isHoveredNow(int x, int y) {
        Window window = Minecraft.getInstance().getWindow();
        double mouseX = Minecraft.getInstance().mouseHandler.xpos() / window.getGuiScale();
        double mouseY = Minecraft.getInstance().mouseHandler.ypos() / window.getGuiScale();
        return mouseX >= x && mouseX <= x + CELL_W && mouseY >= y && mouseY <= y + CELL_H;
    }
}
