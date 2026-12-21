package com.sockywocky.creativeretabbed.client;

import java.util.Locale;
import java.util.function.DoubleConsumer;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

public class ColorPickerScreen extends ColorEditorScreen {
    // Section identity
    private final ResourceLocation id;

    // Highlight state
    private boolean hasHighlight;
    private final Hsva highlightHsva;

    // Layout constants
    private static final int PICKER_MAX_W = 300;
    private static final int PICKER_INSET = 24;
    private static final int CONTRAST_PAD = 5;
    private static final int EMBED_PAD = 10;
    private static final int ROW_GAP = 6;
    private static final int SQUARE_H = 100;
    private static final int BAR_H = 16;
    private static final int CELL_SIZE = 5;

    // Layout state
    private int panelTop;
    private int contentX;
    private int contentW;
    private int controlW = PICKER_MAX_W;
    private int contrastY;
    private int contrastH;

    // Gradient textures
    private final GradientTexture svSquareTexture = new GradientTexture("sv_square");
    private final GradientTexture hueBarTexture = new GradientTexture("hue_bar");

    // Embedding
    private boolean embedded;
    private int embedX;
    private int embedY;
    private int embedW;
    private int embedH;
    private Runnable onEmbeddedDone;

    public void embedInto(int x, int y, int width, int height, Runnable onDone) {
        this.embedded = true;
        this.embedX = x;
        this.embedY = y;
        this.embedW = width;
        this.embedH = height;
        this.onEmbeddedDone = onDone;
    }

    public boolean isEmbedded() {
        return embedded;
    }

    public void releaseEmbedded() {
        svSquareTexture.release();
        hueBarTexture.release();
    }

    // Area bounds
    private int areaTop() {
        return embedded ? embedY : 0;
    }

    private int areaBottom() {
        return embedded ? embedY + embedH : this.height;
    }

    private int areaCenterX() {
        return embedded ? embedX + embedW / 2 : this.width / 2;
    }

    // Construction
    public ColorPickerScreen(ResourceLocation id) {
        super(Component.translatable("creativeretabbed.colors.pick"));
        this.id = id;
        Integer highlightOverride = Config.highlightColorFor(id);
        this.hasHighlight = highlightOverride != null;
        this.highlightHsva = Hsva.fromArgb(highlightOverride != null ? highlightOverride : 0xFF4A90D9);
    }

    // Widgets
    @Override
    protected void init() {
        contentW = embedded ? Math.max(120, embedW - EMBED_PAD * 2) : MenuLayout.panelWidth(this.width);
        contentX = embedded ? embedX + EMBED_PAD : MenuLayout.panelX(this.width);
        controlW = Math.max(120, Math.min(PICKER_MAX_W, contentW - PICKER_INSET * 2));
        int doneY = areaBottom() - MenuLayout.ROW_H - 4;
        this.panelTop = areaTop() + MenuLayout.ROW_1;
        this.contrastH = 0;

        int x = contentX + Math.max(0, (contentW - controlW) / 2);
        addRenderableWidget(new GlassToggle(x, panelTop,
                Component.translatable("creativeretabbed.colors.highlight.enabled"), hasHighlight,
                checked -> {
                    hasHighlight = checked;
                    rebuildWidgets();
                }));
        if (hasHighlight) {
            addColorControls(x, panelTop + 30, highlightHsva);
        }

        int helpW = MenuLayout.ROW_H;
        int pair = MenuLayout.split(contentW - helpW - MenuLayout.GAP, 2);
        ToolIconButton help = new ToolIconButton(contentX, doneY, helpW, ToolGlyph.HELP,
                Component.translatable("creativeretabbed.colors.simulatedUneditable"), b -> {});
        help.setTooltip(Tooltip.create(
                Component.translatable("creativeretabbed.colors.simulatedUneditable")));
        addRenderableWidget(help);
        addRenderableWidget(new GlassButton(contentX + helpW + MenuLayout.GAP, doneY, pair, MenuLayout.ROW_H,
                Component.translatable("creativeretabbed.colors.ok"), b -> confirm())
                .style(GlassButton.Style.ACCENT));
        addRenderableWidget(new GlassButton(contentX + contentW - pair, doneY, pair, MenuLayout.ROW_H,
                Component.translatable("creativeretabbed.colors.cancel"), b -> onClose()));
    }

    // Color controls
    private int addColorControls(int x, int y, Hsva target) {
        int width = controlW;

        int barY = y + SQUARE_H + ROW_GAP;
        int hexY = barY + BAR_H + ROW_GAP;
        contrastY = y;
        contrastH = hexY + 20 - y;

        EditBox hexBox = new EditBox(this.font, x, hexY, width - 50, 20, Component.empty());
        hexBox.setMaxLength(7);
        hexBox.setValue(hex6(target));

        boolean[] refreshing = {false};
        hexBox.setResponder(text -> {
            if (!refreshing[0]) {
                applyHex(text, target);
            }
        });
        Runnable refreshHexText = () -> {
            refreshing[0] = true;
            hexBox.setValue(hex6(target));
            refreshing[0] = false;
        };

        addRenderableWidget(new SvSquare(x, y, width, SQUARE_H, target, refreshHexText, svSquareTexture));
        addRenderableWidget(new HueBar(x, barY, width, BAR_H, target, refreshHexText, hueBarTexture));
        addRenderableWidget(hexBox);
        addRenderableWidget(new GlassButton(x + width - 44, hexY, 44, 20,
                Component.translatable("creativeretabbed.colors.copy"),
                b -> this.minecraft.keyboardHandler.setClipboard(hexBox.getValue())));

        return hexY + 20;
    }

    // Hex input
    private static String hex6(Hsva hsva) {
        return String.format(Locale.ROOT, "#%06X", ColorUtil.hsvToRgb(hsva.h, hsva.s, hsva.v));
    }

    private static void applyHex(String raw, Hsva target) {
        String s = raw.startsWith("#") ? raw.substring(1) : raw;
        Integer argb = s.length() == 6 ? ColorUtil.parseHex(s) : null;
        if (argb == null) {
            return;
        }
        float[] hsv = ColorUtil.rgbToHsv(argb);
        target.h = hsv[0];
        target.s = hsv[1];
        target.v = hsv[2];
    }

    // Saving
    private void confirm() {
        Config.batch(() -> {
            if (hasHighlight) {
                Config.setHighlightColor(id, highlightHsva.toArgb());
            } else {
                Config.clearHighlightColor(id);
            }
        });
        onClose();
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Component titleLine = this.title.copy().append(": ")
                .append(Component.translatable("creativeretabbed.colors.target.highlight"));
        g.drawString(this.font, titleLine, areaCenterX() - this.font.width(titleLine) / 2,
                areaTop() + MenuLayout.TITLE_Y, GlassSkin.titleTextColor(), GlassSkin.shadow());
    }

    // Background
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!embedded) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
        if (contrastH <= 0) {
            return;
        }
        GlassSkin.panel(g, contentX, contrastY - CONTRAST_PAD, contentW, contrastH + CONTRAST_PAD * 2);
    }

    // Drawing helpers
    private static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
        g.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
    }

    private static void drawMarker(GuiGraphics g, int cx, int cy) {
        outline(g, cx - 5, cy - 5, cx + 5, cy + 5, 0xFF000000);
        outline(g, cx - 4, cy - 4, cx + 4, cy + 4, 0xFFFFFFFF);
    }

    // Closing
    @Override
    public void onClose() {
        releaseEmbedded();
        if (embedded) {
            onEmbeddedDone.run();
            return;
        }
        ScreenNav.back();
    }

    @Override
    public void quickScreenshot(boolean textOnly) {}

    // Color holder
    private static final class Hsva {
        float h;
        float s;
        float v;
        float a = 1f;

        int toArgb() {
            return (Math.round(a * 255) << 24) | ColorUtil.hsvToRgb(h, s, v);
        }

        static Hsva fromArgb(int argb) {
            Hsva hsva = new Hsva();
            hsva.set(argb);
            return hsva;
        }

        void set(int argb) {
            float[] hsv = ColorUtil.rgbToHsv(argb);
            h = hsv[0];
            s = hsv[1];
            v = hsv[2];
            a = ((argb >>> 24) & 0xFF) / 255f;
        }
    }

    // Public style API
    public static boolean hasCopiedStyle() {
        return LayerDraft.hasClip();
    }

    public static boolean styleEditable(ResourceLocation id) {
        return !NativeRegistry.isHostWithoutOwnSection(id);
    }

    public static void copyStyleFrom(ResourceLocation id) {
        LayerDraft.copyFrom(id);
        Feedback.info(Component.translatable("creativeretabbed.banner.style.copied"));
    }

    public static void pasteStyleOnto(ResourceLocation id) {
        if (!LayerDraft.hasClip() || !styleEditable(id)) {
            return;
        }
        Config.batch(() -> LayerDraft.pasteOnto(id));
        Feedback.applied(Component.translatable("creativeretabbed.banner.style.pasted"));
    }

    // Slider widget
    private static class ChannelSlider extends AbstractSliderButton {
        private final Component label;
        private final DoubleConsumer onChange;

        ChannelSlider(int x, int y, int w, int h, Component label, double initial, DoubleConsumer onChange) {
            super(x, y, w, h, Component.empty(), initial);
            this.label = label;
            this.onChange = onChange;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(label.copy().append(": " + Math.round(this.value * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            onChange.accept(this.value);
        }
    }

    // Cell color source
    @FunctionalInterface
    private interface CellColor {
        int argb(float fracX, float fracY);
    }

    // Cached gradient texture
    private static final class GradientTexture {
        private final ResourceLocation id;
        private DynamicTexture texture;
        private float keyA = Float.NaN;
        private int keyCell = -1;

        GradientTexture(String name) {
            this.id = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "gradient_cache/" + name);
        }

        ResourceLocation ensure(int w, int h, float keyA, int cellSize, CellColor colorAt) {
            boolean sizeMatches = texture != null
                    && texture.getPixels() != null
                    && texture.getPixels().getWidth() == w
                    && texture.getPixels().getHeight() == h;
            if (sizeMatches && this.keyA == keyA && this.keyCell == cellSize) {
                return id;
            }
            NativeImage image = sizeMatches ? texture.getPixels() : new NativeImage(w, h, false);
            for (int cy = 0; cy < h; cy += cellSize) {
                int ch = Math.min(cellSize, h - cy);
                float fracY = (cy + ch / 2f) / h;
                for (int cx = 0; cx < w; cx += cellSize) {
                    int cw = Math.min(cellSize, w - cx);
                    float fracX = (cx + cw / 2f) / w;
                    int abgr = FastColor.ABGR32.fromArgb32(0xFF000000 | colorAt.argb(fracX, fracY));
                    for (int py = cy; py < cy + ch; py++) {
                        for (int px = cx; px < cx + cw; px++) {
                            image.setPixelRGBA(px, py, abgr);
                        }
                    }
                }
            }
            if (!sizeMatches) {
                if (texture != null) {
                    Minecraft.getInstance().getTextureManager().release(id);
                    texture.close();
                }
                texture = new DynamicTexture(image);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            } else {
                texture.upload();
            }
            this.keyA = keyA;
            this.keyCell = cellSize;
            return id;
        }

        void release() {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
                keyA = Float.NaN;
                keyCell = -1;
            }
        }
    }

    // Saturation and value square
    private static class SvSquare extends AbstractWidget {
        private final Hsva target;
        private final Runnable afterChange;
        private final GradientTexture gradient;

        SvSquare(int x, int y, int w, int h, Hsva target, Runnable afterChange, GradientTexture gradient) {
            super(x, y, w, h, Component.empty());
            this.target = target;
            this.afterChange = afterChange;
            this.gradient = gradient;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            update(mouseX, mouseY);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            update(mouseX, mouseY);
        }

        private void update(double mouseX, double mouseY) {
            target.s = Mth.clamp((float) ((mouseX - getX()) / getWidth()), 0f, 1f);
            target.v = Mth.clamp((float) (1 - (mouseY - getY()) / getHeight()), 0f, 1f);
            afterChange.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x0 = getX();
            int y0 = getY();
            int w = getWidth();
            int h = getHeight();
            ResourceLocation tex = gradient.ensure(w, h, target.h, CELL_SIZE,
                    (fracX, fracY) -> ColorUtil.hsvToRgb(target.h, fracX, 1f - fracY));
            g.blit(tex, x0, y0, 0.0F, 0.0F, w, h, w, h);

            int mx = x0 + Math.round(target.s * w);
            int my = y0 + Math.round((1 - target.v) * h);
            drawMarker(g, mx, my);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}
    }

    // Hue bar
    private static class HueBar extends ChannelSlider {
        private final Hsva target;
        private final GradientTexture gradient;

        HueBar(int x, int y, int w, int h, Hsva target, Runnable afterChange, GradientTexture gradient) {
            super(x, y, w, h, Component.translatable("creativeretabbed.colors.hue"), target.h,
                    v -> {
                        target.h = (float) v;
                        afterChange.run();
                    });
            this.target = target;
            this.gradient = gradient;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x0 = getX();
            int y0 = getY();
            int w = getWidth();
            int h = getHeight();
            ResourceLocation tex = gradient.ensure(w, h, 0f, CELL_SIZE,
                    (fracX, fracY) -> ColorUtil.hsvToRgb(fracX, 1f, 1f));
            g.blit(tex, x0, y0, 0.0F, 0.0F, w, h, w, h);

            int mx = x0 + 4 + Math.round(target.h * (w - 8));
            drawMarker(g, mx, y0 + h / 2);
        }
    }
}
