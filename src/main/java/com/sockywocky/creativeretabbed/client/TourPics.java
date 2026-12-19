package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabOrder;

final class TourPics {

    // Constants
    static final int W = 76;
    static final int H = 46;

    private static final int UW = W * 2;
    private static final int STEP = 10;
    private static final int LOOP_FADE = 220;
    private static final int SCREEN = 0xFF1A1A1A;
    private static final int SCREEN_ALT = 0xFF1F1F1F;
    private static final int CHECK = 8;
    private static final double SNAP = 0.1;
    private static final float CURSOR_FULL_W = 206f;
    private static final int EDGE = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int[] SWATCHES = {0xFFA8643C, 0xFF3C78A8, 0xFF5A8A3C, 0xFF8460A8};

    private static final Map<MenuTour.Pic, Scene> SCENES = new EnumMap<>(MenuTour.Pic.class);
    private static final Map<Item, ItemStack> STACKS = new HashMap<>();

    // Draw state
    private static float scale = 0.5f;

    // Sample data
    record ListSample(ResourceLocation header, Component title, List<SectionCatalog.Entry> rows) {}

    // Construction
    private TourPics() {}

    // Drawing
    static void draw(GuiGraphics g, Font font, MenuTour.Pic pic, Object data, int x, int y, int w, int h,
            long elapsed) {
        Scene scene = scene(pic, data);
        checker(g, x, y, w, h, 1f);
        if (scene != null) {
            boolean anim = Config.ANIM_ENABLED.get();
            int t = anim ? (int) (elapsed % scene.period) : scene.still;
            int rw = realW(scene);
            int rh = realH(rw);
            double gs = guiScale();
            scale = snap(rw, rh, w, h, gs);
            float ox = x + (float) (Math.floor((w - rw * scale) / 2f * gs) / gs);
            float oy = y + (float) (Math.floor((h - rh * scale) / 2f * gs) / gs);

            int probe = TextProbe.mark();
            g.enableScissor(x, y, x + w, y + h);
            g.pose().pushPose();
            g.pose().translate(ox, oy, 0f);
            g.pose().scale(scale, scale, 1f);
            TourMirror.beginPoseScissor();
            try {
                scene.render(g, font, t);
            } finally {
                TourMirror.endPoseScissor();
            }
            g.pose().popPose();
            TextProbe.keepInside(probe, x, y, w, h);

            if (scene.realW > 0) {
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 600f);
                guiCursor(g, ox + scene.cx * scale, oy + scene.cy * scale, w, scene.pressed());
                g.pose().popPose();
            }

            // Fade at the loop edges
            int edge = Math.min(LOOP_FADE, scene.period / 4);
            float f = !anim || scene.still < 0 || !scene.fades ? 0f
                    : t < edge ? 1f - t / (float) edge
                    : t > scene.period - edge ? (t - (scene.period - edge)) / (float) edge : 0f;
            if (f > 0f) {
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 800f);
                checker(g, x, y, w, h, f);
                g.pose().popPose();
            }
            g.disableScissor();
        }

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 900f);
        GlassSkin.outline(g, x, y, w, h, EDGE);
        g.pose().popPose();
    }

    private static void checker(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int dark = MenuSkin.fade(SCREEN, alpha);
        int light = MenuSkin.fade(SCREEN_ALT, alpha);
        for (int row = 0; row * CHECK < h; row++) {
            for (int col = 0; col * CHECK < w; col++) {
                int cx = x + col * CHECK;
                int cy = y + row * CHECK;
                g.fill(cx, cy, Math.min(cx + CHECK, x + w), Math.min(cy + CHECK, y + h),
                        (row + col) % 2 == 0 ? dark : light);
            }
        }
    }

    static int[] fit(MenuTour.Pic pic, Object data, int wantW, int maxW, int maxH) {
        int rw = realW(scene(pic, data));
        int rh = realH(rw);
        double gs = guiScale();
        float want = Math.min(Math.min(wantW, maxW), maxH * (W / (float) H));
        double exact = want * gs / rw;
        long n = Math.round(exact);
        float f = n >= 1 && Math.abs(n - exact) <= exact * SNAP && rw * n / gs <= maxW && rh * n / gs <= maxH
                ? (float) (n / gs) : want / rw;
        return new int[] {Math.max(1, (int) Math.ceil(rw * f - 1e-3)),
                Math.max(1, (int) Math.min(maxH, Math.ceil(rh * f - 1e-3)))};
    }

    // Scale helpers
    private static float snap(int rw, int rh, int w, int h, double gs) {
        float f = Math.min(w / (float) rw, h / (float) rh);
        long n = Math.round(f * gs);
        float whole = (float) (n / gs);
        return n >= 1 && Math.abs(whole - f) * rw <= 1f && rw * whole <= w + 1e-3f && rh * whole <= h + 1e-3f
                ? whole : f;
    }

    private static int realW(Scene scene) {
        return scene != null && scene.realW > 0 ? scene.realW : UW;
    }

    private static int realH(int realW) {
        return Math.round(realW * H / (float) W);
    }

    private static double guiScale() {
        return Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale());
    }

    // Scene lookup
    private static Scene scene(MenuTour.Pic pic, Object data) {
        Scene cached = SCENES.get(pic);
        if (cached != null && Objects.equals(cached.data, data)) {
            return cached;
        }
        Scene made = switch (pic) {
            case LIST -> new ListScene(data instanceof ListSample sample ? sample : null);
            case SECTION -> new SectionScene();
            case ADD -> new AddScene();
            case ARRANGE -> new ArrangeScene();
            case BOARD_MOVE -> new BoardMoveScene(icons(data));
            case BOARD_PAGE -> new BoardPageScene(icons(data));
            case LOOKS -> new LooksScene();
            case SWITCH -> new SwitchScene();
            case IMAGE -> new ImageScene();
            case COLOR -> new ColorScene();
            case RAMP -> new RampScene();
            case PICK -> new PickScene();
            case CLICKS -> new ClicksScene(data instanceof ListSample sample ? sample : null);
            case TOOLS -> new ToolsScene();
            case ADD_PICK -> new AddPickScene();
            case ADD_HUB -> new AddHubScene();
            case ADD_MODE -> new AddModeScene();
            default -> null;
        };
        if (made != null) {
            made.data = data;
            SCENES.put(pic, made);
        }
        return made;
    }

    // Icon lists
    private static List<ItemStack> icons(Object data) {
        List<ItemStack> out = new ArrayList<>();
        if (data instanceof List<?> tabs) {
            boolean any = false;
            for (Object o : tabs) {
                if (o instanceof CreativeModeTab tab) {
                    out.add(SafeIcon.of(tab));
                    any = true;
                } else {
                    out.add(null);
                }
            }
            if (any) {
                return out;
            }
            out.clear();
        }
        for (Item item : B_TABS) {
            out.add(stack(item));
        }
        while (out.size() % TabOrder.PER_PAGE != 0) {
            out.add(null);
        }
        return out;
    }

    // Easing
    private static float outCubic(float f) {
        float u = 1f - f;
        return 1f - u * u * u;
    }

    private static float inOut(float f) {
        return f < 0.5f ? 2f * f * f : 1f - (-2f * f + 2f) * (-2f * f + 2f) / 2f;
    }

    private static float dragEase(float f) {
        float c2 = 0.7f * 1.525f;
        if (f < 0.5f) {
            float a = 2f * f;
            return a * a * ((c2 + 1f) * a - c2) / 2f;
        }
        float a = 2f * f - 2f;
        return (a * a * ((c2 + 1f) * a + c2) + 2f) / 2f;
    }

    private static float outBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    // Timing
    private static float progress(int t, int t0, int duration) {
        return Mth.clamp((t - t0) / (float) duration, 0f, 1f);
    }

    // Drawing helpers
    private static ItemStack stack(Item item) {
        return STACKS.computeIfAbsent(item, ItemStack::new);
    }

    private static void icon(GuiGraphics g, Item item, float x, float y, float size, float scale) {
        icon(g, stack(item), x, y, size, scale);
    }

    private static void icon(GuiGraphics g, ItemStack stack, float x, float y, float size, float scale) {
        if (scale <= 0.02f || stack == null || stack.isEmpty()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x + size / 2f, y + size / 2f, 0f);
        g.pose().scale(size / 16f * scale, size / 16f * scale, 1f);
        SafeIcon.render(g, stack, -8, -8);
        g.pose().popPose();
    }

    private static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    private static void dashed(GuiGraphics g, int x, int y, int w, int h, int color, int on, int period) {
        for (int i = 0; i < w; i += period) {
            int len = Math.min(on, w - i);
            g.fill(x + i, y, x + i + len, y + 1, color);
            g.fill(x + i, y + h - 1, x + i + len, y + h, color);
        }
        for (int i = 0; i < h; i += period) {
            int len = Math.min(on, h - i);
            g.fill(x, y + i, x + 1, y + i + len, color);
            g.fill(x + w - 1, y + i, x + w, y + i + len, color);
        }
    }

    private static void button(GuiGraphics g, int x, int y, int w, int h, boolean hot) {
        GlassSkin.widgetBox(g, x, y, w, h, hot);
    }

    private static void ghostTool(GuiGraphics g, int x, int y, ToolGlyph glyph, boolean active) {
        glyph.drawCentered(g, x, y, 20, 20, active ? WHITE : GlassSkin.disabledTextColor(), GlassSkin.shadow());
    }

    private static void centered(GuiGraphics g, Font font, Component text, int x, int w, int y, int color) {
        g.drawString(font, text, x + (w - font.width(text)) / 2, y, color, true);
    }

    // Cursor texture
    private static final ResourceLocation CURSOR =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/tour_cursor.png");
    private static final int CURSOR_W = 7;
    private static final int CURSOR_H = 11;

    // Cursor
    private static void guiCursor(GuiGraphics g, float x, float y, int picW, boolean pressed) {
        int fill = pressed ? MenuSkin.mixColor(WHITE, GlassSkin.accent(), 0.45f) : WHITE;
        float px = (float) guiScale() * g.pose().last().pose().m00();
        float shrink = Math.min(1f, picW / CURSOR_FULL_W);
        float texel = Math.max(1, Math.round(px * shrink)) / px;
        g.pose().pushPose();
        g.pose().translate(Math.round(x * px) / px, Math.round(y * px) / px, 0f);
        g.pose().scale(texel, texel, 1f);
        g.setColor(0f, 0f, 0f, 0.25f);
        g.blit(CURSOR, 1, 1, 0f, 0f, CURSOR_W, CURSOR_H, CURSOR_W, CURSOR_H);
        g.setColor(((fill >> 16) & 0xFF) / 255f, ((fill >> 8) & 0xFF) / 255f, (fill & 0xFF) / 255f, 1f);
        g.blit(CURSOR, 0, 0, 0f, 0f, CURSOR_W, CURSOR_H, CURSOR_W, CURSOR_H);
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    // Tooltip
    private static void tooltip(GuiGraphics g, Font font, Component text, int mx, int my, int screenW) {
        int w = font.width(text);
        int x = mx + 12;
        int y = my - 12;
        if (x + w > screenW) {
            x = Math.max(4, x - 24 - w);
        }
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 400f);
        TooltipRenderUtil.renderTooltipBackground(g, x, y, w, 8, 0);
        g.drawString(font, text, x, y, WHITE, true);
        g.pose().popPose();
    }

    // Search fields
    private static void sectionSearch(GuiGraphics g, Font font, int x, int y, int w, int h) {
        GlassSkin.textField(g, x, y, w, h, false);
        GlassSidebar.magnifier(g, x + 6, y + 6, GlassSkin.bodyTextColor());
        EditBox box = new EditBox(font, x + 18, y + (h - 8) / 2, w - 24, h, Component.empty());
        box.setBordered(false);
        box.setHint(Component.translatable("creativeretabbed.colors.search.hint"));
        box.render(g, -1000, -1000, 0f);
    }

    private static void librarySearch(GuiGraphics g, Font font, int x, int y, int w, int h) {
        EditBox box = new SearchBox(font, x, y, w, h, Component.empty());
        box.setHint(ItemLibrary.searchHint(font, w - SearchBox.ICON_W));
        box.render(g, -1000, -1000, 0f);
    }

    // Glide tween
    private static final class Glide {
        float fx;
        float fy;
        float tx;
        float ty;
        int t0 = Integer.MIN_VALUE / 2;
        int duration = 130;

        Glide(float x, float y) {
            fx = tx = x;
            fy = ty = y;
        }

        float x(int t) {
            return Mth.lerp(outCubic(progress(t, t0, duration)), fx, tx);
        }

        float y(int t) {
            return Mth.lerp(outCubic(progress(t, t0, duration)), fy, ty);
        }

        void to(int t, float x, float y) {
            if (x == tx && y == ty) {
                return;
            }
            fx = x(t);
            fy = y(t);
            tx = x;
            ty = y;
            t0 = t;
            duration = 130;
        }

        void from(int t, float startX, float startY, float x, float y) {
            fx = startX;
            fy = startY;
            tx = x;
            ty = y;
            t0 = t;
            duration = 130;
        }

        void snap(float x, float y) {
            fx = tx = x;
            fy = ty = y;
            t0 = Integer.MIN_VALUE / 2;
        }
    }

    // Script types
    private enum Ease { IN_OUT, DRAG }

    private enum Input { PRESS, RELEASE, SHIFT_ON, SHIFT_OFF, RIGHT }

    private record Leg(int t0, int t1, float x, float y, Ease ease, float bend, boolean pinned, float px, float py) {}

    private record Event(int t, Input input) {}

    // Scene base
    private abstract static class Scene {

        // State
        final int period;
        final int still;
        final int realW;
        final int realH;
        Object data;
        boolean fades = true;
        private final List<Leg> legs = new ArrayList<>();
        private final List<Event> events = new ArrayList<>();
        private float startX;
        private float startY;
        private int last = -1;
        private int next;
        float cx;
        float cy;

        Scene(int period, int still, int realW) {
            this.period = period;
            this.still = still;
            this.realW = realW;
            this.realH = Math.round(realW * H / (float) W);
        }

        // Script building
        Scene at(float x, float y) {
            startX = x;
            startY = y;
            return this;
        }

        Scene go(int t0, int t1, float x, float y, float bend) {
            legs.add(new Leg(t0, t1, x, y, Ease.IN_OUT, bend, false, 0, 0));
            return this;
        }

        Scene drag(int t0, int t1, float x, float y, float bend) {
            legs.add(new Leg(t0, t1, x, y, Ease.DRAG, bend, false, 0, 0));
            return this;
        }

        Scene via(int t0, int t1, float x, float y, float px, float py) {
            legs.add(new Leg(t0, t1, x, y, Ease.DRAG, 0, true, px, py));
            return this;
        }

        void clearScript() {
            legs.clear();
            events.clear();
        }

        Scene on(int t, Input input) {
            events.add(new Event(t, input));
            return this;
        }

        // Timeline sampling
        private void sample(int t) {
            float x = startX;
            float y = startY;
            for (Leg leg : legs) {
                if (t >= leg.t1) {
                    x = leg.x;
                    y = leg.y;
                    continue;
                }
                if (t > leg.t0) {
                    float f = (t - leg.t0) / (float) (leg.t1 - leg.t0);
                    float e = leg.ease == Ease.DRAG ? dragEase(f) : inOut(f);
                    float ctrlX;
                    float ctrlY;
                    if (leg.pinned) {
                        ctrlX = leg.px;
                        ctrlY = leg.py;
                    } else {
                        float dx = leg.x - x;
                        float dy = leg.y - y;
                        float len = Math.max(1e-3f, Mth.sqrt(dx * dx + dy * dy));
                        ctrlX = (x + leg.x) / 2f - dy / len * leg.bend;
                        ctrlY = (y + leg.y) / 2f + dx / len * leg.bend;
                    }
                    float u = 1f - e;
                    float nx = u * u * x + 2f * u * e * ctrlX + e * e * leg.x;
                    float ny = u * u * y + 2f * u * e * ctrlY + e * e * leg.y;
                    x = nx;
                    y = ny;
                }
                break;
            }
            cx = x;
            cy = y;
        }

        // Advancing
        private void advance(int t) {
            if (last < 0 || t < last) {
                last = 0;
                next = 0;
                init();
                sample(0);
                move(0);
            }
            while (last + STEP <= t) {
                int ts = last + STEP;
                while (next < events.size() && events.get(next).t <= ts) {
                    Event e = events.get(next++);
                    sample(e.t);
                    input(e.input, e.t);
                }
                sample(ts);
                move(ts);
                last = ts;
            }
        }

        // Rendering
        void render(GuiGraphics g, Font font, int t) {
            advance(t);
            sample(t);
            paint(g, font, t);
        }

        // Hooks
        void init() {}

        void input(Input input, int t) {}

        void move(int t) {}

        boolean pressed() {
            return false;
        }

        abstract void paint(GuiGraphics g, Font font, int t);
    }

    // Shared scene constants
    private static final int TILE = 0x70000000;
    private static final Component EDIT = Component.translatable("creativeretabbed.colors.edit");
    private static final Component EXAMPLE_TAB = Component.translatable("creativeretabbed.tour.example.tab");

    private static final int L_LEFT = 15;
    private static final int L_W = 214;
    private static final int L_EDIT = 185;
    private static final int L_TAB = L_EDIT - 2 - 34;
    private static final int L_INDENT = 14;
    private static final int L_FIRST = 60;
    private static final int L_HEAD = 36;

    // List reorder scene
    private static final class ListScene extends Scene {
        private final ListSample sample;
        private final List<Integer> order = new ArrayList<>();
        private List<Integer> preview = new ArrayList<>();
        private final Glide[] rows = new Glide[4];
        private int drag;
        private boolean active;
        private int selected;
        private int target;
        private float pressY;
        private float grab;

        // Construction
        ListScene(ListSample sample) {
            super(5400, 1500, 240);
            this.sample = sample;
            at(205, 138).go(400, 850, 120, 70, 10).on(950, Input.PRESS).drag(1050, 1950, 120, 118, -14)
                    .on(2050, Input.RELEASE).on(2900, Input.PRESS).drag(3000, 3900, 120, 70, 14)
                    .on(4000, Input.RELEASE).go(4400, 4800, 205, 138, -8);
        }

        @Override
        void init() {
            order.clear();
            for (int i = 0; i < 4; i++) {
                order.add(i);
                rows[i] = new Glide(L_LEFT, L_FIRST + 24 * i);
            }
            preview = new ArrayList<>(order);
            drag = -1;
            active = false;
            selected = -1;
        }

        @Override
        boolean pressed() {
            return drag >= 0;
        }

        @Override
        void input(Input input, int t) {
            if (input == Input.PRESS) {
                for (int id : order) {
                    float y = rows[id].y(t);
                    if (cy >= y && cy < y + 20 && cx >= L_LEFT && cx < L_EDIT) {
                        selected = id;
                        drag = id;
                        pressY = cy;
                        grab = cy - y;
                        active = false;
                        break;
                    }
                }
            } else if (input == Input.RELEASE) {
                if (active) {
                    order.clear();
                    order.addAll(preview);
                    rows[drag].from(t, L_LEFT, cy - grab, L_LEFT, L_FIRST + 24 * order.indexOf(drag));
                }
                drag = -1;
                active = false;
            }
        }

        @Override
        void move(int t) {
            if (drag < 0) {
                return;
            }
            if (!active && Math.abs(cy - pressY) > 4) {
                active = true;
                target = order.indexOf(drag);
                preview = new ArrayList<>(order);
            }
            if (!active) {
                return;
            }
            int slot = Mth.clamp(Math.round((cy - grab - L_FIRST) / 24f), 0, order.size() - 1);
            if (slot == target) {
                return;
            }
            target = slot;
            List<Integer> rest = new ArrayList<>(order);
            rest.remove(Integer.valueOf(drag));
            rest.add(slot, drag);
            preview = rest;
            for (int i = 0; i < rest.size(); i++) {
                if (rest.get(i) != drag) {
                    rows[rest.get(i)].to(t, L_LEFT, L_FIRST + 24 * i);
                }
            }
        }

        // Row helpers
        private SectionCatalog.Entry entry(int id) {
            return sample != null && id < sample.rows().size() ? sample.rows().get(id) : null;
        }

        private void rowButton(GuiGraphics g, Font font, int x, int w, int top, Component text, boolean hover) {
            boolean hot = hover && cx >= x && cx < x + w && cy >= top && cy < top + 20;
            button(g, x, top, w, 20, hot);
            centered(g, font, text, x, w, top + 6, WHITE);
        }

        private void body(GuiGraphics g, Font font, int id, int top, boolean hover) {
            SectionCatalog.Entry entry = entry(id);
            if (entry != null) {
                SectionColorsScreen.drawTourRow(g, font, entry, L_LEFT + L_INDENT, top, 20, L_EDIT - 10);
            } else {
                sampleRow(g, font, id, top);
            }
            rowButton(g, font, L_EDIT, 44, top, EDIT, hover);
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 4, 2, 232, 170);
            sectionSearch(g, font, 12, 8, 150, 18);
            if (Config.classicSectionListStyle()) {
                SectionColorsScreen.drawTourTip(g, font, 170, 230, 13);
            }
            g.fill(5, 30, 235, 31, 0xBF000000);
            g.fill(5, 31, 235, 32, 0x33FFFFFF);
            g.fill(5, 32, 235, realH, TILE);
            // Title row
            int accent = GlassSkin.accent();
            Integer highlight = sample == null ? null : Config.highlightColorFor(sample.header());
            int group = highlight != null ? 0xFF000000 | (highlight & 0x00FFFFFF) : accent;
            int rail = highlight != null ? (0x90 << 24) | (highlight & 0x00FFFFFF) : GlassSkin.accent(0x90);
            boolean tab = sample != null && BannerEditor.isEditableInTabCreator(sample.header());
            int actionX = tab ? L_TAB : L_EDIT;
            String title = (sample != null ? sample.title() : EXAMPLE_TAB).getString();
            clip(g, L_LEFT, L_HEAD, actionX - 10, L_HEAD + 20);
            TwoToneText.draw(g, font, Component.literal(title).withStyle(Style.EMPTY.withBold(true)), L_LEFT,
                    L_HEAD + 6, group, MenuSkin.mixColor(group, EDGE, 0.28f), 5f / 9f, GlassSkin.shadow());
            g.disableScissor();
            if (tab) {
                rowButton(g, font, L_TAB, 34, L_HEAD,
                        Component.translatable("creativeretabbed.colors.panel.tabCreator"), !active);
            }
            rowButton(g, font, L_EDIT, 44, L_HEAD, EDIT, !active);
            g.fill(L_LEFT + 6, L_HEAD + 17, L_LEFT + 8, L_HEAD + 24, rail);
            // Row list
            List<Integer> list = active ? preview : order;
            for (int id = 0; id < 4; id++) {
                if (active && id == drag) {
                    continue;
                }
                int top = Math.round(rows[id].y(t));
                if (id == selected) {
                    g.fill(L_LEFT, top, L_LEFT + L_W, top + 20, MenuSkin.fade(accent, 0.14f));
                    g.fill(L_LEFT, top, L_LEFT + 2, top + 20, accent);
                }
                if (list.get(list.size() - 1) == id) {
                    g.fill(L_LEFT + 6, top, L_LEFT + 8, top + 10, rail);
                    g.fillGradient(L_LEFT + 6, top + 10, L_LEFT + 8, top + 20, rail, rail & 0x00FFFFFF);
                } else {
                    g.fill(L_LEFT + 6, top, L_LEFT + 8, top + 24, rail);
                }
                body(g, font, id, top, !active);
            }
            // Dragged row
            if (active) {
                int gTop = Math.round(cy - grab);
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 200f);
                g.fill(L_LEFT - 3, gTop - 3, L_LEFT + L_W + 3, gTop + 23, MenuSkin.tint(0xB0101016));
                GlassSkin.outline(g, L_LEFT - 3, gTop - 3, L_W + 6, 26, 0x60FFFFFF);
                body(g, font, drag, gTop, false);
                g.pose().popPose();
            }
        }
    }

    private static void sampleRow(GuiGraphics g, Font font, int id, int top) {
        int contentLeft = L_LEFT + L_INDENT;
        int th = BannerTextures.HEIGHT;
        int ty = top + (20 - th) / 2;
        g.fill(contentLeft - 1, ty - 1, contentLeft + 49, ty + th + 1, EDGE);
        g.fill(contentLeft, ty, contentLeft + 48, ty + th, SWATCHES[id]);
        TwoToneText.draw(g, font, Component.translatable("creativeretabbed.tabs.defaultSectionName", id + 1),
                contentLeft + 56, top + 6, WHITE, 0xFFCCCCCC, 0.55f);
    }

    private static final class ClicksScene extends Scene {
        private static final int WIDE = 260;
        private static final int ROW_W = 234;
        private static final int ACTION = L_LEFT + ROW_W - 44;
        private static final int HEAD = 14;
        private static final int RENAME_AT = 1100;
        private static final int CANCEL_AT = 2600;
        private static final int SHIFT_FROM = 3500;
        private static final int DELETE_AT = 4100;
        private static final int SHIFT_TO = 4350;
        private static final int SELECT_AT = 5700;
        private static final int OPEN_AT = 5880;
        private final ListSample sample;
        private final boolean tidy = !Config.classicSectionListStyle();
        private final int pitch = tidy ? 26 : 24;
        private final int rowH = pitch - 4;
        private final int buttonH = tidy ? 18 : 20;
        private final int cancelX = ACTION - buttonH - 2;
        private final int confirmX = cancelX - buttonH - 2;
        private LayerEditorScreen editor;
        private EditBox renameBox;
        private int clickedAt = -10000;
        private int now;

        ClicksScene(ListSample sample) {
            super(8600, 3900, WIDE);
            this.sample = sample;
            at(230, 145)
                    .go(300, 900, 110, rowY(1) + 11, 10).on(RENAME_AT, Input.PRESS)
                    .go(1800, 2300, cancelX + 7, rowY(1) + 9, 8).on(CANCEL_AT, Input.PRESS)
                    .go(3000, 3450, 110, rowY(2) + 11, -8).on(DELETE_AT, Input.PRESS)
                    .go(4600, 5300, 110, rowY(0) + 11, 8).on(SELECT_AT, Input.PRESS).on(OPEN_AT, Input.PRESS)
                    .go(6300, 6900, 225, 140, -8);
        }

        private int rowY(int row) {
            return HEAD + pitch * (row + 1);
        }

        @Override
        void init() {
            clickedAt = -10000;
            editor = null;
            renameBox = null;
        }

        @Override
        void input(Input input, int t) {
            clickedAt = t;
        }

        @Override
        boolean pressed() {
            return now >= clickedAt && now - clickedAt < 110;
        }

        private SectionCatalog.Entry entry(int id) {
            return sample != null && id < sample.rows().size() ? sample.rows().get(id) : null;
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            now = t;
            GlassSkin.panel(g, 4, 2, realW - 8, realH - 4);
            if (t >= OPEN_AT && editor(g, t)) {
                return;
            }
            header(g, font);
            boolean renaming = t >= RENAME_AT && t < CANCEL_AT;
            boolean shift = t >= SHIFT_FROM && t < SHIFT_TO;
            int count = t >= DELETE_AT ? 3 : 4;
            for (int i = 0; i < count; i++) {
                int id = t >= DELETE_AT && i == 2 ? 3 : i;
                int top = rowY(i);
                if (id == 0 && t >= SELECT_AT) {
                    int accent = GlassSkin.accent();
                    int selLeft = tidy ? L_LEFT - MenuLayout.SPACE : L_LEFT;
                    g.fill(selLeft, top, L_LEFT + ROW_W, top + rowH, MenuSkin.fade(accent, 0.14f));
                    g.fill(selLeft, top, selLeft + 2, top + rowH, accent);
                }
                rail(g, top, i == count - 1);
                if (id == 1 && renaming) {
                    renameRow(g, font, top);
                } else if (entry(id) != null) {
                    SectionColorsScreen.drawTourRow(g, font, entry(id), L_LEFT + L_INDENT, top, rowH, ACTION - 10);
                } else {
                    sampleRow(g, font, id, top + (rowH - 20) / 2);
                }
                rowButton(g, font, ACTION, 44, top, EDIT);
                if (shift && cx >= L_LEFT && cx < L_LEFT + ROW_W && cy >= top && cy < top + pitch) {
                    g.fill(L_LEFT, top, L_LEFT + ROW_W, top + rowH, 0x80AA2E24);
                }
            }
            if (renaming) {
                renameTooltip(g, font);
            }
        }

        private void header(GuiGraphics g, Font font) {
            int top = HEAD + (tidy ? MenuLayout.SPACE : 0);
            Integer highlight = sample == null ? null : Config.highlightColorFor(sample.header());
            int color = highlight != null ? 0xFF000000 | (highlight & 0x00FFFFFF) : GlassSkin.accent();
            boolean tab = sample != null && BannerEditor.isEditableInTabCreator(sample.header());
            int tabW = tidy ? 44 : 34;
            int tabX = ACTION - (tidy ? MenuLayout.SPACE : 2) - tabW;
            int room = (tab ? tabX : ACTION) - 10 - L_LEFT;
            String title = (sample != null ? sample.title() : EXAMPLE_TAB).getString();
            clip(g, L_LEFT, top, L_LEFT + room, top + rowH);
            TwoToneText.draw(g, font, Component.literal(title).withStyle(Style.EMPTY.withBold(true)), L_LEFT,
                    tidy ? top + (rowH - 8) / 2 : top + rowH - 14, color, MenuSkin.mixColor(color, EDGE, 0.28f),
                    5f / 9f, GlassSkin.shadow());
            g.disableScissor();
            if (tab) {
                rowButton(g, font, tabX, tabW, top, Component.translatable("creativeretabbed.colors.panel.tabCreator"));
            }
            rowButton(g, font, ACTION, 44, top, EDIT);
            g.fill(lineX(), HEAD + rowH - 3, lineX() + 2, HEAD + pitch, railColor());
        }

        private int lineX() {
            return L_LEFT + (tidy ? 2 : 6);
        }

        private int railColor() {
            Integer highlight = sample == null ? null : Config.highlightColorFor(sample.header());
            return highlight != null ? (0x90 << 24) | (highlight & 0x00FFFFFF) : GlassSkin.accent(0x90);
        }

        private void rail(GuiGraphics g, int top, boolean last) {
            int color = railColor();
            if (!last) {
                g.fill(lineX(), top, lineX() + 2, top + pitch, color);
                return;
            }
            g.fill(lineX(), top, lineX() + 2, top + rowH - 10, color);
            g.fillGradient(lineX(), top + rowH - 10, lineX() + 2, top + rowH, color, color & 0x00FFFFFF);
        }

        private void rowButton(GuiGraphics g, Font font, int x, int w, int top, Component text) {
            int y = top + (rowH - buttonH) / 2;
            button(g, x, y, w, buttonH, over(x, y, w, buttonH));
            centered(g, font, text, x, w, y + (buttonH - 8) / 2, WHITE);
        }

        private boolean over(int x, int y, int w, int h) {
            return cx >= x && cx < x + w && cy >= y && cy < y + h;
        }

        private int renameX(Font font) {
            int contentLeft = L_LEFT + L_INDENT;
            boolean banner = Config.organizerBannerRows() && ACTION - 10 - contentLeft >= SectionBanner.WIDTH + 2;
            return banner ? contentLeft : contentLeft + 48 + 8 - 4;
        }

        private void renameRow(GuiGraphics g, Font font, int top) {
            int contentLeft = L_LEFT + L_INDENT;
            if (renameX(font) != contentLeft) {
                SectionColorsScreen.drawTourPreview(g, entry(1), contentLeft, top, rowH);
            }
            int x = renameX(font);
            int y = top + (rowH - buttonH) / 2;
            if (renameBox == null) {
                Component name = entry(1) != null ? entry(1).name()
                        : Component.translatable("creativeretabbed.tabs.defaultSectionName", 2);
                renameBox = new EditBox(font, x, y, confirmX - 4 - x, buttonH, Component.empty());
                renameBox.setMaxLength(TabLayout.SECTION_NAME_LIMIT);
                renameBox.setValue(name.getString());
                renameBox.setHighlightPos(0);
                renameBox.setFocused(true);
            }
            renameBox.render(g, -1000, -1000, 0f);
            glyphButton(g, confirmX, y, ToolGlyph.CHECK);
            glyphButton(g, cancelX, y, ToolGlyph.CROSS);
        }

        private void glyphButton(GuiGraphics g, int x, int y, ToolGlyph glyph) {
            button(g, x, y, buttonH, buttonH, over(x, y, buttonH, buttonH));
            glyph.drawCentered(g, x, y, buttonH, buttonH, WHITE, GlassSkin.shadow());
        }

        private void renameTooltip(GuiGraphics g, Font font) {
            int y = rowY(1) + (rowH - buttonH) / 2;
            int x = renameX(font);
            String key = over(x, y, confirmX - 4 - x, buttonH) ? "rename.hint"
                    : over(confirmX, y, buttonH, buttonH) ? "colors.ok"
                    : over(cancelX, y, buttonH, buttonH) ? "colors.cancel" : null;
            if (key != null) {
                g.renderTooltip(font, font.split(Component.translatable("creativeretabbed." + key), 170),
                        Math.round(cx), Math.round(cy));
            }
        }

        private boolean editor(GuiGraphics g, int t) {
            float scale = (realH - 4) / (float) E_H;
            TourMirror.begin();
            try {
                if (editor == null) {
                    SectionCatalog.Entry entry = entry(0);
                    int w = Math.round((realW - 8) / scale);
                    editor = entry == null
                            ? LayerEditorScreen.mirror(FALLBACK_TAB, EXAMPLE_TAB, null, w, E_H)
                            : LayerEditorScreen.mirror(entry.id(), entry.name(), Config.bannerRefFor(entry.id()), w, E_H);
                }
                clip(g, 4, 2, realW - 4, realH - 2);
                g.pose().pushPose();
                g.pose().translate(4f, 2f, 0f);
                g.pose().scale(scale, scale, 1f);
                editor.mirrorClock(t);
                editor.render(g, -1000, -1000, 0f);
                g.pose().popPose();
                g.disableScissor();
                return true;
            } catch (RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] tour diagram could not build its screen", e);
                return false;
            } finally {
                TourMirror.takeTooltip();
                TourMirror.end();
            }
        }
    }

    // Grid constants
    private static final int CELL = ItemGridWidget.CELL;
    private static final int HEADER_H = 18;
    private static final int SECTION_GAP = 3;
    private static final int BADGE = 14;
    private static final ResourceLocation TOUR_SECTION =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "tour_section");
    private static final Component WOOD_NAME = Component.translatable("creativeretabbed.tour.example.wood");
    private static final Component GEMS_NAME = Component.translatable("creativeretabbed.tour.example.gems");
    private static final int WOOD = 0xFF7A5230;
    private static final int GEMS = 0xFF2E7480;
    private static final int WOOD_ID = 0;
    private static final int GEMS_ID = 10;
    private static final int ENTS = 20;
    private static final Item[] WOOD_ITEMS = {Items.OAK_LOG, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.JUNGLE_LOG,
            Items.ACACIA_LOG, Items.DARK_OAK_LOG, Items.MANGROVE_LOG, Items.CHERRY_LOG, Items.BAMBOO_BLOCK};
    private static final Item[] GEM_ITEMS = {Items.DIAMOND, Items.EMERALD, Items.AMETHYST_SHARD,
            Items.LAPIS_LAZULI};

    // Grid entries
    private record Ent(int id, Component title, int color, Item item) {
        boolean header() {
            return item == null;
        }
    }

    // Grid helpers
    private static List<Ent> woodTab(boolean gems, int gemCount) {
        List<Ent> out = new ArrayList<>();
        out.add(new Ent(WOOD_ID, WOOD_NAME, WOOD, null));
        for (int i = 0; i < WOOD_ITEMS.length; i++) {
            out.add(new Ent(WOOD_ID + 1 + i, null, 0, WOOD_ITEMS[i]));
        }
        if (gems) {
            out.add(new Ent(GEMS_ID, GEMS_NAME, GEMS, null));
            for (int i = 0; i < gemCount; i++) {
                out.add(new Ent(GEMS_ID + 1 + i, null, 0, GEM_ITEMS[i]));
            }
        }
        return out;
    }

    private static int[][] place(List<Ent> list, int cols) {
        int[][] out = new int[list.size()][];
        int y = 0;
        int col = 0;
        for (int i = 0; i < list.size(); i++) {
            Ent e = list.get(i);
            if (e.header()) {
                if (col != 0) {
                    y += CELL;
                    col = 0;
                }
                if (i > 0) {
                    y += SECTION_GAP;
                }
                out[i] = new int[] {0, y};
                y += HEADER_H + SECTION_GAP;
            } else {
                out[i] = new int[] {col * CELL, y};
                col++;
                if (col >= cols) {
                    col = 0;
                    y += CELL;
                }
            }
        }
        return out;
    }

    // Grid drawing
    private static void sectionHeader(GuiGraphics g, Font font, Ent e, int x, int y, int gridW, boolean active) {
        int rowEnd = x + Math.max(CELL, gridW);
        int bannerEnd = x + SectionBanner.WIDTH + 1;
        if (bannerEnd < rowEnd) {
            g.fill(bannerEnd, y, rowEnd, y + SectionBanner.HEIGHT + 1, 0x40000000);
        }
        boolean clipped = bannerEnd > rowEnd;
        if (clipped) {
            clip(g, x, y, rowEnd, y + SectionBanner.HEIGHT + 2);
        }
        SectionBanner.drawRef(g, font, x, y, TOUR_SECTION, e.title(), null,
                ColorSpec.solid(e.color()), Config.textColorFor(TOUR_SECTION), false);
        if (clipped) {
            g.disableScissor();
            TabEditorScreen.fadeRightEdge(g, x, y + 1, rowEnd, y + 1 + SectionBanner.HEIGHT);
        }
        if (active) {
            GlassSkin.outline(g, x, y, rowEnd - x, SectionBanner.HEIGHT + 2, GlassSkin.accent());
        }
    }

    private static void headerBadge(GuiGraphics g, int x, int y, boolean hot) {
        int by = y + (HEADER_H - BADGE) / 2;
        g.fill(x, by, x + BADGE, by + BADGE, MenuSkin.tint(hot ? 0xE0101418 : 0xA0101418));
        GlassSkin.outline(g, x, by, BADGE, BADGE, hot ? GlassSkin.accent() : MenuSkin.fade(GlassSkin.accent(), 0.55f));
        ToolGlyph.PENCIL.drawCentered(g, x, by, BADGE, BADGE, hot ? WHITE : 0xFFC8C8C8, false);
    }

    private static void paintContents(GuiGraphics g, Font font, List<Ent> list, int ox, int oy, int cols,
            int activeId, int[] pops, int t) {
        int[][] at = place(list, cols);
        int section = -1;
        for (int i = 0; i < list.size(); i++) {
            Ent e = list.get(i);
            int x = ox + at[i][0];
            int y = oy + at[i][1];
            if (e.header()) {
                section = e.id();
                sectionHeader(g, font, e, x, y, cols * CELL, section == activeId);
                continue;
            }
            float f = pops == null ? 1f : progress(t, pops[e.id()], 170);
            TabEditorScreen.drawCell(g, x, y, section == activeId);
            icon(g, e.item(), x + 1, y + 1, 16, 0.4f + 0.6f * outCubic(f));
        }
    }

    // Section scene constants
    private static final int S_Y = 5;
    private static final int S_UNDO = 103;
    private static final int S_REDO = 125;
    private static final int S_DIV = 149;
    private static final int S_ADD = 154;
    private static final int S_MORE = 232;
    private static final Item[] S_LIB = {Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.REDSTONE,
            Items.LAPIS_LAZULI, Items.DIAMOND, Items.EMERALD, Items.COAL, Items.QUARTZ, Items.AMETHYST_SHARD,
            Items.SLIME_BALL, Items.FLINT};

    // Section scene
    private static final class SectionScene extends Scene {
        private boolean added;

        // Construction
        SectionScene() {
            super(3900, 2000, 260);
            at(205, 150).go(400, 850, 191, 15, 10).on(950, Input.PRESS).go(2900, 3300, 205, 150, 10);
        }

        @Override
        void init() {
            added = false;
        }

        private boolean over(int x, int w) {
            return cx >= x && cx < x + w && cy >= S_Y && cy < S_Y + 20;
        }

        @Override
        void input(Input input, int t) {
            if (input == Input.PRESS && over(S_ADD, 74)) {
                added = true;
            }
        }

        private void tool(GuiGraphics g, int x, boolean enabled, ToolGlyph glyph) {
            if (enabled && over(x, 20)) {
                button(g, x, S_Y, 20, 20, true);
            }
            glyph.drawCentered(g, x, S_Y, 20, 20, enabled ? WHITE : GlassSkin.disabledTextColor(), true);
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 4, 2, 252, 26);
            if (over(8, 20)) {
                button(g, 8, S_Y, 20, 20, true);
            }
            ToolGlyph.BACK.drawCentered(g, 8, S_Y, 20, 20, WHITE, true);
            TabEditorScreen.drawCell(g, 32, 6, false);
            icon(g, Items.OAK_LOG, 33, 7, 16, 1f);
            GlassSkin.textField(g, 54, 6, 46, 18, false);
            clip(g, 55, 7, 99, 23);
            g.drawString(font, WOOD_NAME, 58, 11, 0xFFE0E0E0, true);
            g.disableScissor();
            tool(g, S_UNDO, added, ToolGlyph.UNDO);
            tool(g, S_REDO, false, ToolGlyph.REDO);
            g.fill(S_DIV, S_Y + 3, S_DIV + 1, S_Y + 17, 0x60FFFFFF);
            button(g, S_ADD, S_Y, 74, 20, over(S_ADD, 74));
            centered(g, font, Component.translatable("creativeretabbed.tabs.addSection"), S_ADD, 74, S_Y + 6, WHITE);
            if (over(S_MORE, 20)) {
                button(g, S_MORE, S_Y, 20, 20, true);
            }
            ToolGlyph.MORE.drawCentered(g, S_MORE, S_Y, 20, 20, WHITE, true);
            GlassSkin.panel(g, 4, 32, 178, 140);
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.contents"), 10, 37, 166, 1f);
            g.fill(185, 50, 186, realH, 0x30FFFFFF);
            GlassSkin.panel(g, 189, 32, 80, 140);
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.library"), 195, 37, 68, 1f);
            librarySearch(g, font, 192, 50, 64, 16);
            GlassSkin.header(g, font, Component.literal(ItemLibrary.modName("minecraft")), 193, 75, 54, 1f);
            for (int i = 0; i < S_LIB.length; i++) {
                int x = 193 + 18 * (i % 3);
                int y = 88 + 18 * (i / 3);
                TabEditorScreen.drawCell(g, x, y, false);
                icon(g, S_LIB[i], x + 1, y + 1, 16, 1f);
            }
            clip(g, 7, 50, 182, realH);
            paintContents(g, font, woodTab(added, 0), 8, 51, 9, added ? GEMS_ID : WOOD_ID, null, t);
            g.disableScissor();
        }
    }

    // Add scene constants
    private static final Item[] A_LIB = {Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT,
            Items.NETHERITE_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND, Items.EMERALD, Items.COAL,
            Items.QUARTZ, Items.AMETHYST_SHARD, Items.SLIME_BALL, Items.IRON_NUGGET, Items.GOLD_NUGGET,
            Items.CLAY_BALL, Items.FLINT};
    private static final int[] A_PICKS = {6, 7, 10, 5};

    // Add scene layout
    private static int aLibX(int s) {
        return 144 + 18 * (s % 4);
    }

    private static int aLibY(int s) {
        return 58 + 18 * (s / 4);
    }

    // Add items scene
    private static final class AddScene extends Scene {
        private final List<Ent> contents = new ArrayList<>();
        private final int[] pops = new int[ENTS];
        private final float[] hover = new float[A_LIB.length];
        private int press;
        private float px;
        private float py;

        // Construction
        AddScene() {
            super(5300, 3900, 240);
            at(70, 140);
            int t = 300;
            float bend = 12;
            for (int s : A_PICKS) {
                go(t, t + 420, aLibX(s) + 9, aLibY(s) + 9, bend).on(t + 540, Input.PRESS).on(t + 620, Input.RELEASE);
                t += 820;
                bend = -bend;
            }
            go(3700, 4150, 70, 140, 14);
        }

        @Override
        void init() {
            contents.clear();
            contents.addAll(woodTab(true, 0));
            Arrays.fill(pops, Integer.MIN_VALUE / 2);
            Arrays.fill(hover, 0f);
            press = -1;
        }

        @Override
        boolean pressed() {
            return press >= 0;
        }

        private int libAt() {
            for (int s = 0; s < A_LIB.length; s++) {
                if (cx >= aLibX(s) && cx < aLibX(s) + 18 && cy >= aLibY(s) && cy < aLibY(s) + 18) {
                    return s;
                }
            }
            return -1;
        }

        @Override
        void input(Input input, int t) {
            if (input == Input.PRESS) {
                press = libAt();
                px = cx;
                py = cy;
            } else if (input == Input.RELEASE) {
                int id = GEMS_ID + contents.size() - WOOD_ITEMS.length - 1;
                if (press >= 0 && libAt() == press && Math.abs(cx - px) <= 3 && Math.abs(cy - py) <= 3
                        && id < ENTS) {
                    contents.add(new Ent(id, null, 0, A_LIB[press]));
                    pops[id] = t;
                }
                press = -1;
            }
        }

        @Override
        void move(int t) {
            int over = libAt();
            for (int s = 0; s < hover.length; s++) {
                hover[s] = Mth.clamp(hover[s] + (s == over ? STEP / 70f : -STEP / 180f), 0f, 1f);
            }
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 4, 2, 128, 170);
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.contents"), 10, 7, 116, 1f);
            clip(g, 7, 19, 131, realH);
            paintContents(g, font, contents, 8, 20, 6, GEMS_ID, pops, t);
            g.disableScissor();
            g.fill(136, 20, 137, realH, 0x30FFFFFF);

            GlassSkin.panel(g, 140, 2, 98, 170);
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.library"), 146, 7, 86, 1f);
            librarySearch(g, font, 143, 20, 92, 16);
            GlassSkin.header(g, font, Component.literal(ItemLibrary.modName("minecraft")), 144, 45, 72, 1f);

            for (int s = 0; s < A_LIB.length; s++) {
                int x = aLibX(s);
                int y = aLibY(s);
                TabEditorScreen.drawCell(g, x, y, false);
                icon(g, A_LIB[s], x + 1, y + 1, 16, 1f);
                if (hover[s] > 0f) {
                    g.pose().pushPose();
                    g.pose().translate(0f, 0f, 200f);
                    g.fill(x + 1, y + 1, x + 17, y + 17, MenuSkin.fade(MenuSkin.accent(ItemGridWidget.HOVER), hover[s]));
                    g.pose().popPose();
                }
                int placed = 0;
                for (Ent e : contents) {
                    if (e.item() == A_LIB[s]) {
                        placed++;
                    }
                }
                if (placed > 0) {
                    String count = String.valueOf(placed);
                    g.pose().pushPose();
                    g.pose().translate(0f, 0f, 300f);
                    g.drawString(font, count, x + 18 - 1 - font.width(count), y + 18 - 9, GlassSkin.accentBright(), true);
                    g.pose().popPose();
                }
            }

            int over = libAt();
            if (over >= 0) {
                tooltip(g, font, stack(A_LIB[over]).getHoverName(), Math.round(cx), Math.round(cy), realW - 4);
            }
        }
    }

    // Arrange scene constants
    private static final int R_COLS = 12;
    private static final int R_X = 8;
    private static final int R_Y = 20;
    private static final int R_W = R_COLS * CELL;

    // Arrange scene
    private static final class ArrangeScene extends Scene {
        private final List<Ent> order = new ArrayList<>();
        private final List<Ent> carried = new ArrayList<>();
        private List<Ent> preview = new ArrayList<>();
        private final Glide[] glides = new Glide[ENTS];
        private final float[] hover = new float[ENTS];
        private boolean dragging;
        private boolean shift;
        private boolean frozen;
        private int target;
        private float px;
        private float py;

        // Construction
        ArrangeScene() {
            super(8800, 1750, 240);
            at(200, 140).go(300, 650, 71, 92, 12).on(750, Input.PRESS).drag(850, 1550, 17, 92, 6)
                    .on(1650, Input.RELEASE).go(1850, 2150, 53, 50, -6).on(2300, Input.SHIFT_ON)
                    .on(2400, Input.PRESS).drag(2500, 3000, 89, 50, 4).on(3100, Input.SHIFT_OFF)
                    .drag(3200, 3900, 161, 50, -6).on(4000, Input.RELEASE).go(4300, 4650, 120, 71, 8)
                    .on(4750, Input.PRESS).drag(4850, 5650, 120, 29, -10).on(5750, Input.RELEASE)
                    .on(6250, Input.PRESS).drag(6350, 7250, 120, 128, 10).on(7350, Input.RELEASE)
                    .go(7650, 8050, 200, 140, -8);
        }

        @Override
        void init() {
            order.clear();
            order.addAll(woodTab(true, GEM_ITEMS.length));
            carried.clear();
            int[][] at = place(order, R_COLS);
            for (int i = 0; i < order.size(); i++) {
                glides[order.get(i).id()] = new Glide(R_X + at[i][0], R_Y + at[i][1]);
            }
            Arrays.fill(hover, 0f);
            dragging = false;
            shift = false;
            frozen = false;
            preview = new ArrayList<>(order);
            target = -1;
        }

        @Override
        boolean pressed() {
            return !carried.isEmpty();
        }

        // Layout helpers
        private List<Ent> base() {
            List<Ent> out = new ArrayList<>(order);
            out.removeAll(carried);
            return out;
        }

        private List<Ent> layout() {
            return dragging ? preview : order;
        }

        private int entAt(List<Ent> list) {
            int[][] at = place(list, R_COLS);
            float lx = cx - R_X;
            float ly = cy - R_Y;
            for (int i = 0; i < list.size(); i++) {
                boolean head = list.get(i).header();
                int w = head ? R_W : CELL;
                int h = head ? HEADER_H : CELL;
                if (lx >= at[i][0] && lx < at[i][0] + w && ly >= at[i][1] && ly < at[i][1] + h) {
                    return i;
                }
            }
            return -1;
        }

        private List<Ent> block(Ent header) {
            List<Ent> out = new ArrayList<>();
            int i = order.indexOf(header);
            out.add(header);
            for (int k = i + 1; k < order.size() && !order.get(k).header(); k++) {
                out.add(order.get(k));
            }
            return out;
        }

        private void rebuild(int t) {
            List<Ent> b = base();
            target = Mth.clamp(target, 0, b.size());
            List<Ent> next = new ArrayList<>(b.subList(0, target));
            next.addAll(carried);
            next.addAll(b.subList(target, b.size()));
            preview = next;
            int[][] at = place(next, R_COLS);
            for (int i = 0; i < next.size(); i++) {
                if (!carried.contains(next.get(i))) {
                    glides[next.get(i).id()].to(t, R_X + at[i][0], R_Y + at[i][1]);
                }
            }
        }

        private int sectionTarget() {
            List<Ent> b = base();
            int hit = entAt(preview);
            if (hit < 0) {
                return b.size();
            }
            Ent e = preview.get(hit);
            if (carried.contains(e)) {
                return -1;
            }
            int index = b.indexOf(e);
            while (index > 0 && !b.get(index).header()) {
                index--;
            }
            return b.get(index).header() ? index : 0;
        }

        private int itemTarget() {
            List<Ent> b = base();
            int hit = entAt(preview);
            Ent best = hit >= 0 ? preview.get(hit) : null;
            boolean after = false;
            if (best == null) {
                int[][] at = place(preview, R_COLS);
                int lx = Math.round(cx) - R_X;
                int ly = Math.round(cy) - R_Y;
                int bestScore = Integer.MAX_VALUE;
                for (int i = 0; i < preview.size(); i++) {
                    boolean head = preview.get(i).header();
                    int w = head ? R_W : CELL;
                    int h = head ? HEADER_H : CELL;
                    int dy = ly < at[i][1] ? at[i][1] - ly : Math.max(0, ly - (at[i][1] + h - 1));
                    int dx = lx < at[i][0] ? at[i][0] - lx : Math.max(0, lx - (at[i][0] + w - 1));
                    int score = dy * 1000 + dx;
                    if (score < bestScore) {
                        bestScore = score;
                        best = preview.get(i);
                        after = ly >= at[i][1] + h || lx >= at[i][0] + w / 2;
                    }
                }
                if (best == null) {
                    return b.size();
                }
            }
            if (carried.contains(best)) {
                return -1;
            }
            int index = b.indexOf(best);
            return best.header() || after ? index + 1 : index;
        }

        private int dropTarget() {
            return carried.get(0).header() ? sectionTarget() : itemTarget();
        }

        // Input
        @Override
        void input(Input input, int t) {
            switch (input) {
                case SHIFT_ON -> shift = true;
                case SHIFT_OFF -> shift = false;

                case PRESS -> {
                    int hit = entAt(order);
                    if (hit >= 0) {
                        Ent e = order.get(hit);
                        carried.clear();
                        carried.addAll(e.header() ? block(e) : List.of(e));
                        px = cx;
                        py = cy;
                        dragging = false;
                    }
                }

                case RELEASE -> {
                    if (dragging) {
                        frozen = false;
                        int next = dropTarget();
                        if (next >= 0) {
                            target = next;
                        }
                        rebuild(t);
                        order.clear();
                        order.addAll(preview);
                        int[][] at = place(order, R_COLS);
                        for (int i = 0; i < order.size(); i++) {
                            Ent e = order.get(i);
                            if (carried.contains(e)) {
                                glides[e.id()].snap(R_X + at[i][0], R_Y + at[i][1]);
                            }
                        }
                    }
                    carried.clear();
                    dragging = false;
                }
                default -> {
                }
            }
        }

        // Dragging
        @Override
        void move(int t) {
            List<Ent> l = layout();
            int hit = entAt(l);
            int over = !dragging && carried.isEmpty() && hit >= 0 && !l.get(hit).header() ? l.get(hit).id() : -1;
            for (int id = 0; id < hover.length; id++) {
                hover[id] = Mth.clamp(hover[id] + (id == over ? STEP / 70f : -STEP / 180f), 0f, 1f);
            }

            if (carried.isEmpty()) {
                return;
            }
            if (!dragging && (Math.abs(cx - px) > 3 || Math.abs(cy - py) > 3)) {
                dragging = true;
                target = order.indexOf(carried.get(0));
                preview = new ArrayList<>(order);
                Arrays.fill(hover, 0f);
            }
            if (!dragging) {
                return;
            }

            // Collect items while shift is held
            boolean section = carried.get(0).header();
            boolean wasFrozen = frozen;
            frozen = shift && !section;
            if (frozen) {
                hit = entAt(preview);
                if (hit >= 0 && !preview.get(hit).header() && !carried.contains(preview.get(hit))) {
                    carried.add(preview.get(hit));
                }
                return;
            }

            // Restore the drop target after shift
            if (wasFrozen) {
                int lead = preview.indexOf(carried.get(0));
                int before = 0;
                for (int i = 0; i < lead; i++) {
                    if (!carried.contains(preview.get(i))) {
                        before++;
                    }
                }
                target = before;
                rebuild(t);
            }

            int next = dropTarget();
            if (next >= 0 && next != target) {
                target = next;
                rebuild(t);
            }
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 4, 2, 232, 170);
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.contents"), 10, 7, 220, 1f);
            clip(g, 7, 19, 233, realH);
            int section = -1;
            // Grid cells
            boolean idle = !dragging && carried.isEmpty();
            for (Ent e : layout()) {
                if (e.header()) {
                    section = e.id();
                }
                if (dragging && carried.contains(e)) {
                    continue;
                }
                int x = Math.round(glides[e.id()].x(t));
                int y = Math.round(glides[e.id()].y(t));
                if (e.header()) {
                    sectionHeader(g, font, e, x, y, R_W, e.id() == GEMS_ID);
                    if (idle && cy >= y && cy < y + HEADER_H && cx >= R_X && cx < R_X + R_W) {
                        int bx = R_X + R_W - BADGE;
                        headerBadge(g, bx, y, cx >= bx && cy >= y + 2 && cy < y + 2 + BADGE);
                    }
                    continue;
                }
                TabEditorScreen.drawCell(g, x, y, section == GEMS_ID);
                icon(g, e.item(), x + 1, y + 1, 16, 1f);
                if (hover[e.id()] > 0f) {
                    g.pose().pushPose();
                    g.pose().translate(0f, 0f, 200f);
                    g.fill(x + 1, y + 1, x + 17, y + 17,
                            MenuSkin.fade(MenuSkin.accent(ItemGridWidget.HOVER), hover[e.id()]));
                    g.pose().popPose();
                }
            }
            g.disableScissor();
            if (!dragging) {
                return;
            }
            // Drag ghost
            int mx = Math.round(cx);
            int my = Math.round(cy);
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 200f);
            Ent lead = carried.get(0);
            int count;
            if (lead.header()) {
                count = carried.size() - 1;
                int w = font.width(lead.title()) + 12;
                g.fill(mx - 6, my - 9, mx - 6 + w, my + 9, MenuSkin.tint(0xD01E2A36));
                GlassSkin.outline(g, mx - 6, my - 9, w, 18, GlassSkin.accent());
                g.drawString(font, lead.title(), mx, my - 4, 0xFFF2E6CC);
            } else {
                count = carried.size();
                for (int i = Math.min(3, carried.size() - 1); i >= 0; i--) {
                    int x = mx - 8 + 3 * i;
                    int y = my - 8 + 3 * i;
                    if (i > 0) {
                        g.fill(x, y, x + 16, y + 16, MenuSkin.tint(0xD0202428));
                        GlassSkin.outline(g, x, y, 16, 16, 0x66FFFFFF);
                    }
                    icon(g, carried.get(i).item(), x, y, 16, 1f);
                }
            }
            g.pose().popPose();
            if (count > 1) {
                String badge = "x" + count;
                int bx = mx + 11;
                int by = my - 14;
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 300f);
                g.fill(bx - 2, by - 2, bx + font.width(badge) + 2, by + 10, GlassSkin.accent());
                g.drawString(font, badge, bx, by, GlassSkin.accentInk(), false);
                g.pose().popPose();
            }
        }
    }

    // Board constants
    private static final int B_TOP = 34;
    private static final int B_CW = 104;
    private static final int B_CH = 74;
    private static final Item[] B_TABS = {Items.GRASS_BLOCK, Items.IRON_PICKAXE, Items.APPLE, Items.REDSTONE,
            Items.BRICKS, Items.OAK_SAPLING, Items.COMPASS, Items.POTION, Items.DIAMOND, Items.OAK_LOG,
            Items.SLIME_BALL, Items.GOLD_INGOT, Items.GLASS, Items.EMERALD, Items.COAL};

    // Board layout
    private static int bCardX(int page) {
        return 8 + page * (B_CW + 4);
    }

    private static int bSlotX(int s) {
        return bCardX(s / TabOrder.PER_PAGE) + 5 + 19 * (s % TabOrder.PER_PAGE % 5);
    }

    private static int bSlotY(int s) {
        return B_TOP + 18 + 27 * (s % TabOrder.PER_PAGE / 5);
    }

    // Board helpers
    private static Integer[] tabMove(Integer[] slots, int from, int to) {
        Integer[] out = slots.clone();
        if (from == to) {
            return out;
        }
        Integer moved = out[from];
        out[from] = null;
        if (out[to] == null) {
            out[to] = moved;
            return out;
        }
        int hole = -1;
        for (int i = to; i < out.length; i++) {
            if (out[i] == null) {
                hole = i;
                break;
            }
        }
        if (hole >= 0) {
            for (int j = hole; j > to; j--) {
                out[j] = out[j - 1];
            }
            out[to] = moved;
            return out;
        }
        for (int i = to; i >= 0; i--) {
            if (out[i] == null) {
                hole = i;
                break;
            }
        }
        for (int j = hole; j < to; j++) {
            out[j] = out[j + 1];
        }
        out[to] = moved;
        return out;
    }

    private static int indexOf(Integer[] slots, int id) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null && slots[i] == id) {
                return i;
            }
        }
        return -1;
    }

    private static void tabTile(GuiGraphics g, ItemStack stack, int x, int y, boolean hot, float scale, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x + 9f, y + 11f, 0f);
        g.pose().scale(scale, scale, 1f);
        g.pose().translate(-x - 9f, -y - 11f, 0f);
        GlassSkin.widgetBox(g, x, y, 18, 22, hot, alpha);
        icon(g, stack, x + 2, y + 4, 14, 1f);
        g.pose().popPose();
    }

    private static void placeholder(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, GlassSkin.accent(Math.round(255 * 0.14f)));
        dashed(g, x, y, w, h, GlassSkin.accent(), 3, 6);
    }

    private static int firstFilled(List<ItemStack> icons, int[] prefer) {
        for (int s : prefer) {
            if (s < icons.size() && icons.get(s) != null) {
                return s;
            }
        }
        return -1;
    }

    private static int firstEmpty(List<ItemStack> icons, int from, int to) {
        for (int s = from; s < to && s < icons.size(); s++) {
            if (icons.get(s) == null) {
                return s;
            }
        }
        return -1;
    }

    // Board move scene
    private static final class BoardMoveScene extends Scene {
        private final List<ItemStack> icons;
        private final int pages;
        private final int slots;
        private Integer[] order;
        private Integer[] preview;
        private final Glide[] glides;
        private final int[] pops;
        private int press;
        private int from;
        private int over;
        private boolean dragging;
        private float px;
        private float py;

        // Construction
        BoardMoveScene(List<ItemStack> all) {
            super(5200, 1500, 228);
            pages = Mth.clamp((all.size() + TabOrder.PER_PAGE - 1) / TabOrder.PER_PAGE, 1, 2);
            slots = pages * TabOrder.PER_PAGE;
            icons = new ArrayList<>(all.subList(0, Math.min(all.size(), slots)));
            while (icons.size() < slots) {
                icons.add(null);
            }
            order = new Integer[slots];
            preview = new Integer[slots];
            glides = new Glide[slots];
            pops = new int[slots];
            int a = firstFilled(icons, new int[] {3, 2, 4, 1, 0, 8, 7, 9, 6, 5});
            for (int s = 0; a < 0 && s < slots; s++) {
                if (icons.get(s) != null) {
                    a = s;
                }
            }
            a = Math.max(0, a);
            int b = pages > 1 ? firstEmpty(icons, TabOrder.PER_PAGE, 2 * TabOrder.PER_PAGE) : firstEmpty(icons, a + 1, TabOrder.PER_PAGE);
            if (b < 0) {
                b = pages > 1 ? TabOrder.PER_PAGE + 1 : (a == 9 ? 5 : 9);
            }
            float ax = bSlotX(a) + 9;
            float ay = bSlotY(a) + 11;
            float bx = bSlotX(b) + 9;
            float by = bSlotY(b) + 11;
            float mid = (ax + bx) / 2f;
            at(190, 124).go(300, 700, ax, ay, 10).on(800, Input.PRESS).via(900, 2000, bx, by, mid, 0)
                    .on(2100, Input.RELEASE).on(2750, Input.PRESS).via(2850, 3950, ax, ay, mid, 0)
                    .on(4050, Input.RELEASE).go(4400, 4800, 190, 124, -10);
        }

        @Override
        void init() {
            order = new Integer[slots];
            for (int s = 0; s < slots; s++) {
                order[s] = icons.get(s) != null ? s : null;
                glides[s] = new Glide(bSlotX(s), bSlotY(s));
                pops[s] = Integer.MIN_VALUE / 2;
            }
            preview = order.clone();
            press = -1;
            dragging = false;
        }

        @Override
        boolean pressed() {
            return press >= 0;
        }

        // Hit testing
        private int slotAt() {
            for (int s = 0; s < slots; s++) {
                if (cx >= bSlotX(s) && cx < bSlotX(s) + 18 && cy >= bSlotY(s) && cy < bSlotY(s) + 22) {
                    return s;
                }
            }
            return -1;
        }

        @Override
        void input(Input input, int t) {
            if (input == Input.PRESS) {
                int s = slotAt();
                if (s >= 0 && order[s] != null) {
                    press = s;
                    px = cx;
                    py = cy;
                }
            } else if (input == Input.RELEASE) {
                if (dragging) {
                    int id = order[from];
                    order = preview.clone();
                    int s = indexOf(order, id);
                    glides[id].snap(bSlotX(s), bSlotY(s));
                    pops[id] = t;
                }
                press = -1;
                dragging = false;
            }
        }

        @Override
        void move(int t) {
            if (press < 0) {
                return;
            }
            if (!dragging && Math.abs(cx - px) + Math.abs(cy - py) >= 3) {
                dragging = true;
                from = press;
                over = press;
                preview = order.clone();
            }
            if (!dragging) {
                return;
            }
            int s = slotAt();
            if (s < 0 || s == over) {
                return;
            }
            over = s;
            Integer[] next = tabMove(order, from, over);
            int held = order[from];
            for (int slot = 0; slot < next.length; slot++) {
                Integer id = next[slot];
                if (id == null || id == held) {
                    continue;
                }
                int was = indexOf(preview, id);
                if (was == slot) {
                    continue;
                }
                if (was / TabOrder.PER_PAGE == slot / TabOrder.PER_PAGE) {
                    glides[id].to(t, bSlotX(slot), bSlotY(slot));
                } else {
                    glides[id].snap(bSlotX(slot), bSlotY(slot));
                    pops[id] = t;
                }
            }
            preview = next;
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 8, 4, 464, 26);
            ghostTool(g, 12, 7, ToolGlyph.BACK, true);
            g.drawString(font, Component.translatable("creativeretabbed.arranger.title"), 38, 13,
                    GlassSkin.titleTextColor(), GlassSkin.shadow());

            Integer held = dragging ? order[from] : null;
            boolean busy = press >= 0;
            for (int p = 0; p < pages; p++) {
                int x = bCardX(p);
                GlassSkin.panel(g, x, B_TOP, B_CW, B_CH);
                if (dragging && over / TabOrder.PER_PAGE == p) {
                    GlassSkin.outline(g, x, B_TOP, B_CW, B_CH, GlassSkin.accent());
                }
                GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.page", p + 1), x + 6,
                        B_TOP + 5, B_CW - 12, 1f);
                int lineY = B_TOP + 18 + 22 + 2;
                g.fill(x + 6, lineY, x + B_CW - 6, lineY + 1, 0x30FFFFFF);
                for (int i = 0; i < TabOrder.PER_PAGE; i++) {
                    GlassSkin.outline(g, bSlotX(p * TabOrder.PER_PAGE + i), bSlotY(p * TabOrder.PER_PAGE + i), 18, 22, 0x24FFFFFF);
                }
            }

            Integer[] shown = dragging ? preview : order;
            for (int s = 0; s < shown.length; s++) {
                Integer id = shown[s];
                if (id == null) {
                    continue;
                }
                if (id.equals(held)) {
                    placeholder(g, bSlotX(s), bSlotY(s), 18, 22);
                    continue;
                }
                int x = Math.round(glides[id].x(t));
                int y = Math.round(glides[id].y(t));
                float f = progress(t, pops[id], 220);
                boolean hot = !busy && cx >= x && cx < x + 18 && cy >= y && cy < y + 22;
                tabTile(g, icons.get(id), x, y, hot, 0.82f + 0.18f * outBack(f), Math.min(1f, f * 2.5f));
            }

            if (held != null) {
                int x = Math.round(cx - 9);
                int y = Math.round(cy - 11);
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 300f);
                tabTile(g, icons.get(held), x, y, true, 1.06f, 1f);
                GlassSkin.outline(g, x, y, 18, 22, GlassSkin.accent());
                g.pose().popPose();
            }
        }
    }

    // Page board constants
    private static final int P_TOP = 34;
    private static final int P_GAP = 4;
    private static final int P_CW = (464 - 3 * P_GAP) / 4;
    private static final int P_HEAD = 16;
    private static final int P_TW = (P_CW - 12) / 5;
    private static final int P_GRID = P_TOP;
    private static final int[] P_TRASH = {176, 6, 128, 22};

    // Page board helpers
    private static boolean inside(float x, float y, int[] r) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    private record Dying(int x, int y, int t0) {}

    // Page board scene
    private static final class BoardPageScene extends Scene {
        private final List<ItemStack> icons;
        private final int start;
        private final int bottom;
        private final int ch;
        private final int th;
        private final int off;
        private final int iconPx;
        private final List<Integer> pages = new ArrayList<>();
        private final Map<Integer, Glide> glides = new HashMap<>();
        private final Map<Integer, Integer> spawn = new HashMap<>();
        private final List<Dying> dying = new ArrayList<>();
        private int nextId;
        private boolean undo;
        private int press;
        private int from;
        private int over;
        private int trash0;
        private boolean dragging;
        private float px;
        private float py;

        // Construction
        BoardPageScene(List<ItemStack> all) {
            super(5600, 2400, 480);
            start = Mth.clamp((all.size() + TabOrder.PER_PAGE - 1) / TabOrder.PER_PAGE, 1, ArrangerBoard.MAX_PAGES - 1);
            icons = new ArrayList<>(all.subList(0, Math.min(all.size(), start * TabOrder.PER_PAGE)));
            while (icons.size() < start * TabOrder.PER_PAGE) {
                icons.add(null);
            }
            bottom = realH - 6;
            ch = (bottom - P_GRID - 2 * P_GAP) / 3;
            int room = ch - P_HEAD - 5 - 4;
            th = Math.min(P_TW + 4, Math.max(6, room / 2));
            off = Math.max(0, (room - 2 * th) / 2);
            iconPx = Math.max(6, Math.min(16, Math.min(P_TW, th) - 4));
            at(380, 250).go(300, 800, 385, 17, 30).on(900, Input.PRESS)
                    .on(980, Input.RELEASE).go(1300, 1700, cellX(start) + P_CW / 2f, cellY(start) + 8, -30)
                    .on(1800, Input.PRESS).drag(1900, 2700, cellX(0) + P_CW / 2f, cellY(0) + 8, -40)
                    .on(2800, Input.RELEASE).on(3300, Input.PRESS)
                    .drag(3400, 4200, P_TRASH[0] + P_TRASH[2] / 2f, P_TRASH[1] + P_TRASH[3] / 2f, 45)
                    .on(4300, Input.RELEASE).go(4700, 5100, 380, 250, 30);
        }

        // Cell layout
        private int cellX(int i) {
            return 8 + (i % 4) * (P_CW + P_GAP);
        }

        private int cellY(int i) {
            return P_GRID + (i / 4) * (ch + P_GAP);
        }

        private int[] newRect() {
            return new int[] {375, 7, 20, 20};
        }

        @Override
        void init() {
            pages.clear();
            glides.clear();
            spawn.clear();
            dying.clear();
            for (int i = 0; i < start; i++) {
                pages.add(i);
                glides.put(i, new Glide(cellX(i), cellY(i)));
            }
            nextId = start;
            undo = false;
            press = -1;
            dragging = false;
        }

        @Override
        boolean pressed() {
            return press >= 0;
        }

        // Hit testing
        private int headerAt() {
            for (int i = 0; i < pages.size(); i++) {
                if (cx >= cellX(i) && cx < cellX(i) + P_CW && cy >= cellY(i) && cy < cellY(i) + P_HEAD) {
                    return i;
                }
            }
            return -1;
        }

        private int nearest() {
            int best = 0;
            float bestDist = Float.MAX_VALUE;
            for (int i = 0; i < pages.size(); i++) {
                float dx = cellX(i) + P_CW / 2f - cx;
                float dy = cellY(i) + ch / 2f - cy;
                float d = dx * dx + dy * dy;
                if (d < bestDist) {
                    bestDist = d;
                    best = i;
                }
            }
            return best;
        }

        private List<Integer> preview() {
            List<Integer> rest = new ArrayList<>(pages);
            rest.remove(from);
            rest.add(over, null);
            return rest;
        }

        @Override
        void input(Input input, int t) {
            if (input == Input.PRESS) {
                if (inside(cx, cy, newRect()) && pages.size() < ArrangerBoard.MAX_PAGES) {
                    int id = nextId++;
                    pages.add(id);
                    glides.put(id, new Glide(cellX(pages.size() - 1), cellY(pages.size() - 1)));
                    spawn.put(id, t);
                    undo = true;
                    return;
                }
                int h = pages.size() > 1 ? headerAt() : -1;
                if (h >= 0) {
                    press = h;
                    px = cx;
                    py = cy;
                }
            } else if (input == Input.RELEASE) {
                if (dragging) {
                    int moving = pages.get(from);
                    List<Integer> next = preview();
                    if (inside(cx, cy, P_TRASH)) {
                        dying.add(new Dying(Math.round(cx) - 51, Math.round(cy) - 8, t));
                        next.remove(over);
                    } else {
                        next.set(over, moving);
                        glides.get(moving).snap(cellX(over), cellY(over));
                    }
                    pages.clear();
                    pages.addAll(next);
                    for (int i = 0; i < pages.size(); i++) {
                        glides.get(pages.get(i)).to(t, cellX(i), cellY(i));
                    }
                    undo = true;
                }
                press = -1;
                dragging = false;
            }
        }

        @Override
        void move(int t) {
            if (press < 0) {
                return;
            }
            if (!dragging && Math.abs(cx - px) + Math.abs(cy - py) >= 3) {
                dragging = true;
                from = press;
                over = press;
                trash0 = t;
            }
            if (!dragging) {
                return;
            }
            int n = nearest();
            if (n == over) {
                return;
            }
            over = n;
            List<Integer> pv = preview();
            for (int i = 0; i < pv.size(); i++) {
                if (pv.get(i) != null) {
                    glides.get(pv.get(i)).to(t, cellX(i), cellY(i));
                }
            }
        }

        // Card drawing
        private ItemStack tab(int id, int k) {
            return id < start ? icons.get(id * TabOrder.PER_PAGE + k) : null;
        }

        private void card(GuiGraphics g, Font font, int id, int x, int y, int cell, float alpha, boolean head) {
            GlassSkin.panel(g, x, y, P_CW, ch, alpha);
            if (head) {
                g.fill(x + 2, y + 2, x + P_CW - 2, y + P_HEAD - 1, MenuSkin.fade(0x1CFFFFFF, alpha));
            }
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.page", cell + 1), x + 6, y + 5,
                    P_CW - 12, alpha);
            int lineY = y + P_HEAD + off + th + 2;
            g.fill(x + 6, lineY, x + P_CW - 6, lineY + 1, MenuSkin.fade(0x30FFFFFF, alpha));
            int pad = Math.max(3, (P_CW - (5 * P_TW + 4)) / 2);
            boolean idle = press < 0 && !dragging;
            for (int k = 0; k < TabOrder.PER_PAGE; k++) {
                int sx = x + pad + (k % 5) * (P_TW + 1);
                int sy = y + P_HEAD + off + (k / 5) * (th + 5);
                ItemStack stack = tab(id, k);
                if (stack == null) {
                    GlassSkin.outline(g, sx, sy, P_TW, th, MenuSkin.fade(0x24FFFFFF, alpha));
                    continue;
                }
                boolean hot = idle && cx >= sx && cx < sx + P_TW && cy >= sy && cy < sy + th;
                GlassSkin.widgetBox(g, sx, sy, P_TW, th, hot, alpha);
                icon(g, stack, sx + (P_TW - iconPx) / 2f, sy + (th - iconPx) / 2f, iconPx, 1f);
            }
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            GlassSkin.panel(g, 8, 4, 464, 26);
            ghostTool(g, 12, 7, ToolGlyph.BACK, true);
            g.drawString(font, Component.translatable("creativeretabbed.arranger.title"), 38, 13,
                    GlassSkin.titleTextColor(), GlassSkin.shadow());

            if (press < 0 && !dragging && pages.size() < ArrangerBoard.MAX_PAGES && inside(cx, cy, newRect())) {
                g.fill(376, 8, 394, 26, 0x1CFFFFFF);
            }
            ghostTool(g, 375, 7, ToolGlyph.PLUS, pages.size() < ArrangerBoard.MAX_PAGES);
            ghostTool(g, 397, 7, ToolGlyph.UNDO, undo);
            ghostTool(g, 419, 7, ToolGlyph.REDO, false);
            g.fill(443, 10, 444, 24, 0x60FFFFFF);
            ghostTool(g, 448, 7, ToolGlyph.MORE, true);

            for (Dying d : dying) {
                float f = progress(t, d.t0, 160);
                if (f < 1f) {
                    GlassSkin.panel(g, d.x, d.y, P_CW, ch, 1f - outCubic(f));
                }
            }

            boolean idle = press < 0 && !dragging;
            boolean overTrash = dragging && inside(cx, cy, P_TRASH);
            boolean overNew = idle && pages.size() < ArrangerBoard.MAX_PAGES && inside(cx, cy, newRect());
            int headHover = idle && pages.size() > 1 ? headerAt() : -1;
            List<Integer> list = dragging ? preview() : pages;

            clip(g, 0, P_TOP, realW, bottom);
            for (int i = 0; i < list.size(); i++) {
                Integer id = list.get(i);
                if (id == null) {
                    if (!overTrash) {
                        placeholder(g, cellX(i), cellY(i), P_CW, ch);
                    }
                    continue;
                }
                Glide glide = glides.get(id);
                Integer s0 = spawn.get(id);
                float alpha = s0 == null ? 1f : outCubic(progress(t, s0, 160));
                card(g, font, id, Math.round(glide.x(t)), Math.round(glide.y(t)), i, alpha, i == headHover);
            }
            g.disableScissor();

            if (dragging) {
                drawTrash(g, font, t, overTrash);
                drawFloating(g, font, overTrash);
            } else if (overNew) {
                tooltip(g, font, Component.translatable("creativeretabbed.board.newPage"), Math.round(cx),
                        Math.round(cy), realW);
            }
        }

        // Trash and floating card
        private void drawTrash(GuiGraphics g, Font font, int t, boolean overTrash) {
            int[] r = P_TRASH;
            float a = outCubic(progress(t, trash0, 160));
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 300f);
            g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1,
                    MenuSkin.fade(overTrash ? 0xC0601818 : 0xB0201010, a));
            dashed(g, r[0], r[1], r[2], r[3], MenuSkin.fade(overTrash ? 0xFFFF6060 : 0xA0FF8080, a), 3, 6);
            Component label = Component.translatable("creativeretabbed.board.removePage");
            int tw = ToolGlyph.TRASH.width() + 5 + font.width(label);
            int sx = r[0] + (r[2] - tw) / 2;
            int cyMid = r[1] + r[3] / 2;
            int color = MenuSkin.fade(WHITE, a);
            ToolGlyph.TRASH.draw(g, sx, cyMid - ToolGlyph.TRASH.height() / 2, color, GlassSkin.shadow());
            g.drawString(font, label, sx + ToolGlyph.TRASH.width() + 5, cyMid - 4, color, GlassSkin.shadow());
            g.pose().popPose();
        }

        private void drawFloating(GuiGraphics g, Font font, boolean overTrash) {
            int id = pages.get(from);
            int w = 5 * 18 + 12;
            int h = 16 + 2 * 18 + 6;
            int x = Math.round(cx) - w / 2;
            int y = Math.round(cy) - 8;
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 300f);
            g.fill(x, y, x + w, y + h, overTrash ? 0xE0401010 : 0xE0101010);
            GlassSkin.outline(g, x, y, w, h, overTrash ? 0xFFFF6060 : GlassSkin.accent());
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.page", from + 1), x + 4, y + 4,
                    w - 8, 1f);
            for (int k = 0; k < TabOrder.PER_PAGE; k++) {
                int sx = x + 6 + (k % 5) * 18;
                int sy = y + 16 + (k / 5) * 18;
                GlassSkin.outline(g, sx, sy, 18, 18, 0x30FFFFFF);
                icon(g, tab(id, k), sx + 1, sy + 1, 16, 1f);
            }
            g.pose().popPose();
        }
    }

    // Editor mirror constants
    private static final int E_W = 340;
    private static final int E_H = 274;
    private static final String FALLBACK_ART = "res:creativeretabbed:textures/banner/create1.png";
    private static final ResourceLocation FALLBACK_TAB = ResourceLocation.fromNamespaceAndPath("create", "base");
    private static final int[][] PALETTES = {
            {0xFFF0B347, 0xFFD0572F, 0xFF6B2A3A},
            {0xFF5FD3C4, 0xFF2B7A9E, 0xFF1D3557},
            {0xFFB5D96A, 0xFF5E9E3A, 0xFF2E5226},
            {0xFFD8A6FF, 0xFF8A3FCF, 0xFF3C096C},
            {0xFFFFE08A, 0xFFF29C4B, 0xFFE0533A},
            {0xFFE9967A, 0xFF8FBC9F, 0xFF3D405B},
            {0xFF7CF2C8, 0xFF1C9CB8, 0xFF0B3D52}};

    // Mod art picking
    private record ModArt(ResourceLocation tab, Component name, List<String> pool) {}

    private static List<ModArt> modArts;
    private static List<ModBannerCatalog.ModEntry> artCatalog;

    private static List<ModArt> modArts() {
        List<ModBannerCatalog.ModEntry> catalog = ModBannerCatalog.entries();
        if (modArts == null || artCatalog != catalog) {
            List<ModArt> out = new ArrayList<>();
            for (ModBannerCatalog.ModEntry mod : catalog) {
                for (ModBannerCatalog.TabEntry tab : mod.tabs()) {
                    List<String> pool = BannerPools.poolFor(tab.id());
                    if (!pool.isEmpty()) {
                        out.add(new ModArt(tab.id(), Component.literal(tab.label()), pool));
                        break;
                    }
                }
            }
            modArts = out;
            artCatalog = catalog;
        }
        return modArts;
    }

    private static List<ModArt> pickMods(int count, int minPool) {
        List<ModArt> all = new ArrayList<>(modArts());
        java.util.Collections.shuffle(all, ThreadLocalRandom.current());
        List<ModArt> out = new ArrayList<>();
        for (int pass = 0; pass < 2 && out.size() < count; pass++) {
            for (ModArt art : all) {
                if (out.size() >= count) {
                    break;
                }
                if (out.contains(art) || (pass == 0 && art.pool().size() < minPool)) {
                    continue;
                }
                if (BannerTextures.resolve(art.pool().get(0)) != null) {
                    out.add(art);
                }
            }
        }
        if (out.isEmpty()) {
            out.add(new ModArt(FALLBACK_TAB, EXAMPLE_TAB, List.of(FALLBACK_ART)));
        }
        return out;
    }

    private static ModArt pickMod() {
        return pickMods(1, 1).get(0);
    }

    private static ModArt pickGalleryMod() {
        return pickMods(1, 2).get(0);
    }

    // Editor helpers
    private static LayerEditorScreen editor(ModArt art) {
        return LayerEditorScreen.mirror(art.tab(), art.name(), art.pool().get(0), E_W, E_H);
    }

    private static int[] randomPalette() {
        int[] base = PALETTES[ThreadLocalRandom.current().nextInt(PALETTES.length)];
        if (ThreadLocalRandom.current().nextBoolean()) {
            return new int[] {base[2], base[1], base[0]};
        }
        return base.clone();
    }

    private static int hsv(float hue, float sat, float val) {
        return 0xFF000000 | Mth.hsvToRgb(((hue % 360f) + 360f) % 360f / 360f, sat, val);
    }

    // Mirror scene for real screens
    private abstract static class MirrorScene<S extends Screen> extends Scene {

        // State
        final int ox;
        final int oy;
        S ed;
        int now;
        int pressAt = -10000;
        boolean down;
        float lastX;
        float lastY;

        // Construction
        MirrorScene(int period, int still, int realW, int ox, int oy) {
            super(period, still, realW);
            this.ox = ox;
            this.oy = oy;
        }

        // Setup
        @Override
        final void init() {
            now = 0;
            pressAt = -10000;
            down = false;
            clearScript();
            at(-200, -200);
            TourMirror.begin();
            try {
                ed = build();
                plan();
            } catch (RuntimeException e) {
                ed = null;
                ReTabbed.LOGGER.warn("[CRT] tour diagram could not build its screen", e);
            } finally {
                TourMirror.end();
            }
            lastX = ex();
            lastY = ey();
        }

        // Hooks for subclasses
        abstract S build();

        void clock(S view, int t) {}

        void backdrop(GuiGraphics g) {}

        void plan() {}

        // Script helpers
        MirrorScene<S> start(float x, float y) {
            at(x - ox, y - oy);
            return this;
        }

        MirrorScene<S> start(MenuTour.Rect r, float fx, float fy) {
            return r == null ? this : start(r.x() + r.w() * fx, r.y() + r.h() * fy);
        }

        MirrorScene<S> walk(int t0, int t1, float x, float y) {
            go(t0, t1, x - ox, y - oy, 8f);
            return this;
        }

        MirrorScene<S> walk(int t0, int t1, MenuTour.Rect r, float fx, float fy) {
            return r == null ? this : walk(t0, t1, r.x() + r.w() * fx, r.y() + r.h() * fy);
        }

        MirrorScene<S> pull(int t0, int t1, float x, float y) {
            drag(t0, t1, x - ox, y - oy, 0f);
            return this;
        }

        MirrorScene<S> pull(int t0, int t1, MenuTour.Rect r, float fx, float fy) {
            return r == null ? this : pull(t0, t1, r.x() + r.w() * fx, r.y() + r.h() * fy);
        }

        MirrorScene<S> click(int t) {
            on(t, Input.PRESS);
            on(t + 90, Input.RELEASE);
            return this;
        }

        MirrorScene<S> act(int t, Input input) {
            on(t, input);
            return this;
        }

        // Pointer position
        float ex() {
            return cx + ox;
        }

        float ey() {
            return cy + oy;
        }

        // Input
        @Override
        void input(Input input, int t) {
            now = t;
            if (ed == null) {
                return;
            }
            TourMirror.begin();
            try {
                switch (input) {
                    case PRESS -> {
                        pressAt = t;
                        down = true;
                        ed.mouseClicked(ex(), ey(), 0);
                    }
                    case RELEASE -> {
                        down = false;
                        ed.mouseReleased(ex(), ey(), 0);
                    }
                    case RIGHT -> {
                        pressAt = t;
                        ed.mouseClicked(ex(), ey(), 1);
                        ed.mouseReleased(ex(), ey(), 1);
                    }
                    default -> { }
                }
            } finally {
                TourMirror.end();
            }
        }

        // Dragging
        @Override
        void move(int t) {
            now = t;
            float x = ex();
            float y = ey();
            if (down && ed != null && (x != lastX || y != lastY)) {
                TourMirror.begin();
                try {
                    ed.mouseDragged(x, y, 0, x - lastX, y - lastY);
                } finally {
                    TourMirror.end();
                }
            }
            lastX = x;
            lastY = y;
        }

        @Override
        boolean pressed() {
            return down || (now >= pressAt && now - pressAt < 140);
        }

        S shown(int t) {
            return ed;
        }

        // Painting
        @Override
        void paint(GuiGraphics g, Font font, int t) {
            now = t;
            S view = shown(t);
            if (view == null) {
                return;
            }
            g.pose().pushPose();
            g.pose().translate(-ox, -oy, 0f);
            backdrop(g);
            int mx = Math.round(ex());
            int my = Math.round(ey());
            TourMirror.takeTooltip();
            TourMirror.begin();
            try {
                clock(view, t);
                view.render(g, mx, my, 0f);
            } finally {
                TourMirror.end();
            }
            List<FormattedCharSequence> tip = TourMirror.takeTooltip();
            if (tip != null && mx > -100) {
                g.renderTooltip(font, tip, mx, my);
            }
            g.pose().popPose();
        }
    }

    // Editor scene base
    private abstract static class EditorScene extends MirrorScene<LayerEditorScreen> {
        EditorScene(int period, int still, int realW, int ox, int oy) {
            super(period, still, realW, ox, oy);
        }

        @Override
        void clock(LayerEditorScreen view, int t) {
            view.mirrorClock(t);
        }
    }

    // Looks scene
    private static final class LooksScene extends EditorScene {
        private static final int STEP_MS = 1100;
        private ResourceLocation last;

        LooksScene() {
            super(STEP_MS, STEP_MS / 2, 200, 70, 0);
            fades = false;
        }

        @Override
        LayerEditorScreen build() {
            ModArt pick = null;
            for (ModArt art : pickMods(2, 1)) {
                if (pick == null || pick.tab().equals(last)) {
                    pick = art;
                }
            }
            last = pick.tab();
            return editor(pick);
        }
    }

    // Switch scene
    private static final class SwitchScene extends EditorScene {
        SwitchScene() {
            super(5800, 1600, 240, 6, 20);
        }

        @Override
        LayerEditorScreen build() {
            return editor(pickMod());
        }

        @Override
        void plan() {
            LayerEditorScreen probe = LayerEditorScreen.mirror(FALLBACK_TAB, EXAMPLE_TAB, null,
                    E_W, E_H);
            probe.mirrorFill(LayerDraft.Fill.SOLID);
            MenuTour.Rect image = probe.mirrorPart(LayerEditorScreen.Part.IMAGE);
            start(200, 150).walk(400, 950, ed.mirrorPart(LayerEditorScreen.Part.COLOR), 0.5f, 0.5f).click(1100)
                    .walk(2300, 2850, image, 0.5f, 0.5f).click(3000)
                    .walk(4400, 4950, 200, 150);
        }
    }

    // Image scene
    private static final class ImageScene extends EditorScene {
        ImageScene() {
            super(6200, 1800, 260, 4, 18);
        }

        private ModArt art;

        @Override
        LayerEditorScreen build() {
            art = pickGalleryMod();
            return editor(art);
        }

        @Override
        void plan() {
            int cells = ed.mirrorGallerySize();
            MenuTour.Rect second = ed.mirrorGalleryCell(Math.min(1, cells - 1));
            LayerEditorScreen probe = editor(art);
            if (second != null) {
                float px = second.x() + second.w() * 0.6f;
                float py = second.y() + second.h() * 0.5f;
                probe.mouseClicked(px, py, 0);
                probe.mouseReleased(px, py, 0);
            }
            MenuTour.Rect first = probe.mirrorGalleryCell(0);
            start(220, 110).walk(400, 950, second, 0.6f, 0.5f).click(1100)
                    .walk(2100, 2600, first, 0.4f, 0.5f).click(2750)
                    .walk(3700, 4200, ed.mirrorPart(LayerEditorScreen.Part.IMAGE), 0.5f, 0.5f)
                    .walk(5300, 5800, 220, 110);
        }
    }

    // Color scene
    private static final class ColorScene extends EditorScene {
        ColorScene() {
            super(6800, 2900, 320, 10, 24);
        }

        @Override
        LayerEditorScreen build() {
            LayerEditorScreen view = editor(pickMod());
            view.mirrorFill(LayerDraft.Fill.SOLID);
            view.mirrorColor(hsv(175f, 0.55f, 0.6f));
            return view;
        }

        @Override
        void plan() {
            MenuTour.Rect hue = ed.mirrorPart(LayerEditorScreen.Part.HUE);
            MenuTour.Rect sv = ed.mirrorPart(LayerEditorScreen.Part.SV);
            start(200, 150).walk(400, 950, hue, 175f / 360f, 0.5f).act(1050, Input.PRESS)
                    .pull(1150, 2350, hue, 20f / 360f, 0.5f).act(2450, Input.RELEASE)
                    .walk(2800, 3300, sv, 0.85f, 0.3f).click(3450)
                    .walk(4100, 4600, sv, 0.4f, 0.7f).click(4750)
                    .walk(5800, 6300, 200, 150);
        }
    }

    // Ramp scene
    private static final class RampScene extends EditorScene {
        RampScene() {
            super(8400, 4600, 320, 10, 24);
        }

        @Override
        LayerEditorScreen build() {
            int[] palette = randomPalette();
            LayerEditorScreen view = editor(pickMod());
            view.mirrorFill(LayerDraft.Fill.SOLID);
            view.mirrorStops(palette[0], palette[2]);
            return view;
        }

        @Override
        void plan() {
            LayerEditorScreen probe = LayerEditorScreen.mirror(FALLBACK_TAB, EXAMPLE_TAB, null,
                    E_W, E_H);
            probe.mirrorFill(LayerDraft.Fill.GRADIENT);
            MenuTour.Rect ramp = probe.mirrorPart(LayerEditorScreen.Part.RAMP);
            MenuTour.Rect hue = probe.mirrorPart(LayerEditorScreen.Part.HUE);
            if (ramp == null) {
                start(220, 160);
                return;
            }
            float barY = ramp.y() + 4;
            float markY = ramp.y() + 13;
            start(220, 160).walk(300, 800, ed.mirrorPart(LayerEditorScreen.Part.GRADIENT), 0.5f, 0.5f).click(950)
                    .walk(1400, 1900, ramp.x() + ramp.w() * 0.5f, barY).click(2050)
                    .walk(2400, 2900, hue, 30f / 360f, 0.5f).act(3000, Input.PRESS)
                    .pull(3100, 4000, hue, 215f / 360f, 0.5f).act(4100, Input.RELEASE)
                    .walk(4400, 4900, ramp.x() + ramp.w() * 0.5f, markY).act(5000, Input.PRESS)
                    .pull(5100, 5800, ramp.x() + ramp.w() * 0.78f, markY).act(5900, Input.RELEASE)
                    .act(6500, Input.RIGHT)
                    .walk(7200, 7700, 220, 160);
        }
    }

    // Pick scene
    private static final class PickScene extends EditorScene {
        PickScene() {
            super(7000, 3000, 208, 66, 0);
        }

        @Override
        LayerEditorScreen build() {
            LayerEditorScreen view = editor(pickMod());
            view.mirrorBox();
            return view;
        }

        @Override
        void plan() {
            MenuTour.Rect text = ed.mirrorLayerRect(LayerDraft.Kind.TEXT);
            MenuTour.Rect box = ed.mirrorLayerRect(LayerDraft.Kind.BOX);
            MenuTour.Rect menu = ed.mirrorPart(LayerEditorScreen.Part.MENU);
            start(250, 100).walk(500, 1500, text, 0.4f, 0.5f).click(1650);
            if (box != null) {
                walk(2200, 2800, box.x() + 2, box.y() + 2).click(2950);
            }
            if (menu != null) {
                float first = menu.y() + menu.h() + 12;
                walk(3600, 4200, menu.x() + menu.w() - 7, menu.y() + menu.h() / 2f).click(4350)
                        .walk(4800, 5300, menu.x() + menu.w() / 2f, first).click(5500);
            }
            walk(6100, 6600, 250, 100);
        }
    }

    // Title tools scene
    private static final class ToolsScene extends EditorScene {
        private static final LayerEditorScreen.Part[] PARTS = {LayerEditorScreen.Part.COPY,
                LayerEditorScreen.Part.PASTE, LayerEditorScreen.Part.UNDO, LayerEditorScreen.Part.REDO,
                LayerEditorScreen.Part.MORE};
        private static final String[] TIPS = {"creativeretabbed.banner.style.copy",
                "creativeretabbed.banner.style.paste", "creativeretabbed.undo.tooltip",
                "creativeretabbed.redo.tooltip", "creativeretabbed.tabs.more"};
        private static final int STEP_MS = 1200;

        ToolsScene() {
            super(8600, 3300, 220, 120, 0);
        }

        @Override
        LayerEditorScreen build() {
            return editor(pickMod());
        }

        @Override
        void plan() {
            start(230, 100);
            for (int i = 0; i < PARTS.length; i++) {
                int t = 300 + i * STEP_MS;
                walk(t, t + 500, ed.mirrorPart(PARTS[i]), 0.5f, 0.5f);
            }
            int more = 300 + (PARTS.length - 1) * STEP_MS;
            click(more + 800).walk(7600, 8200, 230, 100);
        }

        @Override
        void paint(GuiGraphics g, Font font, int t) {
            super.paint(g, font, t);
            for (int i = 0; i < PARTS.length; i++) {
                MenuTour.Rect r = ed == null ? null : ed.mirrorPart(PARTS[i]);
                boolean opened = i == PARTS.length - 1 && t > 300 + i * STEP_MS + 800;
                if (r != null && !opened && r.contains(ex(), ey())) {
                    tooltip(g, font, Component.translatable(TIPS[i]), Math.round(cx), Math.round(cy) + 24, realW);
                }
            }
        }
    }

    // Add section constants
    private static final int A_W = 300;
    private static final int A_H = 250;

    // Add section scene base
    private abstract static class AddSectionScene extends MirrorScene<AddSectionScreen> {
        AddSectionScene(int period, int still) {
            super(period, still, A_W, 0, 0);
        }

        @Override
        AddSectionScreen build() {
            return AddSectionScreen.mirror(A_W, A_H);
        }

        @Override
        void backdrop(GuiGraphics g) {
            GlassSkin.panel(g, 0, 0, A_W, A_H);
        }
    }

    // Add pick scene
    private static final class AddPickScene extends AddSectionScene {
        AddPickScene() {
            super(4800, 3000);
        }

        @Override
        void plan() {
            start(250, 175).walk(400, 950, ed.mirrorRow(1), 0.35f, 0.5f).click(1100)
                    .walk(2000, 2500, ed.mirrorRow(3), 0.35f, 0.5f).click(2650)
                    .walk(3700, 4200, 250, 175);
        }
    }

    // Add hub scene
    private static final class AddHubScene extends AddSectionScene {
        AddHubScene() {
            super(5200, 1500);
        }

        @Override
        void plan() {
            MenuTour.Rect hub = ed.mirrorPart(AddSectionScreen.Part.HUB);
            if (hub == null) {
                start(150, 160);
                return;
            }
            start(150, 160).walk(400, 900, hub, 0.5f, 0.5f).click(1050).click(2000)
                    .act(3000, Input.RIGHT)
                    .walk(4100, 4600, 150, 160);
        }
    }

    // Add mode scene
    private static final class AddModeScene extends AddSectionScene {
        AddModeScene() {
            super(4800, 2000);
        }

        @Override
        void plan() {
            MenuTour.Rect mode = ed.mirrorPart(AddSectionScreen.Part.MODE);
            start(150, 160).walk(400, 900, mode, 0.5f, 0.5f).click(1050).click(2900)
                    .walk(3700, 4200, 150, 160);
        }
    }
}
