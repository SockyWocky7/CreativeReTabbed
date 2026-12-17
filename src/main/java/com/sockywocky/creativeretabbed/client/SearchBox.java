package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class SearchBox extends EditBox {

    public static final int ICON_W = 14;

    private boolean drawingText;

    // Construction
    public SearchBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
    }

    // Text area
    @Override
    public int getInnerWidth() {
        return drawingText ? getWidth() : getWidth() - 8 - ICON_W;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        super.onClick(mouseX - ICON_W, mouseY);
    }

    // Drawing
    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) {
            return;
        }
        int x = getX();
        int y = getY();
        int w = getWidth();
        GlassSkin.textField(g, x, y, w, getHeight(), isFocused());
        GlassSidebar.magnifier(g, x + 6, y + (getHeight() - 6) / 2, GlassSkin.bodyTextColor());

        drawingText = true;
        setBordered(false);
        setX(x + 4 + ICON_W);
        setY(y + (getHeight() - 8) / 2);
        setWidth(w - 8 - ICON_W);
        super.renderWidget(g, mouseX, mouseY, partialTick);
        setX(x);
        setY(y);
        setWidth(w);
        setBordered(true);
        drawingText = false;
    }
}
