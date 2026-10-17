package com.sockywocky.creativeretabbed.client.nativesections;

import com.mojang.blaze3d.platform.Window;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.BoxTextures;
import com.sockywocky.creativeretabbed.client.ColorSpec;
import com.sockywocky.creativeretabbed.client.SectionBanner;
import com.sockywocky.creativeretabbed.client.TwoToneText;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class NativeBannerPainter {

    private static final int FRAME = 1;
    public static final int CELL_W = SectionBanner.WIDTH + 2 * FRAME;
    public static final int CELL_H = SectionBanner.HEIGHT + 2 * FRAME;
    public static final int TEXT_X = 5;
    public static final int TEXT_Y = 5;
    public static final int BOX_INSET = 2;
    public static final int BOX_RIGHT_PAD = 8;
    private static final int TEXT_RIGHT_MARGIN = 3;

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
    public static void draw(GuiGraphics g, Font font, int x, int y, ResourceLocation id, Component title,
            ResourceLocation sprite, boolean hoverOnly) {
        draw(g, font, x, y, id, title, sprite, hoverOnly, Config.textColorFor(id), false);
    }

    public static void draw(GuiGraphics g, Font font, int x, int y, ResourceLocation id, Component title,
            ResourceLocation sprite, boolean hoverOnly, ColorSpec primary, boolean bevels) {
        boolean hovered = isHoveredNow(x, y);
        if (!TwoToneText.renderTargetActive()) {
            SimulatedSource.setPlaying(sprite, !hoverOnly || hovered);
        }
        g.blitSprite(sprite, CELL_W, CELL_H, FRAME, FRAME, x + FRAME, y + FRAME,
                CELL_W - 2 * FRAME, CELL_H - 2 * FRAME);
        if (bevels) {
            SectionBanner.drawGridBridge(g, x, y);
        }

        int textX = x + TEXT_X;
        int textY = y + TEXT_Y;
        int maxX = x + CELL_W - TEXT_RIGHT_MARGIN;
        int viewMaxX = textX + Math.round((maxX - textX) * Config.scrollCutoffFor(id));
        int textW = Math.min(font.width(title), viewMaxX - textX);

        if (Config.tintedTextBoxFor(id)) {
            ResourceLocation boxTexture = BoxTextures.resolve(Config.boxTextureRefFor(id));
            BoxTextures.draw(g, boxTexture, x + BOX_INSET, y + BOX_INSET, x + textW + BOX_RIGHT_PAD,
                    y + CELL_H - BOX_INSET, Config.boxColorFor(id), Config.boxDarkenFor(id), Config.boxOpacityFor(id));
        }

        TwoToneText.draw(g, font, title, textX, textY, viewMaxX, SectionBanner.lookFor(id, primary));
    }

    // Helpers
    private static boolean isHoveredNow(int x, int y) {
        Window window = Minecraft.getInstance().getWindow();
        double mouseX = Minecraft.getInstance().mouseHandler.xpos() / window.getGuiScale();
        double mouseY = Minecraft.getInstance().mouseHandler.ypos() / window.getGuiScale();
        return mouseX >= x && mouseX <= x + CELL_W && mouseY >= y && mouseY <= y + CELL_H;
    }
}
