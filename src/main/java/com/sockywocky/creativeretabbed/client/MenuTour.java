package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class MenuTour {

    // Page kinds
    enum Kind { ASK, PLAIN, LAST, TRY }

    enum Spot {
        SETTINGS_ARROW(Config.Tour.MENU),
        STUDIO_ARROW(Config.Tour.MENU),
        EDIT_BANNER(Config.Tour.MENU),
        ADD_SECTION(Config.Tour.MENU),
        STUDIO_TAB(Config.Tour.STUDIO),
        ARRANGER(Config.Tour.STUDIO),
        LAYER_MENU(Config.Tour.BANNER);

        final Config.Tour tour;

        Spot(Config.Tour tour) {
            this.tour = tour;
        }
    }

    // Pending hint pulses for a tour
    private record Hint(long start, EnumSet<Spot> left) {
    }

    enum Pic { NONE, LIST, SECTION, ADD, ARRANGE, BOARD_MOVE, BOARD_PAGE, LOOKS, SWITCH, IMAGE, COLOR, RAMP, PICK, ADD_PICK, ADD_HUB, ADD_MODE, TOOLS, CLICKS,
            MOVE, NAME, STUDIO_OPEN }

    // Screen rectangle
    record Rect(int x, int y, int w, int h) {

        // Factories
        static Rect of(int[] b) {
            return b == null ? null : new Rect(b[0], b[1], b[2], b[3]);
        }

        static Rect of(AbstractWidget widget) {
            return widget == null || !widget.visible
                    ? null : new Rect(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
        }

        // Geometry
        Rect union(Rect other) {
            if (other == null) {
                return this;
            }
            int left = Math.min(x, other.x);
            int top = Math.min(y, other.y);
            int right = Math.max(x + w, other.x + other.w);
            int bottom = Math.max(y + h, other.y + other.h);
            return new Rect(left, top, right - left, bottom - top);
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    static final class Page {

        // State
        private final String key;
        private final Kind kind;
        private Supplier<Rect> target = () -> null;
        private Supplier<Rect> anchor;
        private boolean above;
        private Pic pic = Pic.NONE;
        private Supplier<Object> picData = () -> null;
        private String extraKey;
        private String extraTag;
        private Supplier<Object> extraArg;
        private BooleanSupplier when = () -> true;
        private Runnable onEnter;

        // Construction
        Page(String key, Kind kind) {
            this.key = key;
            this.kind = kind;
        }

        // Builder settings
        Page target(Supplier<Rect> value) {
            this.target = value;
            return this;
        }

        Page anchor(Supplier<Rect> value) {
            this.anchor = value;
            return this;
        }

        Page above() {
            this.above = true;
            return this;
        }

        Page pic(Pic value) {
            this.pic = value;
            return this;
        }

        Page pic(Pic value, Supplier<Object> data) {
            this.pic = value;
            this.picData = data;
            return this;
        }

        Page extra(String key, String tag, Supplier<Object> arg) {
            this.extraKey = key;
            this.extraTag = tag;
            this.extraArg = arg;
            return this;
        }

        Page when(BooleanSupplier value) {
            this.when = value;
            return this;
        }

        Page onEnter(Runnable value) {
            this.onEnter = value;
            return this;
        }
    }

    private enum Side { BELOW, ABOVE, RIGHT, LEFT }

    private record Layout(Rect box, Rect target, Side side, int tail, boolean modal, Rect skip,
            List<FormattedCharSequence> heading, String count, List<FormattedCharSequence> lines,
            List<List<String>> keys,
            int textX, int textTop, Pic pic, int picW, int picH, boolean tryLine, float alpha) {

        // Hit testing
        boolean covers(double px, double py) {
            if (modal || box.contains(px, py)) {
                return true;
            }
            if (side == null) {
                return false;
            }
            boolean vertical = side == Side.BELOW || side == Side.ABOVE;
            double along = vertical ? px : py;
            double across = vertical ? py : px;
            int start = switch (side) {
                case BELOW -> box.y() - TAIL_H;
                case ABOVE -> box.y() + box.h();
                case RIGHT -> box.x() - TAIL_H;
                case LEFT -> box.x() + box.w();
            };
            return along >= tail - TAIL_HALF && along < tail + TAIL_HALF && across >= start && across < start + TAIL_H;
        }
    }

    // Constants
    private static final String KEY = ReTabbed.MODID + ".tour.";
    private static final long DRAWN_WINDOW_MS = 250;
    private static long drawnAt;
    private static final float Z = 360f;
    private static final int W = 168;
    private static final int W_MODAL = 210;
    private static final int W_PIC = 220;
    private static final int W_SCREEN = 228;
    private static final int PAD = 7;
    private static final int TOP = 6;
    private static final int BOTTOM = 6;
    private static final int HEAD_H = 9;
    private static final int HEAD_GAP = 3;
    private static final int LINE_H = 10;
    private static final int FOOT_GAP = 6;
    private static final int TRY_GAP = 3;
    private static final int BUTTON_H = 14;
    private static final int BUTTON_GAP = 3;
    private static final int PIC_H = TourPics.H;
    private static final int PIC_GAP = 7;
    private static final int TAIL_H = 4;
    private static final int TAIL_HALF = 4;
    private static final int DIM = 0x80000000;
    private static final int TAIL_FILL = 0xFF101010;
    private static final long SLIDE_MS = 320;
    private static final int SLIDE_PX = 10;
    private static final long ADVANCE_MS = 650;
    private static final long PULSE_MS = 1800;

    // Shared hint state
    private static final Map<Config.Tour, Hint> hints = new EnumMap<>(Config.Tour.class);
    private static Config.Tour keepOnLeave;
    private static int generation;
    private static boolean suppressed;
    private static Config.Tour testing;

    // Instance state
    private final Config.Tour tour;
    private final BooleanSupplier ready;
    private Config.Tour parent;
    private final List<Page> pages = new ArrayList<>();
    private boolean checked;
    private int checkedGeneration;
    private boolean skipAsk;
    private boolean testRun;
    private int page = -1;
    private long enteredAt;
    private long advanceAt;
    private Layout layout;
    private GlassButton primary;
    private GlassButton secondary;
    private int builtFor = -1;

    // Construction
    MenuTour(Config.Tour tour, BooleanSupplier ready) {
        this.tour = tour;
        this.ready = ready;
    }

    MenuTour after(Config.Tour value) {
        this.parent = value;
        return this;
    }

    // Lifecycle
    void dismiss() {
        if (page < 0) {
            return;
        }
        page = -1;
        layout = null;
        primary = null;
        secondary = null;
        save(Config.TourState.NEW);
        endTest();
        checked = false;
    }

    boolean running() {
        return page >= 0;
    }

    // Building pages
    MenuTour add(Page value) {
        pages.add(value);
        return this;
    }

    static Page page(String key, Kind kind) {
        return new Page(key, kind);
    }

    // Hint pulses
    static float hintPulse(Spot spot) {
        if (TourMirror.active()) {
            return 0f;
        }
        Hint hint = hints.get(spot.tour);
        if (hint == null || !hint.left().contains(spot)) {
            return 0f;
        }
        return pulse(hint.start());
    }

    static float pulse(long start, int times) {
        return System.currentTimeMillis() - start < times * PULSE_MS ? pulse(start) : 0f;
    }

    static float pulse(long start) {
        if (!Config.ANIM_ENABLED.get()) {
            return 0.7f;
        }
        double phase = ((System.currentTimeMillis() - start) % PULSE_MS) / (double) PULSE_MS;
        return (float) (0.5 - 0.5 * Math.cos(phase * Math.PI * 2));
    }

    static void pulseOutline(GuiGraphics g, Rect target, float pulse) {
        if (target != null && pulse > 0f) {
            GlassSkin.outline(g, target.x() - 1, target.y() - 1, target.w() + 2, target.h() + 2,
                    GlassSkin.accentBright(Math.round(255 * pulse)));
        }
    }

    // Suppressing and clearing hints
    static void suppress() {
        suppressed = true;
    }

    static void used(Spot spot) {
        used(spot, true);
    }

    static void used(Spot spot, boolean leaving) {
        if (TourMirror.active()) {
            return;
        }
        Hint hint = hints.get(spot.tour);
        if (hint == null || !hint.left().remove(spot)) {
            return;
        }
        if (hint.left().isEmpty()) {
            hints.remove(spot.tour);
        } else if (leaving) {
            keepOnLeave = spot.tour;
        }
    }

    static void leave(Config.Tour which) {
        if (keepOnLeave == which) {
            keepOnLeave = null;
            return;
        }
        if (!TextEditorOverlay.editing()) {
            hints.remove(which);
        }
    }

    static void replayAll() {
        hints.clear();
        keepOnLeave = null;
        generation++;
        Config.resetTours();
    }

    // Dev runs
    static void test(Config.Tour which) {
        testing = which;
    }

    private void save(Config.TourState state) {
        if (!testRun) {
            Config.setTourState(tour, state);
        }
    }

    private void endTest() {
        if (testRun) {
            testRun = false;
            testing = null;
        }
    }

    // Replaying from the menu
    void replay() {
        hints.remove(tour);
        Config.setTourState(tour, Config.TourState.YES);
        checked = true;
        checkedGeneration = generation;
        skipAsk = true;
        int start = nextShown(firstContent(), 1);
        if (start >= 0) {
            enter(start);
        }
    }

    // Closing
    void close() {
        if (TextEditorOverlay.editing()) {
            return;
        }
        page = -1;
        layout = null;
        primary = null;
        secondary = null;
        endTest();
    }

    boolean covers(double mouseX, double mouseY) {
        return layout != null && layout.covers(mouseX, mouseY);
    }

    boolean blocksTyping() {
        return layout != null && layout.modal();
    }

    void itemAdded() {
        if (page >= 0 && kindAt(page) == Kind.TRY && advanceAt == 0L) {
            advanceAt = System.currentTimeMillis() + ADVANCE_MS;
        }
    }

    // Start and page navigation
    private void maybeStart() {
        if (testing != null) {
            if (testing == tour && !testRun && page < 0 && ready.getAsBoolean()) {
                testRun = true;
                skipAsk = false;
                checked = true;
                checkedGeneration = generation;
                int first = nextShown(0, 1);
                if (first < 0) {
                    endTest();
                } else {
                    enter(first);
                }
            }
            return;
        }
        if (suppressed || (checked && checkedGeneration == generation) || page >= 0 || pages.isEmpty()
                || !ready.getAsBoolean()) {
            return;
        }
        checked = true;
        checkedGeneration = generation;
        if (Config.tourState(tour) != Config.TourState.NEW) {
            return;
        }
        if (parent != null && Config.tourState(parent) != Config.TourState.YES) {
            return;
        }
        int start = nextShown(0, 1);
        if (start < 0) {
            return;
        }
        if ((tour == Config.Tour.EDITOR || tour == Config.Tour.ARRANGER)
                && Config.tourState(Config.Tour.STUDIO) == Config.TourState.NO) {
            return;
        }
        boolean ask = pages.get(0).kind == Kind.ASK;
        skipAsk = ask && (tour == Config.Tour.STUDIO || tour == Config.Tour.BANNER
                || tour == Config.Tour.ADD_SECTION)
                && Config.tourState(Config.Tour.MENU) == Config.TourState.YES;
        if (!ask || skipAsk) {
            Config.setTourState(tour, Config.TourState.YES);
        }
        enter(start);
    }

    private boolean shown(int index) {
        return pages.get(index).when.getAsBoolean();
    }

    private int nextShown(int from, int step) {
        for (int i = from; i >= 0 && i < pages.size(); i += step) {
            if (shown(i)) {
                return i;
            }
        }
        return -1;
    }

    private Kind kindAt(int index) {
        Kind kind = pages.get(index).kind;
        if (kind == Kind.ASK && skipAsk) {
            kind = Kind.PLAIN;
        }
        if (kind == Kind.PLAIN && nextShown(index + 1, 1) < 0) {
            kind = Kind.LAST;
        }
        return kind;
    }

    private boolean modalAt(int index) {
        return pages.get(index).kind == Kind.ASK;
    }

    private int firstContent() {
        int first = nextShown(pages.get(0).kind == Kind.ASK ? 1 : 0, 1);
        return first < 0 ? pages.size() : first;
    }

    private void enter(int index) {
        page = index;
        enteredAt = System.currentTimeMillis();
        advanceAt = 0L;
        builtFor = -1;
        Runnable onEnter = pages.get(index).onEnter;
        if (onEnter != null) {
            onEnter.run();
        }
    }

    private void go(int delta) {
        int next = nextShown(page + delta, delta < 0 ? -1 : 1);
        if (next < 0 && delta < 0) {
            return;
        }
        if (next < 0) {
            finish();
            return;
        }
        enter(next);
    }

    private void accept() {
        save(Config.TourState.YES);
        go(1);
    }

    private void decline() {
        save(Config.TourState.NO);
        finish();
    }

    // Finishing
    private void finish() {
        if (page >= 0 && kindAt(page) == Kind.ASK) {
            save(Config.TourState.NO);
        }
        endTest();
        page = -1;
        layout = null;
        primary = null;
        secondary = null;
        EnumSet<Spot> spots = EnumSet.noneOf(Spot.class);
        for (Spot spot : Spot.values()) {
            if (spot.tour == tour) {
                spots.add(spot);
            }
        }
        if (!spots.isEmpty()) {
            hints.put(tour, new Hint(System.currentTimeMillis(), spots));
        }
    }

    // Input
    boolean keyPressed(int keyCode) {
        if (layout == null) {
            return false;
        }
        if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
            return layout.modal();
        }
        finish();
        return true;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        Layout current = layout;
        if (current == null || !current.covers(mouseX, mouseY)) {
            return false;
        }
        if (button == 0) {
            if (primary != null && primary.mouseClicked(mouseX, mouseY, 0)) {
                return true;
            }
            if (secondary != null && secondary.mouseClicked(mouseX, mouseY, 0)) {
                return true;
            }
            if (current.skip() != null && current.skip().contains(mouseX, mouseY)) {
                Feedback.click();
                finish();
            }
        }
        return true;
    }

    public static void scrolled(double amount) {
        if (System.currentTimeMillis() - drawnAt < DRAWN_WINDOW_MS) {
            GlassDropdown.pushSweep(amount);
        }
    }

    // Rendering
    void render(GuiGraphics g, Font font, int screenW, int screenH, int mouseX, int mouseY) {
        maybeStart();
        if (page < 0 || !ready.getAsBoolean()) {
            layout = null;
            return;
        }
        if (advanceAt != 0L && System.currentTimeMillis() >= advanceAt) {
            go(1);
            if (page < 0) {
                return;
            }
        }
        layout = layout(font, screenW, screenH);
        Layout l = layout;
        drawnAt = System.currentTimeMillis();
        g.pose().pushPose();
        g.pose().translate(0f, 0f, Z);
        g.setColor(1f, 1f, 1f, l.alpha());
        if (l.modal()) {
            g.fill(0, 0, screenW, screenH, DIM);
        }
        if (l.target() != null) {
            Rect t = l.target();
            GlassDropdown.outline(g, t.x() - 1, t.y() - 1, t.w() + 2, t.h() + 2, TourAccent.outline(tour));
        }
        Rect b = l.box();
        if (l.modal()) {
            TextProbe.occlude(0, 0, screenW, screenH, g.pose().last().pose());
        } else {
            TextProbe.occlude(b.x(), b.y(), b.w(), b.h(), g.pose().last().pose());
        }
        frame(g, b.x(), b.y(), b.w(), b.h(), l.side(), l.tail(), TourAccent.edge(tour));
        if (l.pic() != Pic.NONE) {
            TourPics.draw(g, font, l.pic(), pages.get(page).picData.get(), b.x() + (b.w() - l.picW()) / 2,
                    b.y() + TOP, l.picW(), l.picH(), System.currentTimeMillis() - enteredAt);
            g.setColor(1f, 1f, 1f, l.alpha());
        }
        int textX = b.x() + l.textX();
        int y = b.y() + l.textTop();
        if (!l.count().isEmpty()) {
            int countX = b.x() + b.w() - PAD - font.width(l.count());
            TextProbe.recordAs(font, KEY + "count", l.count(), countX, y, g.pose().last().pose());
            g.drawString(font, l.count(), countX, y, GlassSkin.bodyTextColor(), GlassSkin.shadow());
        }
        for (FormattedCharSequence line : l.heading()) {
            g.drawString(font, line, textX, y, GlassSkin.headingColor(), GlassSkin.shadow());
            y += LINE_H;
        }
        y += HEAD_H - LINE_H + HEAD_GAP;
        for (int i = 0; i < l.lines().size(); i++) {
            FormattedCharSequence line = l.lines().get(i);
            for (String key : l.keys().get(i)) {
                TextProbe.recordAs(font, key, line, textX, y, g.pose().last().pose());
            }
            g.drawString(font, line, textX, y, GlassSkin.titleTextColor(), GlassSkin.shadow());
            y += LINE_H;
        }
        if (l.tryLine()) {
            y += TRY_GAP;
            for (int i = 0; i < 3; i++) {
                g.fill(textX + i, y + 1 + i, textX + i + 1, y + 6 - i, TourAccent.text(tour));
            }
            g.drawString(font, Component.translatable(KEY + pages.get(page).key + ".try"), textX + 6, y,
                    GlassSkin.bodyTextColor(), GlassSkin.shadow());
        }
        int footY = b.y() + b.h() - BOTTOM - BUTTON_H;
        int labelY = footY + (BUTTON_H - 8) / 2;
        if (l.skip() != null) {
            boolean lit = l.skip().contains(mouseX, mouseY);
            g.drawString(font, Component.translatable(KEY + "skip"), l.skip().x() + 2, labelY,
                    lit ? GlassSkin.titleTextColor() : GlassSkin.bodyTextColor(), GlassSkin.shadow());
        }
        if (secondary != null) {
            secondary.render(g, mouseX, mouseY, 0f);
            g.setColor(1f, 1f, 1f, l.alpha());
        }
        if (primary != null) {
            primary.render(g, mouseX, mouseY, 0f);
        }
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    // Layout
    private Layout layout(Font font, int screenW, int screenH) {
        Page p = pages.get(page);
        Kind kind = kindAt(page);
        boolean centered = modalAt(page);
        boolean modal = centered;
        boolean hasPic = p.pic != Pic.NONE;
        int base = centered ? W_MODAL : !hasPic ? W : switch (p.pic) {
            case SECTION, ADD, ARRANGE, MOVE, NAME, STUDIO_OPEN -> W_SCREEN;
            default -> W_PIC;
        };
        Object picData = hasPic ? p.picData.get() : null;
        int[] fullPic = hasPic
                ? TourPics.fit(p.pic, picData, base - PAD * 2, screenW - 4 - PAD * 2, Integer.MAX_VALUE)
                : new int[2];
        int w = Math.min(screenW - 4, hasPic ? Math.max(base, fullPic[0] + PAD * 2) : base);
        int textX = PAD;
        int textW = w - PAD * 2;

        Object arg = p.extraKey == null ? null : p.extraArg.get();
        List<String> pieceKeys = new ArrayList<>(3);
        List<String> pieces = new ArrayList<>(3);
        pieceKeys.add(KEY + p.key + ".body");
        if (arg != null) {
            pieceKeys.add(KEY + p.extraKey);
        }
        if (kind == Kind.ASK) {
            pieceKeys.add(KEY + "ask");
        }
        for (String key : pieceKeys) {
            pieces.add(fill(Language.getInstance().getOrDefault(key), p, arg));
        }
        String text = String.join(" ", pieces);
        List<FormattedCharSequence> lines = font.split(styled(text, TourAccent.text(tour)), textW);
        List<List<String>> lineKeys = attribute(lines, pieces, pieceKeys);
        int first = firstContent();
        int total = 0;
        int index = 0;
        for (int i = first; i < pages.size(); i++) {
            if (shown(i)) {
                total++;
                if (i < page) {
                    index++;
                }
            }
        }
        String count = centered || total <= 1 ? ""
                : Component.translatable(KEY + "count", index + 1, total).getString();
        int headW = Math.max(40, textW - (count.isEmpty() ? 0 : font.width(count) + 6));
        List<FormattedCharSequence> heading = font.split(Component.translatable(KEY + p.key + ".title"), headW);
        boolean tryLine = kind == Kind.TRY;

        int colH = (heading.size() - 1) * LINE_H + HEAD_H + HEAD_GAP + lines.size() * LINE_H
                + (tryLine ? TRY_GAP + LINE_H : 0) + FOOT_GAP + BUTTON_H;
        int fixed = TOP + colH + BOTTOM + (hasPic ? PIC_GAP : 0);
        int fullPicH = fullPic[1];

        Rect target = centered ? null : p.target.get();
        Rect anchor = centered ? null : p.anchor != null ? p.anchor.get() : null;
        if (anchor == null) {
            anchor = target;
        }
        Side side = null;
        int picCap = 0;
        if (anchor != null) {
            Side[] order = p.above ? new Side[] {Side.ABOVE, Side.BELOW} : new Side[] {Side.BELOW, Side.ABOVE};
            for (Side edge : order) {
                int cap = room(anchor, edge == Side.ABOVE, screenH) - fixed;
                if (cap >= fullPicH * 3 / 4) {
                    side = edge;
                    picCap = cap;
                    break;
                }
            }
            int tall = screenH - 4 - fixed;
            if (side == null && tall >= fullPicH * 3 / 4) {
                if (anchor.x() + anchor.w() + TAIL_H + w <= screenW - 2) {
                    side = Side.RIGHT;
                } else if (anchor.x() - TAIL_H - w >= 2) {
                    side = Side.LEFT;
                }
                picCap = tall;
            }
            if (side == null && hasPic) {
                picCap = 0;
                for (Side edge : order) {
                    int cap = room(anchor, edge == Side.ABOVE, screenH) - fixed;
                    if (cap >= Math.max(PIC_H, fullPicH / 2) && cap > picCap) {
                        side = edge;
                        picCap = cap;
                    }
                }
            }
        }
        int picW = 0;
        int picH = 0;
        if (hasPic) {
            int cap = side != null ? picCap : screenH - 4 - fixed;
            int[] fit = TourPics.fit(p.pic, picData, fullPic[0], fullPic[0], Math.max(PIC_H, cap));
            picW = fit[0];
            picH = fit[1];
        }
        int textTop = TOP + (hasPic ? picH + PIC_GAP : 0);
        int h = fixed + picH;

        int x = (screenW - w) / 2;
        int y = Math.max(2, (screenH - h) / 2);
        int tail = 0;
        if (side == Side.BELOW || side == Side.ABOVE) {
            int aim = anchor.x() + Math.min(anchor.w() / 2, 60);
            x = Mth.clamp(aim - w / 2, 2, Math.max(2, screenW - w - 2));
            y = side == Side.ABOVE ? anchor.y() - TAIL_H - h : anchor.y() + anchor.h() + TAIL_H;
            tail = Mth.clamp(aim, x + TAIL_HALF + 3, x + w - TAIL_HALF - 4);
        } else if (side != null) {
            int aim = anchor.y() + anchor.h() / 2;
            x = side == Side.RIGHT ? anchor.x() + anchor.w() + TAIL_H : anchor.x() - TAIL_H - w;
            y = Mth.clamp(aim - h / 2, 2, Math.max(2, screenH - h - 2));
            tail = Mth.clamp(aim, y + TAIL_HALF + 3, y + h - TAIL_HALF - 4);
        }
        float alpha = 1f;
        if (Config.ANIM_ENABLED.get()) {
            float f = Mth.clamp((System.currentTimeMillis() - enteredAt) / (float) SLIDE_MS, 0f, 1f);
            float eased = 1f - (1f - f) * (1f - f) * (1f - f);
            int slide = Math.round((1f - eased) * SLIDE_PX);
            if (side == Side.RIGHT || side == Side.LEFT) {
                x += side == Side.RIGHT ? slide : -slide;
            } else {
                y += side == Side.ABOVE ? -slide : slide;
            }
            alpha = Math.min(1f, f * 1.6f);
        }
        Rect box = new Rect(x, y, w, h);
        placeButtons(font, kind, box);
        Rect skip = null;
        if (kind != Kind.ASK) {
            int skipX = x + textX;
            int footY = y + h - BOTTOM - BUTTON_H;
            skip = new Rect(skipX - 2, footY, font.width(Component.translatable(KEY + "skip")) + 4, BUTTON_H);
        }
        return new Layout(box, target, side, tail, modal, skip, heading, count, lines, lineKeys, textX, textTop,
                p.pic, picW, picH, tryLine, alpha);
    }

    private static int room(Rect anchor, boolean above, int screenH) {
        return above ? anchor.y() - TAIL_H - 2 : screenH - 2 - anchor.y() - anchor.h() - TAIL_H;
    }

    // Buttons
    private void placeButtons(Font font, Kind kind, Rect box) {
        if (builtFor != page) {
            builtFor = page;
            secondary = null;
            switch (kind) {
                case ASK -> {
                    secondary = button(font, "no", false, this::decline);
                    primary = button(font, "yes", true, this::accept);
                }
                case LAST -> {
                    primary = button(font, "ok", true, () -> go(1));
                    if (page > firstContent()) {
                        secondary = button(font, "back", false, () -> go(-1));
                    }
                }
                default -> {
                    primary = button(font, "next", true, () -> go(1));
                    if (page > firstContent()) {
                        secondary = button(font, "back", false, () -> go(-1));
                    }
                }
            }
        }
        int footY = box.y() + box.h() - BOTTOM - BUTTON_H;
        int right = box.x() + box.w() - PAD;
        primary.setPosition(right - primary.getWidth(), footY);
        if (secondary != null) {
            secondary.setPosition(primary.getX() - BUTTON_GAP - secondary.getWidth(), footY);
        }
    }

    // Button and text helpers
    private static GlassButton button(Font font, String key, boolean accent, Runnable action) {
        Component label = Component.translatable(KEY + key);
        GlassButton.Builder builder = GlassButton.of(label, b -> action.run())
                .size(Math.max(34, font.width(label) + 14), BUTTON_H);
        if (accent) {
            builder.accent();
        }
        return builder.build();
    }

    private static String fill(String raw, Page p, Object arg) {
        if (arg == null) {
            return raw;
        }
        String value = String.valueOf(arg);
        String out = p.extraTag == null ? raw : raw.replace("<" + p.extraTag + ">", value);
        return out.replace("%s", value);
    }

    private static String plain(String text) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int open = text.indexOf('{', i);
            int close = open < 0 ? -1 : text.indexOf('}', open + 1);
            if (open < 0 || close < 0) {
                out.append(text, i, text.length());
                break;
            }
            out.append(text, i, open).append(text, open + 1, close);
            i = close + 1;
        }
        return out.toString();
    }

    // Mapping lines back to keys
    private static List<List<String>> attribute(List<FormattedCharSequence> lines, List<String> pieces,
            List<String> keys) {
        int[] starts = new int[pieces.size()];
        int[] ends = new int[pieces.size()];
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < pieces.size(); i++) {
            if (i > 0) {
                all.append(' ');
            }
            starts[i] = all.length();
            all.append(plain(pieces.get(i)));
            ends[i] = all.length();
        }
        String whole = all.toString();
        List<List<String>> out = new ArrayList<>(lines.size());
        int cursor = 0;
        for (FormattedCharSequence line : lines) {
            StringBuilder flat = new StringBuilder();
            line.accept((index, style, codePoint) -> {
                flat.appendCodePoint(codePoint);
                return true;
            });
            String text = flat.toString();
            int at = text.isEmpty() ? -1 : whole.indexOf(text, cursor);
            List<String> hit = new ArrayList<>(1);
            if (at < 0) {
                hit.addAll(keys);
            } else {
                int end = at + text.length();
                for (int i = 0; i < pieces.size(); i++) {
                    if (starts[i] < end && ends[i] > at) {
                        hit.add(keys.get(i));
                    }
                }
                cursor = end;
            }
            out.add(hit);
        }
        return out;
    }

    private static Component styled(String text, int accent) {
        MutableComponent out = Component.empty();
        int body = GlassSkin.titleTextColor();
        int i = 0;
        while (i < text.length()) {
            int open = text.indexOf('{', i);
            int close = open < 0 ? -1 : text.indexOf('}', open + 1);
            if (open < 0 || close < 0) {
                out.append(Component.literal(text.substring(i)).withColor(body));
                break;
            }
            if (open > i) {
                out.append(Component.literal(text.substring(i, open)).withColor(body));
            }
            out.append(Component.literal(text.substring(open + 1, close)).withColor(accent));
            i = close + 1;
        }
        return out;
    }

    // Bubble frame and tail
    static void box(GuiGraphics g, int x, int y, int w, int h, WhiteTooltip.Palette edge) {
        WhiteTooltip.background(g, x + 4, y + 4, w - 8, h - 8, 0, edge);
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, Side side, int tail,
            GlassDropdown.Palette edge) {
        GlassDropdown.panel(g, x + 1, y + 1, w - 2, h - 2, edge);
        if (side == null) {
            return;
        }
        boolean vertical = side == Side.BELOW || side == Side.ABOVE;
        int base = switch (side) {
            case BELOW -> y + 1;
            case ABOVE -> y + h - 2;
            case RIGHT -> x + 1;
            case LEFT -> x + w - 2;
        };
        int dir = side == Side.BELOW || side == Side.RIGHT ? -1 : 1;
        for (int i = 0; i < TAIL_HALF * 2; i++) {
            int tip = GlassDropdown.pointerDepth(i, TAIL_HALF);
            int along = tail - TAIL_HALF + i;
            for (int k = 0; k <= tip; k++) {
                tailPixel(g, vertical, along, base + k * dir, TAIL_FILL);
            }
            int px = vertical ? along : base + tip * dir;
            int py = vertical ? base : along;
            tailPixel(g, vertical, along, base + tip * dir, edge.colorAt(px, py, x + 1, y + 1, w - 2, h - 2));
            tailPixel(g, vertical, along, base + (tip + 1) * dir, WhiteTooltip.BACKGROUND);
        }
    }

    private static void tailPixel(GuiGraphics g, boolean vertical, int along, int across, int color) {
        int px = vertical ? along : across;
        int py = vertical ? across : along;
        g.fill(px, py, px + 1, py + 1, color);
    }
}
