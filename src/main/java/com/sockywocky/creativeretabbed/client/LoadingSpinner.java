package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class LoadingSpinner {

    // Constants
    public static final int SQUARES = 8;
    private static final long STEP_MS = 90L;
    private static final int RING = 16;
    private static final int SIZE = 10;
    private static final int LEAD_SIZE = SIZE + 4;

    private static final int[] OFFSET_X = {-1, 0, 1, 1, 1, 0, -1, -1};
    private static final int[] OFFSET_Y = {-1, -1, -1, 0, 1, 1, 1, 0};

    private static final float PREVIEW_SCALE = 3f;
    private static final int PREVIEW_PAD = 12;

    // State
    private static boolean previewOn;
    private static long previewStart;

    // Construction
    private LoadingSpinner() {}

    // Layout
    public static int labelOffset() {
        return RING + LEAD_SIZE / 2 + 12;
    }

    public static long cycleMs() {
        return STEP_MS * SQUARES;
    }

    // Rendering
    public static void render(GuiGraphics g, int centerX, int centerY, long elapsedMs, int tint) {
        render(g, centerX, centerY, elapsedMs, tint, 1f);
    }

    static void renderLabeled(GuiGraphics g, int centerX, int centerY, long elapsedMs, float opacity) {
        render(g, centerX, centerY, elapsedMs, 0xFFFFFFFF, opacity);
        if (opacity > 0.03f) {
            g.drawCenteredString(Minecraft.getInstance().font, Component.translatable("creativeretabbed.tabs.loading"),
                    centerX, centerY + labelOffset(), MenuSkin.fade(MenuSkin.tint(0xFF8A9AA8), opacity));
        }
    }

    private static void render(GuiGraphics g, int centerX, int centerY, long elapsedMs, int tint, float opacity) {
        float lead = Math.floorMod(elapsedMs, STEP_MS * SQUARES) / (float) STEP_MS;
        for (int i = 0; i < SQUARES; i++) {
            float behind = lead - i;
            behind -= Mth.floor(behind / SQUARES) * SQUARES;

            float fade = 1f - behind / SQUARES;
            int alpha = Math.round(Mth.clamp(fade * fade * 255f, 26f, 255f) * opacity);

            int size = behind < 1f ? LEAD_SIZE : SIZE;
            int x = centerX + OFFSET_X[i] * RING - size / 2;
            int y = centerY + OFFSET_Y[i] * RING - size / 2;
            g.fill(x, y, x + size, y + size, (alpha << 24) | (tint & 0x00FFFFFF));
        }
    }

    public static void renderCentered(GuiGraphics g, int x, int y, int width, int height, long elapsedMs) {
        render(g, x + width / 2, y + height / 2, elapsedMs, 0xFFFFFFFF);
    }

    static void preview() {
        previewOn = true;
        previewStart = System.currentTimeMillis();
    }

    static boolean closePreview() {
        boolean was = previewOn;
        previewOn = false;
        return was;
    }

    public static void renderPreview(GuiGraphics g, Minecraft mc) {
        if (!(mc.screen instanceof AllSettingsScreen)) {
            previewOn = false;
        }
        if (!previewOn) {
            return;
        }
        int centerX = mc.getWindow().getGuiScaledWidth() / 2;
        int centerY = mc.getWindow().getGuiScaledHeight() / 2;
        int half = Math.round((RING + LEAD_SIZE / 2f) * PREVIEW_SCALE) + PREVIEW_PAD;

        g.fill(centerX - half, centerY - half, centerX + half, centerY + half, MenuSkin.tint(0xE60D1014));
        g.renderOutline(centerX - half, centerY - half, half * 2, half * 2, 0x40FFFFFF);

        g.pose().pushPose();
        g.pose().translate(centerX, centerY, 0);
        g.pose().scale(PREVIEW_SCALE, PREVIEW_SCALE, 1f);
        render(g, 0, 0, System.currentTimeMillis() - previewStart, 0xFFFFFFFF);
        g.pose().popPose();
    }
}
