package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.client.bannerstudio.ColorField;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileLook;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class BannerStudioFlyouts {

    // Constants
    static final String K = "creativeretabbed.bannerStudio.";
    private static final int PAD = 6;
    private static final int GAP = 4;
    private static final int ROW = 16;

    // Construction
    private BannerStudioFlyouts() {}

    // Base flyout
    abstract static class Flyout {
        // State
        int x;
        int y;
        int w;
        int h;
        final List<AbstractWidget> widgets = new ArrayList<>();
        private AbstractWidget dragging;
        private EditBox focused;

        // Layout
        void place(int anchorX, int anchorY, int screenW, int screenH) {
            x = Mth.clamp(anchorX, 4, Math.max(4, screenW - w - 4));
            y = Mth.clamp(anchorY, 4, Math.max(4, screenH - h - 4));
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        // Rendering
        void render(GuiGraphics g, Font font, int mx, int my, float pt) {
            GlassDropdown.begin(g);
            GlassDropdown.panel(g, x, y, w, h);
            for (AbstractWidget widget : widgets) {
                if (widget instanceof EditBox box) {
                    GlassSkin.textField(g, box.getX() - 4, box.getY() - 4, box.getWidth() + 8, ROW, box.isFocused());
                }
                widget.render(g, mx, my, pt);
            }
            GlassDropdown.end(g);
        }

        // Input
        boolean mouseClicked(double mx, double my, int button) {
            for (AbstractWidget widget : widgets) {
                if (widget.isMouseOver(mx, my) && widget.mouseClicked(mx, my, button)) {
                    dragging = widget;
                    focus(widget instanceof EditBox box ? box : null);
                    return true;
                }
            }
            focus(null);
            return contains(mx, my);
        }

        private void focus(EditBox box) {
            if (focused != null && focused != box) {
                focused.setFocused(false);
            }
            focused = box;
            if (box != null) {
                box.setFocused(true);
            }
        }

        boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
            return dragging != null && dragging.mouseDragged(mx, my, button, dx, dy);
        }

        boolean mouseReleased(double mx, double my, int button) {
            AbstractWidget d = dragging;
            dragging = null;
            return d != null && d.mouseReleased(mx, my, button);
        }

        boolean keyPressed(int key, int scan, int mods) {
            if (focused == null) {
                return false;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                submit(focused);
                return true;
            }
            return focused.keyPressed(key, scan, mods);
        }

        boolean charTyped(char c, int mods) {
            return focused != null && focused.charTyped(c, mods);
        }

        void focusFirstField() {
            for (AbstractWidget widget : widgets) {
                if (widget instanceof EditBox box) {
                    focus(box);
                    return;
                }
            }
        }

        // Hooks
        void submit(EditBox box) {}

        boolean wantsClose() {
            return false;
        }

        // Field and slider builders
        static EditBox field(Font font, int x, int y, int w, String value, int max) {
            EditBox box = new EditBox(font, x + 4, y + 4, w - 8, ROW - 8, Component.empty());
            box.setBordered(false);
            box.setMaxLength(max);
            box.setValue(value);
            return box;
        }

        static LayerWidgets.ValueSlider slider(int x, int y, int w, double min, double max, DoubleSupplier get,
                DoubleConsumer set, DoubleUnaryOperator snap, DoubleFunction<Component> message) {
            return new LayerWidgets.ValueSlider(x, y, w, ROW, min, max, get, set, snap, message);
        }
    }

    // Point color host
    interface PointHost {
        int pointColor();

        void setPointColor(int argb);

        float pointSpread();

        void setPointSpread(float value);

        void deletePoint();
    }

    // Color picker flyout
    static class ColorFlyout extends Flyout {
        static final int INNER = 92;
        // State
        private final IntConsumer set;
        private final LayerWidgets.Hsv hsv = new LayerWidgets.Hsv();
        private final EditBox hex;
        boolean closing;
        final int nextY;

        // Construction
        ColorFlyout(Font font, IntSupplier get, IntConsumer set, int extraRows, boolean narrowHex, int anchorX,
                int anchorY, int screenW, int screenH) {
            this.set = set;
            w = INNER + PAD * 2;
            h = PAD * 2 + 60 + GAP + 12 + GAP + ROW + extraRows * (ROW + GAP);
            place(anchorX, anchorY, screenW, screenH);
            hsv.load(get.getAsInt(), this);
            int cx = x + PAD;
            int cy = y + PAD;
            widgets.add(new LayerWidgets.SvPad(cx, cy, INNER, 60, hsv, this::pushHsv));
            cy += 60 + GAP;
            widgets.add(new LayerWidgets.HueStrip(cx, cy, INNER, 12, hsv, this::pushHsv));
            cy += 12 + GAP;
            hex = field(font, cx, cy, narrowHex ? INNER - ROW - GAP : INNER, hexOf(get.getAsInt()), 7);
            hex.setResponder(this::typedHex);
            widgets.add(hex);
            nextY = cy;
        }

        // Input handlers
        private void pushHsv() {
            int argb = hsv.argb() | 0xFF000000;
            set.accept(argb);
            String text = hexOf(argb);
            if (!hex.getValue().equalsIgnoreCase(text)) {
                hex.setResponder(s -> {});
                hex.setValue(text);
                hex.setResponder(this::typedHex);
            }
        }

        private void typedHex(String value) {
            Integer argb = parseHex(value);
            if (argb != null) {
                set.accept(argb);
                hsv.load(argb, this);
            }
        }

        @Override
        boolean wantsClose() {
            return closing;
        }

        // Hex conversion
        static String hexOf(int argb) {
            return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
        }

        static Integer parseHex(String value) {
            String s = value.trim();
            if (s.startsWith("#")) {
                s = s.substring(1);
            }
            return s.length() == 6 ? ColorUtil.parseHex(s) : null;
        }
    }

    // Point color flyout with delete and spread
    static final class PointFlyout extends ColorFlyout {
        // Construction
        PointFlyout(Font font, PointHost host, int anchorX, int anchorY, int screenW, int screenH) {
            super(font, host::pointColor, host::setPointColor, 1, true, anchorX, anchorY, screenW, screenH);
            int cx = x + PAD;
            widgets.add(new ToolIconButton(cx + INNER - ROW, nextY, ROW, ToolGlyph.TRASH,
                    Component.translatable(K + "point.delete"), b -> {
                        closing = true;
                        host.deletePoint();
                    }));
            widgets.add(slider(cx, nextY + ROW + GAP, INNER, 0.05, 2.0, host::pointSpread,
                    v -> host.setPointSpread((float) v), v -> Math.round(v * 100) / 100.0,
                    v -> Component.translatable(K + "spread", String.format(Locale.ROOT, "%.2f", v))));
        }
    }

    // Tile look host callbacks
    interface LookHost {
        TileLook look();

        void setLook(TileLook look);

        void reopenLook();

        void editLookColor(IntSupplier get, IntConsumer set);
    }

    // Tile look flyout with two columns
    static final class LookFlyout extends Flyout {

        // Constants
        private static final int COL = 136;

        // State
        private final List<Swatch> swatches = new ArrayList<>();

        // Swatch record
        private record Swatch(AbstractWidget widget, IntSupplier color) {}

        // Construction
        LookFlyout(LookHost host, int anchorX, int anchorY, int screenW, int screenH) {
            TileLook l = host.look();
            List<AbstractWidget> left = new ArrayList<>();
            List<AbstractWidget> right = new ArrayList<>();
            left.add(cycle(Component.translatable(K + "look.fill", Component.translatable(
                    l.fill() == TileLook.Fill.FLAT ? K + "look.fill.flat" : K + "look.fill.twoTone")), () -> {
                        host.setLook(host.look().withFill(host.look().fill() == TileLook.Fill.FLAT
                                ? TileLook.Fill.TWO_TONE : TileLook.Fill.FLAT));
                        host.reopenLook();
                    }, null));
            if (l.fill() == TileLook.Fill.TWO_TONE) {
                left.add(cycle(Component.translatable(K + "look.pattern",
                        Component.translatable(K + "look.pattern." + l.pattern().name().toLowerCase(Locale.ROOT))),
                        () -> {
                            stepPattern(host, 1);
                            host.reopenLook();
                        }, () -> {
                            stepPattern(host, -1);
                            host.reopenLook();
                        }));
                left.add(slider(0, 0, COL, 0, 1, () -> host.look().shade(),
                        v -> host.setLook(host.look().withShade((float) v)), v -> Math.round(v * 100) / 100.0,
                        v -> Component.translatable(K + "look.shade", Math.round(v * 100))));
                left.add(slider(0, 0, COL, -90, 90, () -> host.look().shadeHue(),
                        v -> host.setLook(host.look().withShadeHue((float) v)), Math::rint,
                        v -> Component.translatable(K + "look.shadeHue", Math.round(v))));
            }
            left.add(cycle(Component.translatable(K + "look.box", onOff(l.box())), () -> {
                host.setLook(host.look().withBox(!host.look().box()));
                host.reopenLook();
            }, null));
            if (l.box()) {
                left.add(slider(0, 0, COL, 0, 1, () -> host.look().boxOpacity(),
                        v -> host.setLook(host.look().withBoxOpacity((float) v)), v -> Math.round(v * 100) / 100.0,
                        v -> Component.translatable(K + "look.boxOpacity", Math.round(v * 100))));
                left.add(colorButton(Component.translatable(K + "look.boxColor"), host,
                        () -> host.look().boxColor(), c -> host.setLook(host.look().withBoxColor(c))));
            }
            right.add(cycle(Component.translatable(K + "look.text", mode(l.textMode())), () -> {
                host.setLook(host.look().withTextMode(flip(host.look().textMode())));
                host.reopenLook();
            }, null));
            if (l.textMode() == TileLook.TextMode.FOLLOW) {
                right.add(slider(0, 0, COL, 0, 3, () -> host.look().textTint(),
                        v -> host.setLook(host.look().withTextTint((float) v)), v -> Math.round(v * 100) / 100.0,
                        v -> Component.translatable(K + "look.tint", Math.round(v * 100))));
                right.add(slider(0, 0, COL, 0, 1, () -> host.look().textBrightness(),
                        v -> host.setLook(host.look().withTextBrightness((float) v)),
                        v -> Math.round(v * 100) / 100.0,
                        v -> Component.translatable(K + "look.brightness", Math.round(v * 100))));
            } else {
                right.add(colorButton(Component.translatable(K + "look.textColor"), host,
                        () -> host.look().textColor(), c -> host.setLook(host.look().withTextColor(c))));
            }
            right.add(cycle(Component.translatable(K + "look.lower", onOff(l.lowerText())), () -> {
                host.setLook(host.look().withLowerText(!host.look().lowerText()));
                host.reopenLook();
            }, null));
            if (l.lowerText()) {
                right.add(cycle(Component.translatable(K + "look.lowerMode", mode(l.lowerMode())), () -> {
                    host.setLook(host.look().withLowerMode(flip(host.look().lowerMode())));
                    host.reopenLook();
                }, null));
                if (l.lowerMode() == TileLook.TextMode.FOLLOW) {
                    right.add(slider(0, 0, COL, 0, 3, () -> host.look().lowerTint(),
                            v -> host.setLook(host.look().withLowerTint((float) v)), v -> Math.round(v * 100) / 100.0,
                            v -> Component.translatable(K + "look.tint", Math.round(v * 100))));
                    right.add(slider(0, 0, COL, 0, 1, () -> host.look().lowerBrightness(),
                            v -> host.setLook(host.look().withLowerBrightness((float) v)),
                            v -> Math.round(v * 100) / 100.0,
                            v -> Component.translatable(K + "look.brightness", Math.round(v * 100))));
                } else {
                    right.add(colorButton(Component.translatable(K + "look.lowerColor"), host,
                            () -> host.look().lowerColor(), c -> host.setLook(host.look().withLowerColor(c))));
                }
            }
            right.add(cycle(Component.translatable(K + "look.shadow", onOff(l.shadow())), () -> {
                host.setLook(host.look().withShadow(!host.look().shadow()));
                host.reopenLook();
            }, null));
            int rows = Math.max(left.size(), right.size());
            w = PAD * 3 + COL * 2;
            h = PAD * 2 + rows * ROW + (rows - 1) * GAP;
            place(anchorX, anchorY, screenW, screenH);
            stack(left, x + PAD);
            stack(right, x + PAD * 2 + COL);
        }

        // Layout
        private void stack(List<AbstractWidget> column, int cx) {
            int cy = y + PAD;
            for (AbstractWidget widget : column) {
                widget.setX(cx);
                widget.setY(cy);
                widget.setWidth(COL);
                widget.setHeight(ROW);
                widgets.add(widget);
                cy += ROW + GAP;
            }
        }

        // Helpers
        private static void stepPattern(LookHost host, int step) {
            TileLook.Pattern[] all = TileLook.Pattern.values();
            host.setLook(host.look().withPattern(
                    all[Math.floorMod(host.look().pattern().ordinal() + step, all.length)]));
        }

        private static TileLook.TextMode flip(TileLook.TextMode mode) {
            return mode == TileLook.TextMode.FOLLOW ? TileLook.TextMode.FIXED : TileLook.TextMode.FOLLOW;
        }

        private static Component mode(TileLook.TextMode mode) {
            return Component.translatable(mode == TileLook.TextMode.FOLLOW ? K + "look.follow" : K + "look.fixed");
        }

        private static Component onOff(boolean on) {
            return on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        }

        private static AbstractWidget cycle(Component label, Runnable forward, Runnable back) {
            return new CycleActionButton(0, 0, COL, ROW, label, forward, back == null ? forward : back);
        }

        // Widget builders
        private AbstractWidget colorButton(Component label, LookHost host, IntSupplier get, IntConsumer set) {
            AbstractWidget b = GlassButton.of(label, btn -> host.editLookColor(get, set)).size(COL, ROW).build();
            swatches.add(new Swatch(b, get));
            return b;
        }

        // Rendering
        @Override
        void render(GuiGraphics g, Font font, int mx, int my, float pt) {
            super.render(g, font, mx, my, pt);
            GlassDropdown.begin(g);
            for (Swatch s : swatches) {
                int sx = s.widget().getX() + s.widget().getWidth() - ROW + 3;
                int sy = s.widget().getY() + 3;
                g.fill(sx - 1, sy - 1, sx + ROW - 5, sy + ROW - 5, 0xFF000000);
                g.fill(sx, sy, sx + ROW - 6, sy + ROW - 6, s.color().getAsInt() | 0xFF000000);
            }
            GlassDropdown.end(g);
        }
    }

    // Color adjust host callbacks
    interface AdjustHost {
        float hue();

        float saturation();

        float brightness();

        float contrast();

        float smoothness();

        void setAdjust(float hue, float saturation, float brightness, float contrast);

        void setSmoothness(float value);

        ColorField.Blend blend();

        void setBlend(ColorField.Blend blend);
    }

    // Hue saturation brightness flyout
    static final class AdjustFlyout extends Flyout {
        private static final int INNER = 140;

        // State
        private CycleActionButton blendButton;
        private AdjustHost host;

        // Rendering
        @Override
        void render(GuiGraphics g, Font font, int mx, int my, float pt) {
            blendButton.setMessage(blendLabel(host.blend()));
            super.render(g, font, mx, my, pt);
        }

        // Construction
        AdjustFlyout(AdjustHost host, int anchorX, int anchorY, int screenW, int screenH) {
            w = INNER + PAD * 2;
            h = PAD * 2 + ROW * 6 + GAP * 5;
            place(anchorX, anchorY, screenW, screenH);
            int cx = x + PAD;
            int cy = y + PAD;
            Runnable flip = () -> host.setBlend(
                    host.blend() == ColorField.Blend.HUE ? ColorField.Blend.OKLAB : ColorField.Blend.HUE);
            blendButton = new CycleActionButton(cx, cy, INNER, ROW, blendLabel(host.blend()), flip, flip);
            this.host = host;
            widgets.add(blendButton);
            cy += ROW + GAP;
            widgets.add(slider(cx, cy, INNER, -180, 180, host::hue,
                    v -> host.setAdjust((float) v, host.saturation(), host.brightness(), host.contrast()),
                    Math::rint, v -> Component.translatable(K + "hue", Math.round(v))));
            cy += ROW + GAP;
            widgets.add(slider(cx, cy, INNER, 0, 2, host::saturation,
                    v -> host.setAdjust(host.hue(), (float) v, host.brightness(), host.contrast()),
                    v -> Math.round(v * 100) / 100.0,
                    v -> Component.translatable(K + "saturation", Math.round(v * 100))));
            cy += ROW + GAP;
            widgets.add(slider(cx, cy, INNER, -0.5, 0.5, host::brightness,
                    v -> host.setAdjust(host.hue(), host.saturation(), (float) v, host.contrast()),
                    v -> Math.round(v * 100) / 100.0,
                    v -> Component.translatable(K + "brightness", String.format(Locale.ROOT, "%+.2f", v))));
            cy += ROW + GAP;
            widgets.add(slider(cx, cy, INNER, 0.5, 1.5, host::contrast,
                    v -> host.setAdjust(host.hue(), host.saturation(), host.brightness(), (float) v),
                    v -> Math.round(v * 100) / 100.0,
                    v -> Component.translatable(K + "contrast", String.format(Locale.ROOT, "%.2f", v))));
            cy += ROW + GAP;
            widgets.add(slider(cx, cy, INNER, 1, 6, host::smoothness, v -> host.setSmoothness((float) v),
                    v -> Math.round(v * 10) / 10.0,
                    v -> Component.translatable(K + "smoothness", String.format(Locale.ROOT, "%.1f", v))));
        }
    }

    // Helpers
    static Component blendLabel(ColorField.Blend blend) {
        return Component.translatable(K + "blend",
                Component.translatable(blend == ColorField.Blend.HUE ? K + "blend.hue" : K + "blend.oklab"));
    }

    // Single text field flyout
    static final class TextFlyout extends Flyout {
        private static final int INNER = 140;

        // State
        private final Predicate<String> onSubmit;
        private boolean done;

        // Construction
        TextFlyout(Font font, String initial, int maxLength, Predicate<String> onSubmit, int anchorX, int anchorY,
                int screenW, int screenH) {
            this.onSubmit = onSubmit;
            w = INNER + PAD * 2;
            h = PAD * 2 + ROW;
            place(anchorX, anchorY, screenW, screenH);
            EditBox box = field(font, x + PAD, y + PAD, INNER, initial, maxLength);
            widgets.add(box);
            focusFirstField();
            box.moveCursorToEnd(false);
            box.setHighlightPos(0);
        }

        // Input
        @Override
        void submit(EditBox box) {
            done = onSubmit.test(box.getValue());
        }

        @Override
        boolean wantsClose() {
            return done;
        }
    }
}
