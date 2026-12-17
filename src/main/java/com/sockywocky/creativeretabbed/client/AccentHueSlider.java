package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public class AccentHueSlider extends AbstractWidget {

    // Constants
    static final float STRIP_SATURATION = 0.355f;
    static final float STRIP_VALUE = 0.839f;
    static final int INSET = 4;
    private static final int HANDLE_W = 8;
    private static final ResourceLocation TRACK = ResourceLocation.withDefaultNamespace("widget/slider");
    private static final ResourceLocation TRACK_FOCUS =
            ResourceLocation.withDefaultNamespace("widget/slider_highlighted");
    private static final ResourceLocation HANDLE = ResourceLocation.withDefaultNamespace("widget/slider_handle");
    private static final ResourceLocation HANDLE_LIT =
            ResourceLocation.withDefaultNamespace("widget/slider_handle_highlighted");
    private static final int NEUTRAL_W = 16;

    // State
    private final SliderGlide glide = new SliderGlide();

    // Construction
    public AccentHueSlider(int x, int y, int width, int height) {
        super(x, y, width, height, Component.translatable("creativeretabbed.style.accent.hue"));
    }

    // Layout
    private int trackLeft() {
        return getX() + INSET;
    }

    private int hueLeft() {
        return trackLeft() + NEUTRAL_W;
    }

    private int hueSpan() {
        return Math.max(1, getWidth() - INSET * 2 - NEUTRAL_W);
    }

    private int trackSpan() {
        return Math.max(1, getWidth() - INSET * 2);
    }

    private double fractionAt(double handleX) {
        return (handleX - trackLeft()) / trackSpan();
    }

    private double handleFor(double mouseX) {
        if (mouseX < hueLeft()) {
            return trackLeft() + NEUTRAL_W / 2;
        }
        return Mth.clamp(mouseX, hueLeft(), hueLeft() + hueSpan() - 1);
    }

    // Rendering
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawTrack(g, this);
        int top = getY() + 1;
        int bottom = getY() + getHeight() - 1;

        int neutral = MenuSkin.hsvToRgb(0f, 0f, STRIP_VALUE);
        g.fill(getX() + 1, top, hueLeft(), bottom, neutral);
        g.fill(hueLeft() - 1, top, hueLeft(), bottom, 0xFF000000);

        float strip = Mth.clamp(STRIP_SATURATION * MenuSkin.accentSaturationFactor(), 0f, 1f);
        int span = hueSpan();
        for (int x = hueLeft(); x < getX() + getWidth() - 1; x++) {
            int i = Math.min(x - hueLeft(), span - 1);
            g.fill(x, top, x + 1, bottom, MenuSkin.hsvToRgb(i * 360f / span, strip, STRIP_VALUE));
        }

        int hue = Config.menuAccentHue();
        int committed = hue == Config.MENU_ACCENT_NEUTRAL
                ? trackLeft() + NEUTRAL_W / 2
                : Mth.clamp(hueLeft() + Math.round(hue / 360f * span), hueLeft(), hueLeft() + span - 1);
        int handle = trackLeft() + (int) Math.round(glide.frame(fractionAt(committed)) * trackSpan());
        drawHandle(g, this, handle);
    }

    // Vanilla slider parts
    static void drawTrack(GuiGraphics g, AbstractWidget w) {
        g.blitSprite(w.isFocused() ? TRACK_FOCUS : TRACK, w.getX(), w.getY(), w.getWidth(), w.getHeight());
    }

    static void drawHandle(GuiGraphics g, AbstractWidget w, int center) {
        g.blitSprite(w.isHoveredOrFocused() ? HANDLE_LIT : HANDLE,
                center - HANDLE_W / 2, w.getY(), HANDLE_W, w.getHeight());
    }

    // Input
    @Override
    public void onClick(double mouseX, double mouseY) {
        applyHue(mouseX);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        applyHue(mouseX);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        glide.release();
        Config.setMenuAccentHue(Config.menuAccentHue());
    }

    // Helpers
    private void applyHue(double mouseX) {
        double handleFraction = fractionAt(handleFor(mouseX));
        glide.hold(handleFraction);
        int before = Config.menuAccentHue();
        if (mouseX < hueLeft()) {
            Config.setMenuAccentHueLive(Config.MENU_ACCENT_NEUTRAL);
        } else {
            float fraction = (float) (mouseX - hueLeft()) / hueSpan();
            Config.setMenuAccentHueLive(Mth.clamp(Math.round(fraction * 360f), 0, 360));
        }
        if (Config.menuAccentHue() != before) {
            Sfx.slide(handleFraction);
        }
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
