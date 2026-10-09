package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

final class LayerWidgets {
    // Construction
    private LayerWidgets() {}

    // Colors
    static final int TEXT = 0xFFFFFFFF;
    static final int TEXT_DIM = 0xFFA0A0A0;

    // Shared drawing helpers
    static Font font() {
        return Minecraft.getInstance().font;
    }

    static void label(GuiGraphics g, String text, int x, int y, int w, int h, int color, boolean center) {
        Font font = font();
        String shown = font.plainSubstrByWidth(text, Math.max(0, w));
        int tx = center ? x + (w - font.width(shown)) / 2 : x;
        g.drawString(font, shown, tx, y + (h - 8) / 2, color, GlassSkin.shadow());
    }

    static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
        g.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
    }

    static int shade(int color) {
        return (color & 0xFCFCFC) >> 2 | 0xFF000000;
    }

    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        outline(g, x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
    }

    abstract static class Base extends AbstractWidget {
        Base(int x, int y, int w, int h, Component tip) {
            super(x, y, w, h, Component.empty());
            if (tip != null) {
                setTooltip(Tooltip.create(tip));
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}

        @Override
        public void playDownSound(SoundManager manager) {}
    }

    // Numeric slider
    static final class ValueSlider extends AbstractSliderButton {
        private final double min;
        private final double max;
        private final DoubleSupplier get;
        private final DoubleConsumer set;
        private final DoubleUnaryOperator snap;
        private final DoubleFunction<Component> message;
        private final SliderGlide glide = new SliderGlide();
        private boolean held;
        private double lastTick = Double.NaN;

        ValueSlider(int x, int y, int w, int h, double min, double max, DoubleSupplier get, DoubleConsumer set,
                DoubleUnaryOperator snap, DoubleFunction<Component> message) {
            super(x, y, w, h, Component.empty(), 0);
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
            this.snap = snap;
            this.message = message;
            pull();
        }

        // Value mapping
        private double current() {
            double v = min + this.value * (max - min);
            if (snap != null) {
                v = snap.applyAsDouble(v);
            }
            return Mth.clamp(v, min, max);
        }

        private void pull() {
            this.value = glide.frame(Mth.clamp((get.getAsDouble() - min) / (max - min), 0, 1));
            setMessage(message.apply(Mth.clamp(get.getAsDouble(), min, max)));
        }

        // Input and rendering
        @Override
        public void onClick(double mouseX, double mouseY) {
            held = true;
            super.onClick(mouseX, mouseY);
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            held = false;
            glide.release();
            super.onRelease(mouseX, mouseY);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (held) {
                glide.hold(this.value);
            } else {
                pull();
            }
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }

        @Override
        protected void updateMessage() {
            setMessage(message.apply(current()));
        }

        @Override
        protected void applyValue() {
            double now = current();
            if (now != lastTick) {
                lastTick = now;
                Sfx.slide(this.value);
            }
            set.accept(now);
        }
    }

    // Slider sprites
    private static final ResourceLocation SLIDER = ResourceLocation.withDefaultNamespace("widget/slider");
    private static final ResourceLocation SLIDER_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/slider_highlighted");
    private static final ResourceLocation SLIDER_HANDLE = ResourceLocation.withDefaultNamespace("widget/slider_handle");
    private static final ResourceLocation SLIDER_HANDLE_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/slider_handle_highlighted");
    private static final int HANDLE_W = 6;

    // Slider position math
    static double sliderFraction(double mx, int x, int w) {
        return Mth.clamp((mx - x - HANDLE_W / 2.0) / Math.max(1, w - HANDLE_W), 0, 1);
    }

    static final class ArrowButton extends GlassButton {
        private static final String[] EAST = {
                "...#...",
                "....#..",
                ".....#.",
                "#######",
                ".....#.",
                "....#..",
                "...#..."};
        private static final String[] SOUTH_EAST = {
                "#......",
                ".#.....",
                "..#...#",
                "...#..#",
                "....#.#",
                ".....##",
                "..#####"};

        private final int octant;

        ArrowButton(int x, int y, int w, int h, int octant, OnPress onPress) {
            super(x, y, w, h, Component.empty(), onPress);
            this.octant = octant;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            boolean hovered = this.active && isHoveredOrFocused();
            int color = !this.active ? TEXT_DIM : hovered ? 0xFFFFFFA0 : TEXT;
            int shade = shade(color);
            int ox = getX() + (getWidth() - 7) / 2;
            int oy = getY() + (getHeight() - 7) / 2;
            paint(g, ox + 1, oy + 1, shade);
            paint(g, ox, oy, color);
        }

        // Pixel arrow painting
        private void paint(GuiGraphics g, int ox, int oy, int color) {
            String[] base = octant % 2 == 0 ? EAST : SOUTH_EAST;
            int turns = octant / 2;
            for (int y = 0; y < 7; y++) {
                for (int x = 0; x < 7; x++) {
                    if (base[y].charAt(x) != '#') {
                        continue;
                    }
                    int px = x;
                    int py = y;
                    for (int t = 0; t < turns; t++) {
                        int nx = 6 - py;
                        py = px;
                        px = nx;
                    }
                    g.fill(ox + px, oy + py, ox + px + 1, oy + py + 1, color);
                }
            }
        }
    }

    // Wrapped hint text
    static final class Hint extends Base {
        private final Supplier<Component> text;

        Hint(int x, int y, int w, int h, Supplier<Component> text) {
            super(x, y, w, h, null);
            this.text = text;
            this.active = false;
        }

        @Override
        public boolean isMouseOver(double mx, double my) {
            return false;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font font = font();
            var lines = font.split(text.get(), getWidth());
            int y = getY() + Math.max(0, (getHeight() - lines.size() * 10) / 2);
            for (var line : lines) {
                if (y + 9 > getY() + getHeight()) {
                    break;
                }
                g.drawString(font, line, getX() + (getWidth() - font.width(line)) / 2, y, TEXT, true);
                y += 10;
            }
        }
    }

    // Color picker state
    static final class Hsv {
        float h;
        float s;
        float v;
        float a = 1f;
        Object owner;

        void load(int argb, Object key) {
            float[] hsv = ColorUtil.rgbToHsv(argb);
            if (hsv[1] > 0.001f && hsv[2] > 0.001f) {
                h = hsv[0];
            } else if (key != owner) {
                h = hsv[0];
            }
            s = hsv[1];
            v = hsv[2];
            a = ((argb >>> 24) & 0xFF) / 255f;
            owner = key;
        }

        int argb() {
            return (Math.round(a * 255) << 24) | ColorUtil.hsvToRgb(h, s, v);
        }
    }

    static final class PickerTexture {
        private final ResourceLocation id;
        private DynamicTexture texture;
        private int w = -1;
        private int h = -1;
        private float key = Float.NaN;
        private int cell = -1;

        PickerTexture(String name) {
            this.id = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "layer_editor/" + name);
        }

        ResourceLocation ensure(int width, int height, float hue, int cellSize, boolean hueStrip) {
            if (texture != null && width == w && height == h && hue == key && cellSize == cell) {
                return id;
            }
            NativeImage image = new NativeImage(width, height, false);
            for (int cy = 0; cy < height; cy += cellSize) {
                int ch = Math.min(cellSize, height - cy);
                float fy = (cy + ch / 2f) / height;
                for (int cx = 0; cx < width; cx += cellSize) {
                    int cw = Math.min(cellSize, width - cx);
                    float fx = (cx + cw / 2f) / width;
                    int rgb = hueStrip ? ColorUtil.hsvToRgb(fx, 1f, 1f) : ColorUtil.hsvToRgb(hue, fx, 1f - fy);
                    int abgr = FastColor.ABGR32.fromArgb32(0xFF000000 | rgb);
                    for (int py = cy; py < cy + ch; py++) {
                        for (int px = cx; px < cx + cw; px++) {
                            image.setPixelRGBA(px, py, abgr);
                        }
                    }
                }
            }
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
            }
            texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            w = width;
            h = height;
            key = hue;
            cell = cellSize;
            return id;
        }

        void release() {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
                w = -1;
            }
        }
    }

    // Picker textures
    static final PickerTexture SV_TEXTURE = new PickerTexture("sv");
    static final PickerTexture HUE_TEXTURE = new PickerTexture("hue");

    static void releaseTextures() {
        SV_TEXTURE.release();
        HUE_TEXTURE.release();
    }

    // Saturation and value pad
    static final class SvPad extends Base {
        private final Hsv hsv;
        private final Runnable changed;

        private int lastStep = -1;

        SvPad(int x, int y, int w, int h, Hsv hsv, Runnable changed) {
            super(x, y, w, h, null);
            this.hsv = hsv;
            this.changed = changed;
        }

        private void update(double mx, double my) {
            hsv.s = Mth.clamp((float) ((mx - getX()) / getWidth()), 0f, 1f);
            hsv.v = Mth.clamp((float) (1 - (my - getY()) / getHeight()), 0f, 1f);
            int step = Math.round(hsv.s * 24f) * 25 + Math.round(hsv.v * 24f);
            if (step != lastStep) {
                lastStep = step;
                Sfx.slide(hsv.s);
            }
            changed.run();
        }

        @Override
        public void onClick(double mx, double my) {
            update(mx, my);
        }

        @Override
        protected void onDrag(double mx, double my, double dx, double dy) {
            update(mx, my);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            ResourceLocation tex = SV_TEXTURE.ensure(w, h, hsv.h, Config.gradientCellSize(), false);
            g.blit(tex, x, y, 0f, 0f, w, h, w, h);
            frame(g, x, y, w, h);
            int mx = x + Math.round(hsv.s * w);
            int my = y + Math.round((1 - hsv.v) * h);
            outline(g, mx - 5, my - 5, mx + 5, my + 5, 0xFF000000);
            outline(g, mx - 4, my - 4, mx + 4, my + 4, 0xFFFFFFFF);
        }
    }

    // Hue strip
    static final class HueStrip extends Base {
        private final Hsv hsv;
        private final Runnable changed;

        HueStrip(int x, int y, int w, int h, Hsv hsv, Runnable changed) {
            super(x, y, w, h, null);
            this.hsv = hsv;
            this.changed = changed;
        }

        private int lastStep = -1;

        private void update(double mx) {
            hsv.h = Math.min((float) sliderFraction(mx, getX(), getWidth()), 0.9999f);
            int step = Math.round(hsv.h * 72f);
            if (step != lastStep) {
                lastStep = step;
                Sfx.slide(hsv.h);
            }
            changed.run();
        }

        @Override
        public void onClick(double mx, double my) {
            update(mx);
        }

        @Override
        protected void onDrag(double mx, double my, double dx, double dy) {
            update(mx);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            boolean hot = isHovered() || isFocused();
            g.blitSprite(hot ? SLIDER_HIGHLIGHTED : SLIDER, x, y, w, h);
            int iw = w - 4;
            int ih = h - 4;
            ResourceLocation tex = HUE_TEXTURE.ensure(iw, ih, 0f, Config.gradientCellSize(), true);
            g.blit(tex, x + 2, y + 2, 0f, 0f, iw, ih, iw, ih);
            int kx = x + (int) Math.round(hsv.h * (w - HANDLE_W));
            g.blitSprite(hot ? SLIDER_HANDLE_HIGHLIGHTED : SLIDER_HANDLE, kx, y - 2, HANDLE_W, h + 4);
        }
    }

}
