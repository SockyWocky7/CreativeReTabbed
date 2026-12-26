package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.mojang.blaze3d.systems.RenderSystem;

abstract class GlassList<E extends ContainerObjectSelectionList.Entry<E>> extends ContainerObjectSelectionList<E> {

    // Constants
    private static final ResourceLocation SCROLLER = ResourceLocation.withDefaultNamespace("widget/scroller");
    private static final ResourceLocation SCROLLER_BACKGROUND =
            ResourceLocation.withDefaultNamespace("widget/scroller_background");
    private static final int SCROLLER_MIN_H = 32;

    private boolean toBorder;

    // Construction
    GlassList(Minecraft mc, int width, int height, int top, int itemHeight) {
        super(mc, width, height, top, itemHeight);
    }

    void toBorder() {
        toBorder = true;
    }

    // Backing
    SwooshPanels.Panel well() {
        return new SwooshPanels.Panel(getX(), getY(), getWidth(), getHeight());
    }

    @Override
    protected void renderListBackground(GuiGraphics g) {
        SwooshPanels.Panel well = well();
        if (!ScreenSwoosh.holdsWell(well)) {
            ScreenSwoosh.still(g, () -> GlassSkin.well(g, well, !toBorder, 1f));
        }
    }

    @Override
    protected void renderListSeparators(GuiGraphics g) {
        ScreenSwoosh.still(g, () -> ScrollEdge.fades(g, getX(), getY(), getWidth(), getHeight(),
                getScrollAmount(), getMaxScroll() - getScrollAmount()));
    }

    @Override
    protected boolean scrollbarVisible() {
        return false;
    }

    @Override
    protected void renderDecorations(GuiGraphics g, int mouseX, int mouseY) {
        if (getMaxScroll() > 0) {
            ScreenSwoosh.still(g, () -> renderScroller(g));
        }
    }

    private void renderScroller(GuiGraphics g) {
        int thumbH = Mth.clamp(getHeight() * getHeight() / getMaxPosition(), SCROLLER_MIN_H, getHeight() - 8);
        int thumbY = getY() + (int) getScrollAmount() * (getHeight() - thumbH) / getMaxScroll();
        RenderSystem.enableBlend();
        g.blitSprite(SCROLLER_BACKGROUND, getScrollbarPosition(), getY(), SCROLLBAR_WIDTH, getHeight());
        g.blitSprite(SCROLLER, getScrollbarPosition(), thumbY, SCROLLBAR_WIDTH, thumbH);
        RenderSystem.disableBlend();
    }
}
