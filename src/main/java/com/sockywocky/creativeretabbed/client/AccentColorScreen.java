package com.sockywocky.creativeretabbed.client;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import com.sockywocky.creativeretabbed.Config;

public class AccentColorScreen extends Screen implements EmbeddedPane {

    // Constants
    private static final int PAD = MenuLayout.SPACE_WIDE;
    private static final int BUTTON_H = MenuLayout.ROW_H;
    private static final int HUE_H = 12;
    private static final int COPY_W = 50;
    private static final int RESET_W = 46;
    private static final float MIN_VALUE = 0.4f;
    private static final int LINE_H = 10;
    private static final int EXAMPLE_PAD = 6;

    private record Example(MenuSection section, Component name) {}

    private static final List<Example> EXAMPLES = List.of(
            new Example(MenuSection.BLUE, Component.translatable("creativeretabbed.style.accent.mainMenus")),
            new Example(MenuSection.LIGHT_BLUE, Component.translatable("creativeretabbed.settings.group.tabEditor")),
            new Example(MenuSection.DARK_BLUE, Component.translatable("creativeretabbed.arranger.title")),
            new Example(MenuSection.CYAN, Component.translatable("creativeretabbed.layers.title")));

    // State
    private int panelX;
    private int panelW = MenuLayout.PANEL_W;
    private int chromeY;
    private int descY;
    private int padY;
    private int padH;
    private int hueY;
    private int hexY;
    private int examplesY;
    private int exampleCols;
    private final LayerWidgets.Hsv hsv = new LayerWidgets.Hsv();
    private EditBox hexBox;
    private boolean hexRefreshing;
    private boolean unsaved;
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
        hsv.load(MenuSkin.accentSwatch(), this);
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

    private int doneY() {
        return embedded ? MenuLayout.paneFooterY(embedY + embedH) : this.height - PAD * 2 - BUTTON_H;
    }

    private void layoutRows() {
        panelW = embedded ? MenuLayout.paneWidth(embedW) : MenuLayout.panelWidth(this.width);
        panelX = centerX() - panelW / 2;
        desc = this.font.split(Component.translatable("creativeretabbed.style.accent.desc"), panelW);
        int extra = Math.max(0, desc.size() - 1) * LINE_H;

        descY = embedded ? embedY + MenuLayout.HEADER_BOTTOM - 8 : MenuLayout.DESC_Y;
        chromeY = MenuLayout.ROW_1 - PAD + extra;
        padY = embedded ? embedY + MenuLayout.HEADER_BOTTOM + PAD + extra : chromeY + PAD;

        exampleCols = exampleColumns();
        int exampleRows = EXAMPLES.size() / exampleCols;
        int examplesH = GlassSkin.headerHeight() + exampleRows * (BUTTON_H + MenuLayout.GAP) - MenuLayout.GAP;
        int rows = MenuLayout.GAP + HUE_H + MenuLayout.GAP + BUTTON_H + PAD + examplesH + PAD;
        padH = Math.max(20, doneY() - padY - rows);
        hueY = padY + padH + MenuLayout.GAP;
        hexY = hueY + HUE_H + MenuLayout.GAP;
        examplesY = hexY + BUTTON_H + PAD;
    }

    private int exampleColumns() {
        int widest = 0;
        for (Example example : EXAMPLES) {
            widest = Math.max(widest, this.font.width(example.name()));
        }
        int count = EXAMPLES.size();
        return widest + EXAMPLE_PAD * 2 <= MenuLayout.split(panelW, count) ? count : count / 2;
    }

    // Widgets
    @Override
    protected void init() {
        layoutRows();
        addRenderableWidget(new LayerWidgets.SvPad(panelX + 1, padY, panelW - 2, padH, MIN_VALUE, hsv,
                this::colorChanged));
        addRenderableWidget(new LayerWidgets.HueStrip(panelX, hueY, panelW, HUE_H, hsv, this::colorChanged));
        addHexField(panelX, hexY, panelW - COPY_W - MenuLayout.GAP);
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.colors.copy"),
                        b -> this.minecraft.keyboardHandler.setClipboard(hexText()))
                .bounds(panelX + panelW - COPY_W, hexY, COPY_W, BUTTON_H).build());

        int resetY = embedded ? embedY + MenuLayout.PANE_INSET : MenuLayout.TITLE_Y - (BUTTON_H - 8) / 2;
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.style.accent.reset"),
                        b -> reset())
                .bounds(panelX + panelW - RESET_W, resetY, RESET_W, BUTTON_H).build());
        addRenderableWidget(GlassButton.of(Component.translatable("gui.done"), b -> onClose()).accent()
                .bounds(panelX, doneY(), panelW, BUTTON_H).build());
    }

    private void addHexField(int x, int y, int w) {
        hexBox = new EditBox(this.font, x, y, w, BUTTON_H, Component.translatable("creativeretabbed.style.accent"));
        hexBox.setMaxLength(7);
        hexBox.setResponder(text -> {
            if (hexRefreshing) {
                return;
            }
            String digits = text.startsWith("#") ? text.substring(1) : text;
            Integer parsed = digits.length() == 6 ? ColorUtil.parseHex(digits) : null;
            if (parsed != null) {
                hsv.load(parsed, this);
                colorChanged();
                save();
            }
        });
        addRenderableWidget(hexBox);
        refreshHex();
    }

    // Color changes
    private void colorChanged() {
        hsv.v = Math.max(MIN_VALUE, hsv.v);
        Config.setMenuAccentColorLive(hsv.argb());
        unsaved = true;
        refreshHex();
    }

    private void save() {
        if (unsaved) {
            unsaved = false;
            Config.saveMenuAccent();
        }
    }

    private String hexText() {
        return String.format(Locale.ROOT, "#%06X", MenuSkin.accentSwatch() & 0xFFFFFF);
    }

    private void refreshHex() {
        if (hexBox == null || hexBox.isFocused() || hexBox.getValue().equals(hexText())) {
            return;
        }
        hexRefreshing = true;
        hexBox.setValue(hexText());
        hexRefreshing = false;
    }

    private void reset() {
        unsaved = false;
        Config.resetMenuAccent();
        hsv.load(MenuSkin.accentSwatch(), this);
        refreshHex();
    }

    // Input
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        save();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // Closing
    @Override
    public void onClose() {
        save();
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
            GlassSkin.panel(g, panelX - PAD, chromeY, panelW + PAD * 2, this.height - PAD - chromeY);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        refreshHex();
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, centerX(),
                embedded ? embedY + MenuLayout.HEADER_TEXT : MenuLayout.TITLE_Y, GlassSkin.titleTextColor());
        for (int i = 0; i < desc.size(); i++) {
            g.drawCenteredString(this.font, desc.get(i), centerX(), descY + i * LINE_H, GlassSkin.bodyTextColor());
        }
        renderExamples(g);
    }

    private void renderExamples(GuiGraphics g) {
        GlassSkin.header(g, this.font, Component.translatable("creativeretabbed.style.accent.examples"),
                panelX, examplesY, panelW, 1f);
        int top = examplesY + GlassSkin.headerHeight();
        int cellW = MenuLayout.split(panelW, exampleCols);
        for (int i = 0; i < EXAMPLES.size(); i++) {
            Example example = EXAMPLES.get(i);
            int x = MenuLayout.splitX(panelX, panelW, exampleCols, i % exampleCols);
            int y = top + i / exampleCols * (BUTTON_H + MenuLayout.GAP);
            int color = MenuSkin.accentIn(example.section());
            GlassSkin.markedRow(g, x, y, cellW, BUTTON_H, color, 1f);
            String name = this.font.plainSubstrByWidth(example.name().getString(), cellW - EXAMPLE_PAD * 2);
            g.drawString(this.font, name, x + EXAMPLE_PAD, y + (BUTTON_H - 7) / 2, color, GlassSkin.shadow());
        }
    }
}
