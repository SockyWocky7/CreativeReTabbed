package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;

public interface EmbeddedPane {

    // Embedding
    void embedInto(int x, int y, int width, int height, Runnable onDone);

    default void onEmbeddedChanged(Runnable listener) {
    }

    // Tour hooks
    default void renderTour(GuiGraphics g, int mouseX, int mouseY) {
    }

    default boolean tourCovers(double mouseX, double mouseY) {
        return false;
    }

    default boolean tourClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean tourKey(int keyCode) {
        return false;
    }

    default boolean tourBlocksTyping() {
        return false;
    }
}
