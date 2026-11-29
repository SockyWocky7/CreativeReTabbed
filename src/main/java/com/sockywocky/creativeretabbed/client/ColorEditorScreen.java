package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public abstract class ColorEditorScreen extends Screen {

    // Uploads
    final EditorImageImports importedImages = new EditorImageImports();

    // Construction
    protected ColorEditorScreen(Component title) {
        super(title);
    }

    // Factory
    public static ColorEditorScreen open(ResourceLocation id, Component sectionName, boolean isMainTab) {
        if (Config.classicColorEditor()) {
            return new ColorPickerScreen(id, sectionName, isMainTab);
        }
        return new LayerEditorScreen(id, sectionName, isMainTab);
    }

    // Embedding
    public abstract void embedInto(int x, int y, int width, int height, Runnable onDone);

    public abstract boolean isEmbedded();

    public abstract void releaseEmbedded();

    public void leaveEmbedded() {
        discardEmbedded();
    }

    final void discardEmbedded() {
        importedImages.discard();
        releaseEmbedded();
    }

    // Screenshots
    public abstract void quickScreenshot(boolean textOnly);

    // Tour hooks
    public void renderTour(GuiGraphics g, int mouseX, int mouseY) {
    }

    public boolean tourCovers(double mouseX, double mouseY) {
        return false;
    }

    public boolean tourClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    public boolean tourKey(int keyCode) {
        return false;
    }

    public boolean tourBlocksTyping() {
        return false;
    }
}
