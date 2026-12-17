package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import com.sockywocky.creativeretabbed.Config;

public class AccentColorScreen extends Screen implements EmbeddedPane {

    // Constants
    private static final int BUTTON_W = 200;
    private static final int BUTTON_H = MenuLayout.ROW_H;
    private static final int SLIDER_H = MenuLayout.ROW_H;
    private static final int LABEL_H = 11;
    private static final int PREVIEW_H = 24;
    private static final int LINE_H = 10;

    // State
    private int buttonW = BUTTON_W;
    private int descY;
    private int hueRowY;
    private int saturationRowY;
    private int previewY;
    private boolean showPreview;
    private List<FormattedCharSequence> desc = List.of();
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
        return embedded ? MenuLayout.paneFooterY(embedY + embedH) : MenuLayout.doneY(this.height);
    }

    // Widgets
    @Override
    protected void init() {
        int room = (embedded ? embedW : this.width) - 24;
        buttonW = Math.max(80, Math.min(BUTTON_W, room));
        int x = centerX() - buttonW / 2;
        layoutRows();

        addRenderableWidget(new AccentHueSlider(x, hueRowY, buttonW, SLIDER_H));
        addRenderableWidget(new AccentSaturationSlider(x, saturationRowY, buttonW, SLIDER_H));

        int resetY = showPreview ? previewY + PREVIEW_H + MenuLayout.SPACE_WIDE : previewY;
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.style.accent.reset"),
                        b -> reset())
                .bounds(x, resetY, buttonW, BUTTON_H).build());

        int doneW = embedded ? MenuLayout.paneWidth(embedW) : MenuLayout.panelWidth(this.width);
        addRenderableWidget(GlassButton.of(Component.translatable("gui.done"), b -> onClose()).accent()
                .bounds(centerX() - doneW / 2, doneY(), doneW, BUTTON_H).build());
    }

    private void layoutRows() {
        desc = this.font.split(Component.translatable("creativeretabbed.style.accent.desc"), buttonW);
        int top = embedded ? embedY + MenuLayout.HEADER_BOTTOM : MenuLayout.DESC_Y;
        int space = doneY() - MenuLayout.SPACE - top;
        int sliders = LABEL_H + SLIDER_H + MenuLayout.SPACE + LABEL_H + SLIDER_H;
        int height = desc.size() * LINE_H + MenuLayout.SPACE_WIDE + sliders + MenuLayout.SPACE_WIDE + BUTTON_H;
        int preview = LABEL_H + PREVIEW_H + MenuLayout.SPACE_WIDE;
        showPreview = height + preview <= space;
        if (showPreview) {
            height += preview;
        }
        descY = top + Math.max(0, (space - height) / 2);
        hueRowY = descY + desc.size() * LINE_H + MenuLayout.SPACE_WIDE + LABEL_H;
        saturationRowY = hueRowY + SLIDER_H + MenuLayout.SPACE + LABEL_H;
        previewY = saturationRowY + SLIDER_H + MenuLayout.SPACE_WIDE + (showPreview ? LABEL_H : 0);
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
        g.drawCenteredString(this.font, this.title, centerX(),
                embedded ? embedY + MenuLayout.HEADER_TEXT : MenuLayout.TITLE_Y, 0xFFFFFFFF);
        for (int i = 0; i < desc.size(); i++) {
            g.drawCenteredString(this.font, desc.get(i), centerX(), descY + i * LINE_H, 0xFFFFFFFF);
        }

        int hue = Config.menuAccentHue();
        drawLabel(g, "creativeretabbed.style.accent.hue", hue == Config.MENU_ACCENT_NEUTRAL
                ? Component.translatable("creativeretabbed.style.accent.gray")
                : Component.literal(hue + "\u00B0"), hueRowY);
        drawLabel(g, "creativeretabbed.style.saturation",
                Component.literal(Config.menuAccentSaturation() + "%"), saturationRowY);
        if (showPreview) {
            drawPreview(g);
        }
    }

    private void drawLabel(GuiGraphics g, String key, Component value, int rowY) {
        int x = centerX() - buttonW / 2;
        g.drawString(this.font, Component.translatable(key), x, rowY - LABEL_H, 0xFFFFFFFF);
        g.drawString(this.font, value, x + buttonW - this.font.width(value), rowY - LABEL_H, 0xFFFFFFFF);
    }

    // Sample of the accented elements
    private void drawPreview(GuiGraphics g) {
        int x = centerX() - buttonW / 2;
        g.drawString(this.font, Component.translatable("creativeretabbed.style.accent.preview"),
                x, previewY - LABEL_H, 0xFFFFFFFF);
        g.fill(x, previewY, x + buttonW, previewY + PREVIEW_H, GlassSkin.cardColor(false));
        GlassSkin.outline(g, x, previewY, buttonW, PREVIEW_H, GlassSkin.accent());
        GlassSkin.changedBar(g, x, previewY, PREVIEW_H, 1f);
        g.drawString(this.font, Component.translatable("creativeretabbed.style.accent.sample"),
                x + 8, previewY + (PREVIEW_H - 8) / 2, GlassSkin.accent());
        GlassToggle.drawTrack(g, x + buttonW - 30, previewY + (PREVIEW_H - 12) / 2, 1f, false, 1f);
    }
}
