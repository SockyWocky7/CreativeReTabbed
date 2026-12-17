package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import com.sockywocky.creativeretabbed.Config;

public class AccentSaturationSlider extends AbstractWidget {

    // Constants
    private static final int INSET = AccentHueSlider.INSET;
    private static final int TRACK_MARK = 0x80000000;

    // State
    private final SliderGlide glide = new SliderGlide();

    // Construction
    public AccentSaturationSlider(int x, int y, int width, int height) {
        super(x, y, width, height, Component.translatable("creativeretabbed.style.saturation"));
    }

    // Layout
    private int trackLeft() {
        return getX() + INSET;
    }

    private int trackSpan() {
        return Math.max(1, getWidth() - INSET * 2);
    }

    // Rendering
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        AccentHueSlider.drawTrack(g, this);
        int top = getY() + 1;
        int bottom = getY() + getHeight() - 1;
        int span = trackSpan();
        int left = trackLeft();

        int hue = Config.menuAccentHue();
        boolean neutral = hue == Config.MENU_ACCENT_NEUTRAL;
        for (int x = getX() + 1; x < getX() + getWidth() - 1; x++) {
            float fraction = Mth.clamp((x - left) / (float) span, 0f, 1f);
            float saturation = neutral ? 0f : Mth.clamp(AccentHueSlider.STRIP_SATURATION * fraction
                    * Config.MENU_SATURATION_MAX / 100f, 0f, 1f);
            g.fill(x, top, x + 1, bottom,
                    MenuSkin.hsvToRgb(neutral ? 0f : hue, saturation, AccentHueSlider.STRIP_VALUE));
        }

        int mark = left + Math.round(Config.MENU_SATURATION_DEFAULT / (float) Config.MENU_SATURATION_MAX * span);
        g.fill(mark, top, mark + 1, bottom, TRACK_MARK);

        double committed = Config.menuAccentSaturation() / (double) Config.MENU_SATURATION_MAX;
        int handle = left + (int) Math.round(glide.frame(committed) * span);
        AccentHueSlider.drawHandle(g, this, handle);
    }

    // Input
    @Override
    public void onClick(double mouseX, double mouseY) {
        applySaturation(mouseX);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        applySaturation(mouseX);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        glide.release();
        Config.setMenuAccentSaturation(Config.menuAccentSaturation());
    }

    // Helpers
    private void applySaturation(double mouseX) {
        float fraction = (float) (mouseX - trackLeft()) / trackSpan();
        glide.hold(fraction);
        int before = Config.menuAccentSaturation();
        Config.setMenuAccentSaturationLive(
                Mth.clamp(Math.round(fraction * Config.MENU_SATURATION_MAX), 0, Config.MENU_SATURATION_MAX));
        if (Config.menuAccentSaturation() != before) {
            Sfx.slide(fraction);
        }
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
