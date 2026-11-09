package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import com.sockywocky.creativeretabbed.Config;

public class AccentColorScreen extends Screen implements EmbeddedPane {

    // Constants
    private static final int BUTTON_W = 200;
    private static final int BUTTON_H = 20;
    private static final int SLIDER_H = 14;
    private static final int SWATCH_W = 14;

    // State
    private int buttonW = BUTTON_W;
    private int hueRowY;
    private boolean embedded;
    private int embedX;
    private int embedY;
    private int embedW;
    private int embedH;
    private Runnable onEmbeddedDone;

    // Construction
    public AccentColorScreen() {
        super(Component.translatable("creativeretabbed.style.accent"));
    }

    // Embedding into another pane
    @Override
    public void embedInto(int x, int y, int width, int height, Runnable onDone) {
        this.embedded = true;
        this.embedX = x;
        this.embedY = y;
        this.embedW = width;
        this.embedH = height;
        this.onEmbeddedDone = onDone;
    }

    // Layout
    private int centerX() {
        return embedded ? embedX + embedW / 2 : this.width / 2;
    }

    private int centerY() {
        return embedded ? embedY + embedH / 2 : this.height / 2;
    }

    private int doneY() {
        return embedded ? embedY + embedH - 28 : this.height - 28;
    }

    private int saturationRowY() {
        return hueRowY + SLIDER_H + 8;
    }

    // Widgets
    @Override
    protected void init() {
        int room = (embedded ? embedW : this.width) - 24 - (8 + Math.max(SWATCH_W, this.font.width("200%"))) * 2;
        buttonW = Math.max(80, Math.min(BUTTON_W, room));
        int x = centerX() - buttonW / 2;
        hueRowY = centerY() - SLIDER_H - 4;

        addRenderableWidget(new AccentHueSlider(x, hueRowY, buttonW, SLIDER_H));
        addRenderableWidget(new AccentSaturationSlider(x, saturationRowY(), buttonW, SLIDER_H));

        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.style.accent.reset"),
                        b -> reset())
                .bounds(x, saturationRowY() + SLIDER_H + 10, buttonW, BUTTON_H).build());

        addRenderableWidget(GlassButton.of(Component.translatable("gui.done"), b -> onClose()).accent()
                .bounds(x, doneY(), buttonW, BUTTON_H).build());
    }

    // Actions
    private void reset() {
        Config.setMenuAccentHue(Config.MENU_ACCENT_DEFAULT);
        Config.resetMenuAccentSaturation();
        rebuildWidgets();
    }

    // Closing
    @Override
    public void onClose() {
        if (embedded) {
            onEmbeddedDone.run();
            return;
        }
        ScreenNav.back();
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!embedded) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, centerX(), hueRowY - 34, 0xFFFFFFFF);
        g.drawCenteredString(this.font, Component.translatable("creativeretabbed.style.accent.desc"),
                centerX(), hueRowY - 20, 0xFFAAAAAA);

        int right = centerX() + buttonW / 2 + 8;
        g.fill(right, hueRowY, right + SWATCH_W, hueRowY + SLIDER_H, MenuSkin.accentSwatch());
        g.drawString(this.font, Component.literal(Config.menuAccentSaturation() + "%"),
                right, saturationRowY() + 3, 0xFFAAAAAA);
    }
}
