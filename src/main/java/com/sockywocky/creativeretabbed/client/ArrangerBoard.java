package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabOrder;

final class ArrangerBoard {

    // Constants
    static final int MAX_PAGES = 12;
    private static final int PER_PAGE = TabOrder.PER_PAGE;
    private static final long SLIDE_MS = 130L;
    private static final long POP_MS = 220L;
    private static final long FADE_MS = 160L;
    private static final long TIP_DELAY_MS = 1000L;
    private static final long EDGE_CYCLE_MS = 300L;
    private static final int DRAG_START = 3;
    private static final int TIP_W = 178;
    private static final int TIP_ROWS = 5;
    private static final int TRASH_W = 128;

    // Host callback
    interface Host {
        void change(List<CreativeModeTab> next);
    }

    // Animation modes
    private enum Mode {
        STILL,
        SLIDE,
        POP,
        FADE_IN
    }

    private static final class Anim {
        float fx;
        float fy;
        float fw;
        float fh;
        float tx;
        float ty;
        float tw;
        float th;
        long start;
        long owner;
        Mode mode = Mode.STILL;
    }

    private static final class Frame {
        float x;
        float y;
        float w;
        float h;
        float alpha = 1f;
        float scale = 1f;
    }

    private static final class Dying {
        int x;
        int y;
        int w;
        int h;
        long start;
    }

    // Layout metrics
    private static final class Layout {
        int cols;
        int rows;
        int cw;
        int ch;
        int gx;
        int gy;
        int x0;
        int tw;
        int th;
        int tg;
        int icon;
        int head;
        int halfH;
        int split;
        int off;
    }

    // State
    private final List<CreativeModeTab> order;
    private final Host host;
    private final Font font;
    private final List<Long> ids = new ArrayList<>();
    private final Map<Object, Anim> anims = new HashMap<>();
    private final Set<Object> spawning = new HashSet<>();
    private final Set<Object> popping = new HashSet<>();
    private final List<Dying> dying = new ArrayList<>();

    private long nextId = 1L;
    private int width;
    private int top;
    private int[] newTarget;
    private int bottom;
    private int stripTop;
    private int stripH;
    private int scrollRow;
    private long lastEdge;

    // Pointer and drag state
    private int pressSlot = -1;
    private int pressPage = -1;
    private double pressX;
    private double pressY;
    private boolean dragging;
    private int dragFrom = -1;
    private int dragOver = -1;
    private boolean overNew;
    private boolean pageDragging;
    private int pageFrom = -1;
    private int pageOver = -1;
    private boolean overTrash;
    private long pageDragStart;
    private double mouseX;
    private double mouseY;

    // Hover state
    private int hoverSlot = -1;
    private long hoverSince;

    // Construction
    ArrangerBoard(List<CreativeModeTab> order, Host host, Font font) {
        this.order = order;
        this.host = host;
        this.font = font;
        int pages = Math.max(1, order.size() / PER_PAGE);
        for (int i = 0; i < pages; i++) {
            ids.add(nextId++);
        }
    }

    // Sizing
    void resize(int width, int stripTop, int stripH, int top, int bottom) {
        this.width = width;
        this.stripTop = stripTop;
        this.stripH = stripH;
        this.top = top;
        this.bottom = bottom;
        scrollRow = Math.min(scrollRow, maxScroll());
    }

    boolean busy() {
        return dragging || pageDragging || pressSlot >= 0 || pressPage >= 0;
    }

    // Page queries
    private int pages() {
        return ids.size();
    }

    boolean canAdd() {
        return pages() < MAX_PAGES;
    }

    void newPageTarget(int x, int y, int w, int h) {
        newTarget = new int[] {x, y, w, h};
    }

    boolean newPageLit() {
        return dragging && overNew && canAdd();
    }

    private void syncPages() {
        int want = Math.max(1, order.size() / PER_PAGE);
        while (ids.size() < want) {
            long id = nextId++;
            ids.add(id);
            spawning.add(id);
        }
        while (ids.size() > want) {
            ids.remove(ids.size() - 1);
        }
    }

    private boolean animating() {
        return Config.animOn(Config.ANIM_ITEM_SLIDE);
    }

    // Animation
    private static float progress(long start, long now, long dur) {
        return Mth.clamp((now - start) / (float) dur, 0f, 1f);
    }

    private static float easeOut(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static long duration(Mode mode) {
        return switch (mode) {
            case POP -> POP_MS;
            case FADE_IN -> FADE_MS;
            default -> SLIDE_MS;
        };
    }

    private Frame frame(Anim a, long now) {
        Frame f = new Frame();
        float t = a.mode == Mode.STILL ? 1f : progress(a.start, now, duration(a.mode));
        if (a.mode == Mode.SLIDE) {
            float e = easeOut(t);
            f.x = Mth.lerp(e, a.fx, a.tx);
            f.y = Mth.lerp(e, a.fy, a.ty);
            f.w = Mth.lerp(e, a.fw, a.tw);
            f.h = Mth.lerp(e, a.fh, a.th);
            return f;
        }
        f.x = a.tx;
        f.y = a.ty;
        f.w = a.tw;
        f.h = a.th;
        if (a.mode == Mode.POP && t < 1f) {
            f.scale = 0.82f + 0.18f * easeOutBack(t);
            f.alpha = Math.min(1f, t * 2.5f);
        } else if (a.mode == Mode.FADE_IN && t < 1f) {
            f.alpha = easeOut(t);
        }
        return f;
    }

    private Frame animate(Object key, float x, float y, float w, float h, long owner, long now) {
        Anim a = anims.get(key);
        boolean on = animating();
        if (a == null) {
            a = new Anim();
            a.tx = x;
            a.ty = y;
            a.tw = w;
            a.th = h;
            a.owner = owner;
            a.start = now;
            boolean spawn = spawning.remove(key);
            boolean pop = popping.remove(key);
            a.mode = !on ? Mode.STILL : spawn ? Mode.FADE_IN : pop ? Mode.POP : Mode.STILL;
            anims.put(key, a);
            return frame(a, now);
        }
        boolean moved = a.tx != x || a.ty != y || a.tw != w || a.th != h;
        boolean pop = popping.remove(key);
        if (moved || pop) {
            Frame cur = frame(a, now);
            a.tx = x;
            a.ty = y;
            a.tw = w;
            a.th = h;
            a.start = now;
            if (!on) {
                a.mode = Mode.STILL;
            } else if (pop || a.owner != owner) {
                a.mode = Mode.POP;
            } else {
                a.fx = cur.x;
                a.fy = cur.y;
                a.fw = cur.w;
                a.fh = cur.h;
                a.mode = Mode.SLIDE;
            }
            a.owner = owner;
        }
        return frame(a, now);
    }

    // Layout
    private Layout layout() {
        Layout l = new Layout();
        l.cols = 4;
        l.rows = 3;
        l.gx = 4;
        l.gy = 4;
        int avail = width - 16;
        l.cw = (avail - (l.cols - 1) * l.gx) / l.cols;
        l.ch = (bottom - top - (l.rows - 1) * l.gy) / l.rows;
        int usedCols = Mth.clamp(pages(), 1, l.cols);
        l.x0 = (width - usedCols * l.cw - (usedCols - 1) * l.gx) / 2;
        l.head = 16;
        l.split = 5;
        int room = l.ch - l.head - l.split - 4;
        l.tg = 1;
        l.tw = Math.max(10, (l.cw - 8 - 4 * l.tg) / 5);
        l.th = Math.min(l.tw + 4, Math.max(6, room / 2));
        l.icon = Math.max(6, Math.min(16, Math.min(l.tw, l.th) - 4));
        l.halfH = l.th;
        l.off = Math.max(0, (room - 2 * l.halfH) / 2);
        return l;
    }

    private int gridTop() {
        return top;
    }

    private int halfY(Layout l, int cy, int half) {
        return cy + l.head + l.off + half * (l.halfH + l.split);
    }

    private int maxScroll() {
        Layout l = layout();
        return Math.max(0, Mth.positiveCeilDiv(pages(), l.cols) - l.rows);
    }

    private int cellX(Layout l, int cell) {
        return l.x0 + (cell % l.cols) * (l.cw + l.gx);
    }

    private int cellY(Layout l, int cell) {
        return gridTop() + (cell / l.cols - scrollRow) * (l.ch + l.gy);
    }

    private boolean cellVisible(Layout l, int cell) {
        int row = cell / l.cols - scrollRow;
        return row >= 0 && row < l.rows;
    }

    private int[] slotRectAt(Layout l, int cx, int cy, int k) {
        int half = k < 5 ? 0 : 1;
        int col = k % 5;
        int pad = Math.max(3, (l.cw - (5 * l.tw + 4 * l.tg)) / 2);
        return new int[] {cx + pad + col * (l.tw + l.tg), halfY(l, cy, half), l.tw, l.th};
    }

    private int[] slotRect(Layout l, int slot) {
        int page = slot / PER_PAGE;
        return slotRectAt(l, cellX(l, page), cellY(l, page), slot % PER_PAGE);
    }

    // Hit testing
    private int hitPage(Layout l, double mx, double my) {
        if (my < gridTop() || my >= bottom) {
            return -1;
        }
        for (int page = 0; page < pages(); page++) {
            if (!cellVisible(l, page)) {
                continue;
            }
            int cx = cellX(l, page);
            int cy = cellY(l, page);
            if (mx >= cx && mx < cx + l.cw && my >= cy && my < cy + l.ch) {
                return page;
            }
        }
        return -1;
    }

    private int hitSlot(Layout l, double mx, double my) {
        int page = hitPage(l, mx, my);
        if (page < 0) {
            return -1;
        }
        for (int k = 0; k < PER_PAGE; k++) {
            int[] r = slotRect(l, page * PER_PAGE + k);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                return page * PER_PAGE + k;
            }
        }
        return -1;
    }

    private boolean overHeader(Layout l, int page, double mx, double my) {
        int cy = cellY(l, page);
        return my >= cy && my < cy + l.head;
    }

    private int nearestCell(Layout l, double mx, double my) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int page = 0; page < pages(); page++) {
            if (!cellVisible(l, page)) {
                continue;
            }
            double dx = mx - (cellX(l, page) + l.cw / 2.0);
            double dy = my - (cellY(l, page) + l.ch / 2.0);
            double d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = page;
            }
        }
        return best;
    }

    private boolean overNewTarget(double mx, double my) {
        if (!canAdd() || newTarget == null) {
            return false;
        }
        int[] r = newTarget;
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    private int[] trashRect() {
        return new int[] {(width - TRASH_W) / 2, stripTop + 2, TRASH_W, stripH - 4};
    }

    private boolean overTrashRect(double mx, double my) {
        int[] r = trashRect();
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    // Drag previews
    private List<CreativeModeTab> preview() {
        if (dragging && dragOver >= 0 && dragFrom >= 0 && dragOver < order.size()) {
            return TabOrder.move(order, dragFrom, dragOver);
        }
        return order;
    }

    private List<Integer> pagePreview() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < pages(); i++) {
            out.add(i);
        }
        if (pageDragging && pageOver >= 0 && pageOver != pageFrom && !overTrash) {
            out.remove(Integer.valueOf(pageFrom));
            out.add(pageOver, pageFrom);
        }
        return out;
    }

    // Input
    boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) {
            return false;
        }
        syncPages();
        Layout l = layout();
        int page = hitPage(l, mx, my);
        if (page >= 0 && pages() > 1 && overHeader(l, page, mx, my)) {
            pressPage = page;
            pressX = mx;
            pressY = my;
            return true;
        }
        int slot = hitSlot(l, mx, my);
        if (slot >= 0 && slot < order.size() && order.get(slot) != null) {
            pressSlot = slot;
            pressX = mx;
            pressY = my;
            return true;
        }
        return false;
    }

    boolean mouseDragged(double mx, double my) {
        mouseX = mx;
        mouseY = my;
        if (pressPage >= 0) {
            return dragPage(mx, my);
        }
        if (pressSlot < 0) {
            return false;
        }
        if (!dragging) {
            if (Math.abs(mx - pressX) + Math.abs(my - pressY) < DRAG_START) {
                return true;
            }
            dragging = true;
            dragFrom = pressSlot;
            dragOver = pressSlot;
            Sfx.grab();
        }
        edgeScroll(my);
        Layout l = layout();
        overNew = overNewTarget(mx, my);
        int slot = hitSlot(l, mx, my);
        int previousOver = dragOver;
        if (overNew) {
            dragOver = -1;
        } else if (slot >= 0 && slot < order.size()) {
            dragOver = slot;
        } else if (dragOver < 0) {
            dragOver = dragFrom;
        }
        if (dragOver != previousOver) {
            Sfx.step();
        }
        return true;
    }

    private boolean dragPage(double mx, double my) {
        if (!pageDragging) {
            if (Math.abs(mx - pressX) + Math.abs(my - pressY) < DRAG_START) {
                return true;
            }
            pageDragging = true;
            pageFrom = pressPage;
            pageOver = pressPage;
            pageDragStart = System.currentTimeMillis();
            Sfx.grab();
        }
        edgeScroll(my);
        boolean wasOverTrash = overTrash;
        int previousPageOver = pageOver;
        overTrash = overTrashRect(mx, my);
        if (overTrash && !wasOverTrash) {
            Sfx.snap();
        }
        if (!overTrash) {
            int cell = nearestCell(layout(), mx, my);
            if (cell >= 0) {
                pageOver = cell;
            }
        }
        if (pageOver != previousPageOver) {
            Sfx.step();
        }
        return true;
    }

    // Edge scrolling while dragging
    private void edgeScroll(double my) {
        long now = System.currentTimeMillis();
        if (now - lastEdge < EDGE_CYCLE_MS) {
            return;
        }
        if (my < gridTop() + 6 && my >= gridTop() && scrollRow > 0) {
            scrollRow--;
            lastEdge = now;
        } else if (my > bottom - 6 && scrollRow < maxScroll()) {
            scrollRow++;
            lastEdge = now;
        }
    }

    // Drop handling
    boolean mouseReleased() {
        boolean was = dragging || pageDragging;
        if (dragging) {
            CreativeModeTab held = order.get(dragFrom);
            if (overNew && canAdd()) {
                popTab(held);
                dropOnNewPage();
                Sfx.drop();
            } else if (dragOver >= 0 && dragOver != dragFrom) {
                popTab(held);
                host.change(TabOrder.padded(TabOrder.move(order, dragFrom, dragOver)));
                Sfx.drop();
            }
        } else if (pageDragging) {
            if (overTrash) {
                removePage(pageFrom);
                Sfx.thud();
            } else if (pageOver >= 0 && pageOver != pageFrom) {
                movePage(pageFrom, pageOver);
                Sfx.drop();
            }
        }
        pressSlot = -1;
        pressPage = -1;
        dragging = false;
        dragFrom = -1;
        dragOver = -1;
        overNew = false;
        pageDragging = false;
        pageFrom = -1;
        pageOver = -1;
        overTrash = false;
        return was;
    }

    // Scrolling
    boolean mouseScrolled(double scrollY) {
        int max = maxScroll();
        if (max <= 0) {
            return false;
        }
        scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, max);
        return true;
    }

    // Tab and page changes
    private void popTab(CreativeModeTab tab) {
        ResourceLocation key = tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (key != null) {
            popping.add(key);
        }
    }

    void addPage() {
        if (!canAdd() || busy()) {
            return;
        }
        List<CreativeModeTab> next = new ArrayList<>(order);
        for (int i = 0; i < PER_PAGE; i++) {
            next.add(null);
        }
        long id = nextId++;
        ids.add(id);
        spawning.add(id);
        host.change(next);
    }

    private void dropOnNewPage() {
        List<CreativeModeTab> next = new ArrayList<>(order);
        CreativeModeTab moved = next.get(dragFrom);
        next.set(dragFrom, null);
        int first = next.size();
        for (int i = 0; i < PER_PAGE; i++) {
            next.add(null);
        }
        next.set(first, moved);
        long id = nextId++;
        ids.add(id);
        spawning.add(id);
        host.change(next);
    }

    private void movePage(int from, int to) {
        List<List<CreativeModeTab>> blocks = new ArrayList<>();
        for (int p = 0; p < pages(); p++) {
            List<CreativeModeTab> block = new ArrayList<>();
            for (int k = 0; k < PER_PAGE; k++) {
                int i = p * PER_PAGE + k;
                block.add(i < order.size() ? order.get(i) : null);
            }
            blocks.add(block);
        }
        blocks.add(to, blocks.remove(from));
        ids.add(to, ids.remove(from));
        List<CreativeModeTab> next = new ArrayList<>();
        for (List<CreativeModeTab> block : blocks) {
            next.addAll(block);
        }
        host.change(next);
    }

    private void removePage(int page) {
        if (pages() <= 1) {
            return;
        }
        Layout l = layout();
        Anim a = anims.get(ids.get(page));
        Dying d = new Dying();
        d.x = a != null ? Math.round(a.tx) : cellX(l, page);
        d.y = a != null ? Math.round(a.ty) : cellY(l, page);
        d.w = l.cw;
        d.h = l.ch;
        d.start = System.currentTimeMillis();
        if (animating()) {
            dying.add(d);
        }
        anims.remove(ids.get(page));
        ids.remove(page);

        List<CreativeModeTab> next = new ArrayList<>(order);
        List<CreativeModeTab> evicted = new ArrayList<>();
        for (int k = 0; k < PER_PAGE; k++) {
            CreativeModeTab t = next.remove(page * PER_PAGE);
            if (t != null) {
                evicted.add(t);
            }
        }
        for (CreativeModeTab t : evicted) {
            int hole = -1;
            for (int i = page * PER_PAGE; i < next.size() && hole < 0; i++) {
                if (next.get(i) == null) {
                    hole = i;
                }
            }
            for (int i = 0; i < next.size() && hole < 0; i++) {
                if (next.get(i) == null) {
                    hole = i;
                }
            }
            if (hole < 0) {
                hole = next.size();
                for (int i = 0; i < PER_PAGE; i++) {
                    next.add(null);
                }
                long id = nextId++;
                ids.add(id);
                spawning.add(id);
            }
            next.set(hole, t);
            popTab(t);
        }
        host.change(TabOrder.padded(next));
        scrollRow = Math.min(scrollRow, maxScroll());
    }

    // Drawing helpers
    private void icon(GuiGraphics g, CreativeModeTab tab, float cx, float cy, float px) {
        ItemStack stack = SafeIcon.of(tab);
        if (stack.isEmpty()) {
            return;
        }
        float scale = px / 16f;
        g.pose().pushPose();
        g.pose().translate(cx - px / 2f, cy - px / 2f, 0f);
        g.pose().scale(scale, scale, 1f);
        SafeIcon.render(g, stack, 0, 0);
        g.pose().popPose();
    }

    // Dashed outline helper
    private static void dashed(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int i = 0; i < w; i += 6) {
            int len = Math.min(3, w - i);
            g.fill(x + i, y, x + i + len, y + 1, color);
            g.fill(x + i, y + h - 1, x + i + len, y + h, color);
        }
        for (int i = 0; i < h; i += 6) {
            int len = Math.min(3, h - i);
            g.fill(x, y + i, x + 1, y + i + len, color);
            g.fill(x + w - 1, y + i, x + w, y + i + len, color);
        }
    }

    private static void placeholder(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, MenuSkin.fade(GlassSkin.accent(), 0.14f * alpha));
        dashed(g, x, y, w, h, MenuSkin.fade(GlassSkin.accent(), alpha));
    }

    // Tour anchors
    MenuTour.Rect pageRect(int page) {
        if (page < 0 || page >= pages()) {
            return null;
        }
        Layout l = layout();
        if (!cellVisible(l, page)) {
            return null;
        }
        return new MenuTour.Rect(cellX(l, page), cellY(l, page), l.cw, l.ch);
    }

    MenuTour.Rect headerRect(int page) {
        MenuTour.Rect card = pageRect(page);
        return card == null ? null : new MenuTour.Rect(card.x(), card.y(), card.w(), layout().head);
    }

    // Rendering
    void render(GuiGraphics g, int mx, int my) {
        mouseX = mx;
        mouseY = my;
        syncPages();
        long now = System.currentTimeMillis();
        Layout l = layout();
        List<CreativeModeTab> slots = preview();
        List<Integer> cellOf = pagePreview();
        CreativeModeTab held = dragging && dragFrom >= 0 && dragFrom < order.size() ? order.get(dragFrom) : null;

        for (int i = dying.size() - 1; i >= 0; i--) {
            Dying d = dying.get(i);
            float t = progress(d.start, now, FADE_MS);
            if (t >= 1f) {
                dying.remove(i);
                continue;
            }
            GlassSkin.panel(g, d.x, d.y, d.w, d.h, 1f - easeOut(t));
        }

        int hover = busy() ? -1 : hitSlot(l, mx, my);
        if (hover >= 0 && (hover >= order.size() || order.get(hover) == null)) {
            hover = -1;
        }
        if (hover != hoverSlot) {
            hoverSlot = hover;
            hoverSince = now;
        }
        int headerHover = -1;
        if (!busy() && pages() > 1) {
            int hp = hitPage(l, mx, my);
            if (hp >= 0 && overHeader(l, hp, mx, my)) {
                headerHover = hp;
            }
        }

        g.enableScissor(0, gridTop(), width, bottom);
        List<Object[]> tiles = new ArrayList<>();
        for (int page = 0; page < pages(); page++) {
            int cell = cellOf.indexOf(page);
            long id = ids.get(page);
            int tx = cellX(l, cell);
            int ty = cellY(l, cell);
            Frame f = animate(id, tx, ty, l.cw, l.ch, -1L, now);
            int px = Math.round(f.x);
            int py = Math.round(f.y);
            int pw = Math.round(f.w);
            int ph = Math.round(f.h);
            if (pageDragging && page == pageFrom) {
                if (!overTrash) {
                    placeholder(g, px, py, pw, ph, 1f);
                }
                continue;
            }
            float alpha = f.alpha;
            boolean hot = dragging && !overNew && dragOver >= 0 && dragOver / PER_PAGE == page;
            GlassSkin.panel(g, px, py, pw, ph, alpha);
            if (hot) {
                GlassSkin.outline(g, px, py, pw, ph, MenuSkin.fade(GlassSkin.accent(), alpha));
            }
            if (page == headerHover) {
                g.fill(px + 2, py + 2, px + pw - 2, py + l.head - 1, MenuSkin.fade(0x1CFFFFFF, alpha));
            }
            GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.page", cell + 1), px + 6,
                    py + 5, pw - 12, alpha);
            int dy = py - ty;
            int lineY = halfY(l, ty, 0) + l.halfH + l.split / 2 + dy;
            g.fill(px + 6, lineY, px + pw - 6, lineY + 1, MenuSkin.fade(0x30FFFFFF, alpha));

            for (int k = 0; k < PER_PAGE; k++) {
                int slot = page * PER_PAGE + k;
                CreativeModeTab t = slot < slots.size() ? slots.get(slot) : null;
                int[] sr = slotRectAt(l, px, py, k);
                if (held != null && t == held) {
                    placeholder(g, sr[0], sr[1], sr[2], sr[3], overNew ? 0.45f : 1f);
                    continue;
                }
                if (t == null) {
                    GlassSkin.outline(g, sr[0], sr[1], sr[2], sr[3], MenuSkin.fade(0x24FFFFFF, alpha));
                    continue;
                }
                tiles.add(new Object[] {t, slot, sr, id, alpha, px, py});
            }
        }
        for (Object[] tile : tiles) {
            CreativeModeTab t = (CreativeModeTab) tile[0];
            int slot = (Integer) tile[1];
            int[] live = (int[]) tile[2];
            long owner = (Long) tile[3];
            float panelAlpha = (Float) tile[4];
            int px = (Integer) tile[5];
            int py = (Integer) tile[6];
            ResourceLocation key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t);
            Frame f = key == null ? null
                    : animate(key, live[0] - px, live[1] - py, live[2], live[3], owner, now);
            int x = f == null ? live[0] : px + Math.round(f.x);
            int y = f == null ? live[1] : py + Math.round(f.y);
            int w = f == null ? live[2] : Math.round(f.w);
            int h = f == null ? live[3] : Math.round(f.h);
            float alpha = panelAlpha * (f == null ? 1f : f.alpha);
            float scale = f == null ? 1f : f.scale;
            drawTab(g, t, x, y, w, h, l, !busy() && slot == hover, alpha, scale);
        }
        g.disableScissor();

        if (pageDragging) {
            drawTrash(g, now);
            drawFloatingPage(g, l);
        } else if (held != null) {
            drawFloatingTab(g, l, held);
        } else if (hoverSlot >= 0 && now - hoverSince >= TIP_DELAY_MS && hoverSlot < order.size()
                && order.get(hoverSlot) != null) {
            renderTooltip(g, order.get(hoverSlot), slotRect(l, hoverSlot));
        }
    }

    // Tab drawing
    private void drawTab(GuiGraphics g, CreativeModeTab t, int x, int y, int w, int h, Layout l, boolean hot,
            float alpha, float scale) {
        boolean scaled = scale != 1f;
        if (scaled) {
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + h / 2f, 0f);
            g.pose().scale(scale, scale, 1f);
            g.pose().translate(-(x + w / 2f), -(y + h / 2f), 0f);
        }
        GlassSkin.widgetBox(g, x, y, w, h, hot, alpha);
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        icon(g, t, x + w / 2f, y + h / 2f, l.icon);
        g.disableScissor();
        if (scaled) {
            g.pose().popPose();
        }
    }

    // Trash zone and floating page
    private void drawTrash(GuiGraphics g, long now) {
        int[] r = trashRect();
        float a = easeOut(progress(pageDragStart, now, FADE_MS));
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 300f);
        int fill = overTrash ? 0xC0601818 : 0xB0201010;
        g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1, MenuSkin.fade(fill, a));
        dashed(g, r[0], r[1], r[2], r[3], MenuSkin.fade(overTrash ? 0xFFFF6060 : 0xA0FF8080, a));
        Component label = Component.translatable("creativeretabbed.board.removePage");
        int tw = ToolGlyph.TRASH.width() + 5 + font.width(label);
        int sx = r[0] + (r[2] - tw) / 2;
        int cy = r[1] + r[3] / 2;
        int color = MenuSkin.fade(0xFFFFFFFF, a);
        ToolGlyph.TRASH.draw(g, sx, cy - ToolGlyph.TRASH.height() / 2, color, GlassSkin.shadow());
        g.drawString(font, label, sx + ToolGlyph.TRASH.width() + 5, cy - 4, color, GlassSkin.shadow());
        g.pose().popPose();
    }

    private void drawFloatingPage(GuiGraphics g, Layout l) {
        int w = 5 * 18 + 12;
        int h = 16 + 2 * 18 + 6;
        int x = (int) mouseX - w / 2;
        int y = (int) mouseY - 8;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 300f);
        g.fill(x, y, x + w, y + h, overTrash ? 0xE0401010 : 0xE0101010);
        GlassSkin.outline(g, x, y, w, h, overTrash ? 0xFFFF6060 : GlassSkin.accent());
        GlassSkin.header(g, font, Component.translatable("creativeretabbed.tabs.page", pageFrom + 1), x + 4,
                y + 4, w - 8, 1f);
        for (int k = 0; k < PER_PAGE; k++) {
            int i = pageFrom * PER_PAGE + k;
            CreativeModeTab t = i < order.size() ? order.get(i) : null;
            int sx = x + 6 + (k % 5) * 18;
            int sy = y + 16 + (k / 5) * 18;
            GlassSkin.outline(g, sx, sy, 18, 18, 0x30FFFFFF);
            if (t != null) {
                icon(g, t, sx + 9, sy + 9, 16f);
            }
        }
        g.pose().popPose();
    }

    private void drawFloatingTab(GuiGraphics g, Layout l, CreativeModeTab held) {
        int w = l.tw;
        int h = l.th;
        int x = (int) mouseX - w / 2;
        int y = (int) mouseY - h / 2;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 300f);
        drawTab(g, held, x, y, w, h, l, true, 1f, 1.06f);
        GlassSkin.outline(g, x, y, w, h, GlassSkin.accent());
        g.pose().popPose();
    }

    // Tooltip
    private static void tooltipFrame(GuiGraphics g, int x, int y, int w, int h) {
        GlassDropdown.panel(g, x - 1, y - 1, w + 2, h + 2);
    }

    private void renderTooltip(GuiGraphics g, CreativeModeTab tab, int[] anchor) {
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        List<Section<?>> sections = id == null ? null : FancyTabSections.REGISTERED_TABS.get(id);
        boolean hasSections = sections != null && !sections.isEmpty();
        int gridH = TIP_ROWS * 18;
        int h = gridH + 16;
        int x = anchor[0] + anchor[2] + 6;
        if (x + TIP_W > width - 2) {
            x = anchor[0] - TIP_W - 6;
        }
        x = Mth.clamp(x, 2, Math.max(2, width - TIP_W - 2));
        int y = Mth.clamp(anchor[1], 2, Math.max(2, bottom + 4 - h));

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 400f);
        tooltipFrame(g, x, y, TIP_W, h);
        int gx = x + 8;
        int gy = y + 8;
        TabArrangerScreen.box(g, gx - 4, gy - 4, 162 + 8, gridH + 8, 0xFFC6C6C6, 0xFFFFFFFF, 0xFF555555);
        List<Object[]> rows = new ArrayList<>();
        if (hasSections) {
            for (int s = 0; s < sections.size() && rows.size() < TIP_ROWS; s++) {
                Section<?> section = sections.get(s);
                rows.add(new Object[] {section, null});
                List<ItemStack> stacks = section.items().getStacks();
                int rowCount = Math.min(s == 0 ? 2 : 1, Mth.positiveCeilDiv(stacks.size(), 9));
                for (int r = 0; r < rowCount && rows.size() < TIP_ROWS; r++) {
                    rows.add(new Object[] {null, stacks.subList(r * 9, Math.min(stacks.size(), r * 9 + 9))});
                }
            }
        } else if (tab.getDisplayItems() != null) {
            List<ItemStack> stacks = new ArrayList<>(tab.getDisplayItems());
            for (int r = 0; r < TIP_ROWS && r * 9 < stacks.size(); r++) {
                rows.add(new Object[] {null, stacks.subList(r * 9, Math.min(stacks.size(), r * 9 + 9))});
            }
        }
        for (int r = 0; r < TIP_ROWS; r++) {
            int ry = gy + r * 18;
            Object[] row = r < rows.size() ? rows.get(r) : null;
            if (row != null && row[0] != null) {
                Section<?> section = (Section<?>) row[0];
                SectionBanner.drawFor(g, font, gx, ry, section.id(), CrtSection.titleOf(section), false);
                continue;
            }
            @SuppressWarnings("unchecked")
            List<ItemStack> stacks = row == null ? List.of() : (List<ItemStack>) row[1];
            for (int c = 0; c < 9; c++) {
                int sx = gx + c * 18;
                g.fill(sx, ry, sx + 18, ry + 18, 0xFF8B8B8B);
                g.fill(sx, ry, sx + 17, ry + 1, 0xFF373737);
                g.fill(sx, ry + 1, sx + 1, ry + 17, 0xFF373737);
                g.fill(sx + 1, ry + 17, sx + 18, ry + 18, 0xFFFFFFFF);
                g.fill(sx + 17, ry + 1, sx + 18, ry + 17, 0xFFFFFFFF);
                if (c < stacks.size()) {
                    SafeIcon.render(g, stacks.get(c), sx + 1, ry + 1);
                }
            }
        }
        g.pose().popPose();
    }
}
