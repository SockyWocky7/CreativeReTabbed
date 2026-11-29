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

    static GradientSpec flat(GradientSpec spec) {
        return new GradientSpec(spec.stops(), GradientSpec.Shape.LINEAR, 0f, 0.5f, 1f, 0.5f, spec.pattern(),
                spec.tones(), false, spec.blend());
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
    static final PickerTexture TOUR_SV = new PickerTexture("tour_sv");
    static final PickerTexture TOUR_HUE = new PickerTexture("tour_hue");

    static void releaseTextures() {
        SV_TEXTURE.release();
        HUE_TEXTURE.release();
        TOUR_SV.release();
        TOUR_HUE.release();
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
            ResourceLocation tex = (TourMirror.active() ? TOUR_SV : SV_TEXTURE).ensure(w, h, hsv.h, Config.gradientCellSize(), false);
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
            ResourceLocation tex = (TourMirror.active() ? TOUR_HUE : HUE_TEXTURE).ensure(iw, ih, 0f, Config.gradientCellSize(), true);
            g.blit(tex, x + 2, y + 2, 0f, 0f, iw, ih, iw, ih);
            int kx = x + (int) Math.round(hsv.h * (w - HANDLE_W));
            g.blitSprite(hot ? SLIDER_HANDLE_HIGHLIGHTED : SLIDER_HANDLE, kx, y - 2, HANDLE_W, h + 4);
        }
    }

    // Gradient stop ramp
    static final class Ramp extends Base {
        // Constants
        private static final int MARK_W = 6;
        private static final long PULSE_MS = 450;

        // State
        private final int barH;
        private final Supplier<LayerDraft.Gradient> gradient;
        private final Runnable changed;
        private LayerDraft.Stop dragging;
        private boolean removing;
        private LayerDraft.Stop pulsing;
        private long pulseStart;

        Ramp(int x, int y, int w, int barH, int markH, Supplier<LayerDraft.Gradient> gradient, Runnable changed,
                Component tip) {
            super(x, y, w, barH + markH, tip);
            this.barH = barH;
            this.gradient = gradient;
            this.changed = changed;
        }

        // Stop lookup
        private float posAt(double mx) {
            return Mth.clamp((float) ((mx - getX()) / Math.max(1, getWidth())), 0f, 1f);
        }

        private LayerDraft.Stop markerAt(double mx, double my, boolean anyRow) {
            LayerDraft.Stop hit = null;
            double best = MARK_W;
            for (LayerDraft.Stop s : gradient.get().stops) {
                double d = Math.abs(getX() + s.pos * getWidth() - mx);
                if ((anyRow || my >= getY() + barH - 1) && d <= best) {
                    best = d;
                    hit = s;
                }
            }
            return hit;
        }

        // Input
        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 1 && this.active && this.visible && isMouseOver(mx, my)) {
                LayerDraft.Stop hit = markerAt(mx, my, true);
                if (hit == null) {
                    return false;
                }
                LayerDraft.Gradient g = gradient.get();
                if (g.stops.size() > 2) {
                    g.remove(hit);
                    changed.run();
                } else {
                    pulsing = hit;
                    pulseStart = Util.getMillis();
                }
                return true;
            }
            return super.mouseClicked(mx, my, button);
        }

        @Override
        public void onClick(double mx, double my) {
            LayerDraft.Gradient g = gradient.get();
            LayerDraft.Stop hit = markerAt(mx, my, false);
            if (hit == null) {
                if (g.stops.size() < GradientSpec.MAX_STOPS) {
                    g.addAt(posAt(mx));
                    hit = g.selected;
                } else {
                    float p = posAt(mx);
                    for (LayerDraft.Stop s : g.stops) {
                        if (hit == null || Math.abs(s.pos - p) < Math.abs(hit.pos - p)) {
                            hit = s;
                        }
                    }
                }
            }
            g.selected = hit;
            dragging = hit;
            removing = false;
            changed.run();
        }

        @Override
        protected void onDrag(double mx, double my, double dx, double dy) {
            if (dragging == null) {
                return;
            }
            float before = dragging.pos;
            dragging.pos = posAt(mx);
            if (dragging.pos != before) {
                Sfx.slide(dragging.pos);
            }
            removing = gradient.get().stops.size() > 2 && my > getY() + getHeight() + 12;
            changed.run();
        }

        @Override
        public void onRelease(double mx, double my) {
            if (dragging != null && removing) {
                gradient.get().remove(dragging);
            }
            dragging = null;
            removing = false;
            changed.run();
        }

        // Rendering
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            LayerDraft.Gradient grad = gradient.get();
            int x = getX();
            int y = getY();
            int w = getWidth();
            ResourceLocation tex = GradientTextures.fill(flat(grad.spec()), w, barH, 1);
            g.blit(tex, x, y, 0f, 0f, w, barH, w, barH);
            frame(g, x, y, w, barH);
            int markTop = y + barH + 1;
            int markBottom = y + getHeight();
            float pulse = 0f;
            if (pulsing != null) {
                float t = (Util.getMillis() - pulseStart) / (float) PULSE_MS;
                if (t >= 1f || !grad.stops.contains(pulsing)) {
                    pulsing = null;
                } else {
                    pulse = Mth.sin(t * Mth.PI);
                }
            }
            for (LayerDraft.Stop s : grad.stops) {
                int cx = x + Math.round(s.pos * w);
                int left = cx - MARK_W / 2;
                boolean sel = s == grad.selected;
                boolean faded = s == dragging && removing;
                g.fill(left - 1, markTop - 1, left + MARK_W + 1, markBottom + 1, faded ? 0x40000000 : 0xFF000000);
                g.fill(left, markTop, left + MARK_W, markBottom, faded ? (s.argb & 0x00FFFFFF) | 0x40000000 : s.argb | 0xFF000000);
                if (sel) {
                    outline(g, left - 1, markTop - 1, left + MARK_W + 1, markBottom + 1, 0xFFFFFFFF);
                }
                if (s == pulsing && pulse > 0f) {
                    int a = Math.round(pulse * 0xE0);
                    g.fill(left, markTop, left + MARK_W, markBottom, (Math.round(pulse * 0x90) << 24) | 0xFF2020);
                    outline(g, left - 2, markTop - 2, left + MARK_W + 2, markBottom + 2, (a << 24) | 0xFF3030);
                    g.fill(cx, y - 1, cx + 1, y + barH + 1, (a << 24) | 0xFF3030);
                }
            }
        }
    }

    // Pattern tile picker
    static final class Tiles extends Base {
        private final List<GradientSpec.Pattern> patterns;
        private final List<Component> names;
        private final int perRow;
        private final int tileH;
        private final int labelH;
        private final Supplier<GradientSpec> spec;
        private final Consumer<GradientSpec.Pattern> onPick;

        Tiles(int x, int y, int w, int tileH, int labelH, int perRow, List<GradientSpec.Pattern> patterns,
                List<Component> names, Supplier<GradientSpec> spec, Consumer<GradientSpec.Pattern> onPick) {
            super(x, y, w, rows(patterns.size(), perRow) * (tileH + labelH + 4) - 4, null);
            this.patterns = patterns;
            this.names = names;
            this.perRow = perRow;
            this.tileH = tileH;
            this.labelH = labelH;
            this.spec = spec;
            this.onPick = onPick;
        }

        // Layout helpers
        static int rows(int n, int perRow) {
            return (n + perRow - 1) / perRow;
        }

        private int tileW() {
            return (getWidth() - (perRow - 1) * 4) / perRow;
        }

        private int indexAt(double mx, double my) {
            int tw = tileW();
            for (int i = 0; i < patterns.size(); i++) {
                int tx = getX() + (i % perRow) * (tw + 4);
                int ty = getY() + (i / perRow) * (tileH + labelH + 4);
                if (mx >= tx && mx < tx + tw && my >= ty && my < ty + tileH + labelH) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public void onClick(double mx, double my) {
            int i = indexAt(mx, my);
            if (i >= 0) {
                UiSound.click();
                onPick.accept(patterns.get(i));
            }
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            GradientSpec base = spec.get();
            int tw = tileW();
            int hover = isHovered() ? indexAt(mouseX, mouseY) : -1;
            for (int i = 0; i < patterns.size(); i++) {
                int tx = getX() + (i % perRow) * (tw + 4);
                int ty = getY() + (i / perRow) * (tileH + labelH + 4);
                GradientSpec shown = base.withPattern(patterns.get(i)).withFine(false);
                ResourceLocation tex = GradientTextures.fill(shown, tw, tileH, 1);
                g.blit(tex, tx, ty, 0f, 0f, tw, tileH, tw, tileH);
                boolean on = base.pattern() == patterns.get(i);
                frame(g, tx, ty, tw, tileH);
                if (on) {
                    outline(g, tx - 2, ty - 2, tx + tw + 2, ty + tileH + 2, 0xFFFFFFFF);
                } else if (i == hover) {
                    outline(g, tx - 2, ty - 2, tx + tw + 2, ty + tileH + 2, 0x80FFFFFF);
                }
                label(g, names.get(i).getString(), tx, ty + tileH + 2, tw, labelH, TEXT, true);
            }
        }
    }

    // Swatch drawing callback
    interface Swatch {
        void draw(LayerDraft.Kind kind, GuiGraphics g, int x, int y, int w, int h);
    }

    static final class LayerMenu extends Base {
        // Constants
        private static final int ROW_H = 16;
        private static final int POPUP_W = 150;

        // State
        private final Component label;
        private final List<LayerDraft.Kind> kinds;
        private final Supplier<LayerDraft.Kind> selected;
        private final Function<LayerDraft.Kind, String> name;
        private final Function<LayerDraft.Kind, String> state;
        private final Predicate<LayerDraft.Kind> on;
        private final Swatch swatch;
        private final Consumer<LayerDraft.Kind> onPick;
        private boolean open;

        LayerMenu(int centerX, int y, Component label, List<LayerDraft.Kind> kinds, Supplier<LayerDraft.Kind> selected,
                Function<LayerDraft.Kind, String> name, Function<LayerDraft.Kind, String> state,
                Predicate<LayerDraft.Kind> on, Swatch swatch, Consumer<LayerDraft.Kind> onPick) {
            super(centerX - (font().width(label) + 22) / 2, y - 3, font().width(label) + 22, 14, null);
            this.label = label;
            this.kinds = kinds;
            this.selected = selected;
            this.name = name;
            this.state = state;
            this.on = on;
            this.swatch = swatch;
            this.onPick = onPick;
        }

        // Open and close
        boolean isOpen() {
            return open;
        }

        void close() {
            open = false;
        }

        // Input
        @Override
        public void onClick(double mx, double my) {
            UiSound.click();
            open = !open;
            if (open) {
                MenuTour.used(MenuTour.Spot.LAYER_MENU);
            }
        }

        // Popup geometry
        private int popupX() {
            Minecraft mc = Minecraft.getInstance();
            int screenW = mc.screen != null ? mc.screen.width : Integer.MAX_VALUE;
            return Mth.clamp(getX() + (getWidth() - POPUP_W) / 2, 2, Math.max(2, screenW - POPUP_W - 2));
        }

        private int popupY() {
            return getY() + getHeight() + 2;
        }

        private int rowAt(double mx, double my) {
            int px = popupX();
            int py = popupY() + 2;
            if (mx < px || mx >= px + POPUP_W || my < py) {
                return -1;
            }
            int i = (int) ((my - py) / ROW_H);
            return i < kinds.size() ? i : -1;
        }

        int[] popupRow(int i) {
            if (i < 0 || i >= kinds.size()) {
                return null;
            }
            return new int[] {popupX() + 1, popupY() + 2 + i * ROW_H, POPUP_W - 2, ROW_H};
        }

        boolean popupClicked(double mx, double my) {
            if (!open) {
                return false;
            }
            int i = rowAt(mx, my);
            open = false;
            if (i >= 0 && kinds.get(i) != selected.get()) {
                UiSound.click();
                onPick.accept(kinds.get(i));
            }
            return true;
        }

        // Rendering
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            GlassDropdown.box(g, font(), x, y, w, h, label, isHovered(), open);
            float pulse = MenuTour.hintPulse(MenuTour.Spot.LAYER_MENU);
            if (pulse > 0f) {
                GlassSkin.outline(g, x - 1, y - 1, w + 2, h + 2, GlassSkin.accentBright(Math.round(255 * pulse)));
            }
        }

        void renderPopup(GuiGraphics g, int mouseX, int mouseY) {
            if (!open) {
                return;
            }
            int px = popupX();
            int py = popupY();
            int ph = kinds.size() * ROW_H + 4;
            GlassDropdown.begin(g);
            GlassDropdown.panel(g, px, py, POPUP_W, ph);
            int hover = rowAt(mouseX, mouseY);
            Font font = font();
            for (int i = 0; i < kinds.size(); i++) {
                LayerDraft.Kind kind = kinds.get(i);
                int rx = px + 2;
                int ry = py + 2 + i * ROW_H;
                int rw = POPUP_W - 4;
                boolean sel = kind == selected.get();
                GlassDropdown.row(g, rx - 1, ry, rw + 2, ROW_H, i == hover);
                int sy = ry + (ROW_H - 8) / 2;
                swatch.draw(kind, g, rx + 4, sy, 18, 8);
                frame(g, rx + 4, sy, 18, 8);
                String st = state.apply(kind);
                int stW = font.width(st);
                int nameX = rx + 28;
                label(g, name.apply(kind), nameX, ry, Math.max(0, rx + rw - 6 - stW - 4 - nameX), ROW_H,
                        GlassDropdown.rowText(sel, true), false);
                g.drawString(font, st, rx + rw - 4 - stW, ry + (ROW_H - 8) / 2, on.test(kind) ? TEXT_DIM : 0xFF808080,
                        true);
            }
            GlassDropdown.end(g);
        }
    }

    // Callbacks for pad drawing and geometry
    interface Painter {
        void paint(GuiGraphics g, boolean hovered);
    }

    // Gradient direction geometry access
    interface Geometry {
        GradientSpec spec();

        void set(GradientSpec spec);

        float boxX();

        float boxY();

        float boxW();

        float boxH();
    }

    // Angle conversion
    static double pixelAngle(GradientSpec s, float boxW, float boxH) {
        double deg = Math.toDegrees(Math.atan2((s.by() - s.ay()) * boxH, (s.bx() - s.ax()) * boxW));
        return (deg % 360 + 360) % 360;
    }

    static float normalAngle(double pixelDegrees, float boxW, float boxH) {
        double th = Math.toRadians(pixelDegrees);
        return (float) Math.toDegrees(Math.atan2(Math.sin(th) / boxH, Math.cos(th) / boxW));
    }

    static final class DirectionPad extends Base {
        // Drag modes
        private enum Drag { NONE, START, END, LINE, DRAW }

        // Constants
        private static final int HANDLE = 5;
        private static final int[][] WING_STRAIGHT = {{1, 0}, {2, 0}, {3, 0}, {4, 0}};
        private static final int[][] WING_SHALLOW = {{1, 0}, {2, 1}, {3, 1}, {4, 2}};
        private static final int[][] WING_DIAGONAL = {{1, 1}, {2, 2}, {3, 3}};
        private static final double WING_STRAIGHT_MAX = Math.tan(Math.atan(0.5) / 2);
        private static final double WING_SHALLOW_MAX = Math.tan((Math.atan(0.5) + Math.PI / 4) / 2);

        // State
        private final int regionX;
        private final int regionY;
        private final int regionW;
        private final int regionH;
        private final Painter painter;
        private final Geometry geometry;
        private final boolean handles;
        private Drag drag = Drag.NONE;
        private float startAx;
        private float startAy;
        private float startBx;
        private float startBy;
        private float pressX;
        private float pressY;
        private double pressMx;
        private double pressMy;
        private boolean moved;

        DirectionPad(int x, int y, int w, int h, int regionX, int regionY, int regionW, int regionH, Painter painter,
                Geometry geometry, boolean handles, Component tip) {
            super(x, y, w, h, tip);
            this.regionX = regionX;
            this.regionY = regionY;
            this.regionW = regionW;
            this.regionH = regionH;
            this.painter = painter;
            this.geometry = geometry;
            this.handles = handles;
            this.active = handles;
        }

        // Coordinate mapping
        private int scale() {
            int margin = handles ? 16 : 8;
            return Math.max(1, Math.min((getWidth() - margin) / regionW, (getHeight() - margin) / regionH));
        }

        private float originX() {
            return getX() + (getWidth() - regionW * scale()) / 2f;
        }

        private float originY() {
            return getY() + (getHeight() - regionH * scale()) / 2f;
        }

        private float screenX(float nx) {
            return originX() + (geometry.boxX() + nx * geometry.boxW() - regionX) * scale();
        }

        private float screenY(float ny) {
            return originY() + (geometry.boxY() + ny * geometry.boxH() - regionY) * scale();
        }

        private float normX(double mx) {
            return (float) (((mx - originX()) / scale() + regionX - geometry.boxX()) / geometry.boxW());
        }

        private float normY(double my) {
            return (float) (((my - originY()) / scale() + regionY - geometry.boxY()) / geometry.boxH());
        }

        private float clampX(float nx) {
            return Mth.clamp(nx, normX(getX()), normX(getX() + getWidth()));
        }

        private float clampY(float ny) {
            return Mth.clamp(ny, normY(getY()), normY(getY() + getHeight()));
        }

        // Hit testing
        private Drag partAt(double mx, double my) {
            GradientSpec s = geometry.spec();
            float ax = screenX(s.ax());
            float ay = screenY(s.ay());
            float bx = screenX(s.bx());
            float by = screenY(s.by());
            if (Math.abs(mx - bx) <= HANDLE + 1 && Math.abs(my - by) <= HANDLE + 1) {
                return Drag.END;
            }
            if (Math.abs(mx - ax) <= HANDLE + 1 && Math.abs(my - ay) <= HANDLE + 1) {
                return Drag.START;
            }
            if (segmentDistance(mx, my, ax, ay, bx, by) <= 4) {
                return Drag.LINE;
            }
            return Drag.DRAW;
        }

        private static double segmentDistance(double px, double py, double ax, double ay, double bx, double by) {
            double dx = bx - ax;
            double dy = by - ay;
            double len2 = dx * dx + dy * dy;
            double t = len2 < 1e-6 ? 0 : Mth.clamp(((px - ax) * dx + (py - ay) * dy) / len2, 0, 1);
            return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
        }

        // Input
        @Override
        public void onClick(double mx, double my) {
            GradientSpec s = geometry.spec();
            drag = partAt(mx, my);
            startAx = s.ax();
            startAy = s.ay();
            startBx = s.bx();
            startBy = s.by();
            pressX = normX(mx);
            pressY = normY(my);
            pressMx = mx;
            pressMy = my;
            moved = false;
        }

        @Override
        protected void onDrag(double mx, double my, double dx, double dy) {
            if (!moved && Math.hypot(mx - pressMx, my - pressMy) < 2) {
                return;
            }
            moved = true;
            GradientSpec s = geometry.spec();
            float px = clampX(normX(mx));
            float py = clampY(normY(my));
            boolean snap = net.minecraft.client.gui.screens.Screen.hasShiftDown();
            switch (drag) {
                case START -> {
                    float[] p = snap ? snap45(s.bx(), s.by(), px, py) : new float[] {px, py};
                    geometry.set(s.withEnds(p[0], p[1], s.bx(), s.by()));
                }
                case END -> {
                    float[] p = snap ? snap45(s.ax(), s.ay(), px, py) : new float[] {px, py};
                    geometry.set(s.withEnds(s.ax(), s.ay(), p[0], p[1]));
                }
                case LINE -> {
                    float ddx = normX(mx) - pressX;
                    float ddy = normY(my) - pressY;
                    geometry.set(s.withEnds(clampX(startAx + ddx), clampY(startAy + ddy), clampX(startBx + ddx),
                            clampY(startBy + ddy)));
                }
                case DRAW -> {
                    float sx = clampX(pressX);
                    float sy = clampY(pressY);
                    float[] p = snap ? snap45(sx, sy, px, py) : new float[] {px, py};
                    geometry.set(s.withEnds(sx, sy, p[0], p[1]));
                }
                default -> { }
            }
        }

        @Override
        public void onRelease(double mx, double my) {
            drag = Drag.NONE;
        }

        // Angle snapping
        private float[] snap45(float fx, float fy, float px, float py) {
            double dx = (px - fx) * geometry.boxW();
            double dy = (py - fy) * geometry.boxH();
            double th = Math.round(Math.atan2(dy, dx) / (Math.PI / 4)) * (Math.PI / 4);
            double len = Math.hypot(dx, dy);
            return new float[] {(float) (fx + Math.cos(th) * len / geometry.boxW()),
                    (float) (fy + Math.sin(th) * len / geometry.boxH())};
        }

        // Rendering
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            int scale = scale();
            g.fill(x, y, x + w, y + h, 0xFF0C0C0C);
            frame(g, x, y, w, h);
            g.enableScissor(x, y, x + w, y + h);
            g.pose().pushPose();
            g.pose().translate(originX() - regionX * scale, originY() - regionY * scale, 0);
            g.pose().scale(scale, scale, 1f);
            TwoToneText.setPoseAwareScissor(true);
            try {
                painter.paint(g, isHovered());
            } finally {
                TwoToneText.setPoseAwareScissor(false);
            }
            g.pose().popPose();
            if (handles) {
                int bx0 = Math.round(screenX(0f));
                int by0 = Math.round(screenY(0f));
                int bx1 = Math.round(screenX(1f));
                int by1 = Math.round(screenY(1f));
                dashed(g, bx0 - 1, by0 - 1, bx1 - bx0 + 2, by1 - by0 + 2);
            }
            g.disableScissor();
            if (!handles) {
                return;
            }
            GradientSpec s = geometry.spec();
            int ax = Math.round(screenX(s.ax()));
            int ay = Math.round(screenY(s.ay()));
            int bx = Math.round(screenX(s.bx()));
            int by = Math.round(screenY(s.by()));
            Drag hot = drag != Drag.NONE ? drag : isHovered() ? partAt(mouseX, mouseY) : Drag.NONE;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.enableScissor(x, y, x + w, y + h);
            boolean lineHot = hot == Drag.LINE;
            arrow(g, ax, ay, bx, by, lineHot ? 0xFFFFFFA0 : TEXT);
            GradientPaint.Palette palette = GradientTextures.palette(s);
            handle(g, ax, ay, palette.at(0f), hot == Drag.START || lineHot);
            handle(g, bx, by, palette.at(1f), hot == Drag.END || lineHot);
            g.disableScissor();
            g.pose().popPose();
        }

        // Line and arrow drawing
        private static void dashed(GuiGraphics g, int x, int y, int w, int h) {
            int c = 0x90FFFFFF;
            for (int i = 0; i < w; i += 4) {
                g.fill(x + i, y, x + Math.min(w, i + 2), y + 1, c);
                g.fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, c);
            }
            for (int i = 0; i < h; i += 4) {
                int top = Math.max(y + 1, y + i);
                int bottom = Math.min(y + h - 1, y + Math.min(h, i + 2));
                if (bottom > top) {
                    g.fill(x, top, x + 1, bottom, c);
                    g.fill(x + w - 1, top, x + w, bottom, c);
                }
            }
        }

        private static void arrow(GuiGraphics g, int ax, int ay, int bx, int by, int color) {
            List<int[]> pixels = new ArrayList<>();
            line(pixels, ax, ay, bx, by);
            if (Math.max(Math.abs(bx - ax), Math.abs(by - ay)) >= 2 * HANDLE + 8) {
                for (int i = pixels.size() - 1; i >= 0; i--) {
                    int[] p = pixels.get(i);
                    if (Math.max(Math.abs(p[0] - bx), Math.abs(p[1] - by)) > HANDLE) {
                        double back = Math.atan2(by - ay, bx - ax) + Math.PI;
                        wing(pixels, p[0], p[1], back - Math.PI / 4);
                        wing(pixels, p[0], p[1], back + Math.PI / 4);
                        break;
                    }
                }
            }
            int shade = shade(color);
            for (int[] p : pixels) {
                g.fill(p[0] + 1, p[1] + 1, p[0] + 2, p[1] + 2, shade);
            }
            for (int[] p : pixels) {
                g.fill(p[0], p[1], p[0] + 1, p[1] + 1, color);
            }
        }

        private static void line(List<int[]> out, int x1, int y1, int x2, int y2) {
            int dx = Math.abs(x2 - x1);
            int dy = -Math.abs(y2 - y1);
            int sx = x1 < x2 ? 1 : -1;
            int sy = y1 < y2 ? 1 : -1;
            int err = dx + dy;
            while (true) {
                out.add(new int[] {x1, y1});
                if (x1 == x2 && y1 == y2) {
                    return;
                }
                int e2 = 2 * err;
                if (e2 >= dy) {
                    err += dy;
                    x1 += sx;
                }
                if (e2 <= dx) {
                    err += dx;
                    y1 += sy;
                }
            }
        }

        private static void wing(List<int[]> out, int tx, int ty, double angle) {
            double dx = Math.cos(angle);
            double dy = Math.sin(angle);
            boolean steep = Math.abs(dy) > Math.abs(dx);
            double ratio = steep ? Math.abs(dx) / Math.abs(dy) : Math.abs(dy) / Math.abs(dx);
            int[][] shape = ratio < WING_STRAIGHT_MAX ? WING_STRAIGHT : ratio < WING_SHALLOW_MAX ? WING_SHALLOW
                    : WING_DIAGONAL;
            int sx = dx < 0 ? -1 : 1;
            int sy = dy < 0 ? -1 : 1;
            for (int[] p : shape) {
                int u = steep ? p[1] : p[0];
                int v = steep ? p[0] : p[1];
                out.add(new int[] {tx + sx * u, ty + sy * v});
            }
        }

        // Endpoint handles
        private static void handle(GuiGraphics g, int cx, int cy, int argb, boolean hot) {
            g.fill(cx - HANDLE, cy - HANDLE, cx + HANDLE + 1, cy + HANDLE + 1, 0xFF000000);
            g.fill(cx - HANDLE + 1, cy - HANDLE + 1, cx + HANDLE, cy + HANDLE, hot ? 0xFFFFFFA0 : 0xFFFFFFFF);
            g.fill(cx - HANDLE + 2, cy - HANDLE + 2, cx + HANDLE - 1, cy + HANDLE - 1, argb | 0xFF000000);
        }
    }

    static final class Preview extends Base {
        // Hit lookup callback
        interface Hit {
            LayerDraft.Kind at(int bx, int by);
        }

        // Rectangle lookup callback
        interface Rects {
            int[] rect(LayerDraft.Kind kind);
        }

        // State
        private final int scale;
        private final Painter painter;
        private final Hit hit;
        private final Rects rects;
        private final Supplier<LayerDraft.Kind> selected;
        private final Consumer<LayerDraft.Kind> onPick;

        Preview(int x, int y, int w, int h, int scale, Painter painter, Hit hit, Rects rects,
                Supplier<LayerDraft.Kind> selected, Consumer<LayerDraft.Kind> onPick) {
            super(x, y, w * scale, h * scale, null);
            this.scale = scale;
            this.painter = painter;
            this.hit = hit;
            this.rects = rects;
            this.selected = selected;
            this.onPick = onPick;
        }

        // Hit testing
        private LayerDraft.Kind at(double mx, double my) {
            return hit.at((int) Math.floor((mx - getX()) / scale), (int) Math.floor((my - getY()) / scale));
        }

        LayerDraft.Kind hoveredKind(double mx, double my) {
            return isHovered() ? at(mx, my) : null;
        }

        // Input
        @Override
        public void onClick(double mx, double my) {
            LayerDraft.Kind kind = at(mx, my);
            if (kind != null && kind != selected.get()) {
                UiSound.click();
                onPick.accept(kind);
            }
        }

        // Rendering
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x - 2, y - 2, x + getWidth() + 2, y + getHeight() + 2, 0xD0202020);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1f);
            TwoToneText.setPoseAwareScissor(true);
            try {
                painter.paint(g, isHovered());
            } finally {
                TwoToneText.setPoseAwareScissor(false);
            }
            g.pose().popPose();
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            int[] sel = rects.rect(selected.get());
            if (sel != null) {
                DirectionPad.dashed(g, x + sel[0] * scale, y + sel[1] * scale, sel[2] * scale, sel[3] * scale);
            }
            LayerDraft.Kind hover = isHovered() ? at(mouseX, mouseY) : null;
            if (hover != null && hover != selected.get()) {
                int[] r = rects.rect(hover);
                if (r != null) {
                    outline(g, x + r[0] * scale, y + r[1] * scale, x + (r[0] + r[2]) * scale,
                            y + (r[1] + r[3]) * scale, 0xFFFFFFFF);
                }
            }
            g.pose().popPose();
        }
    }
}
