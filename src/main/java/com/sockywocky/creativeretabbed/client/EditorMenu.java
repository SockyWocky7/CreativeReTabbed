package com.sockywocky.creativeretabbed.client;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class EditorMenu {

    // Item record
    record Item(Component label, boolean danger, BooleanSupplier enabled, Runnable action, List<Item> children) {

        Item(Component label, boolean danger, BooleanSupplier enabled, Runnable action) {
            this(label, danger, enabled, action, List.of());
        }

        static Item of(Component label, Runnable action) {
            return new Item(label, false, () -> true, action);
        }

        static Item submenu(Component label, BooleanSupplier enabled, List<Item> children) {
            return new Item(label, false, enabled, () -> {}, children);
        }
    }

    record Row(int top, int height, int viewTop, int viewBottom) {

        boolean inView() {
            return 2 * (Math.min(top + height, viewBottom) - Math.max(top, viewTop)) > height;
        }

        float visibility(int from, int to) {
            int bottom = Math.max(viewBottom, viewTop + to - from);
            int over = Math.max(0, Math.max(viewTop - from, to - bottom));
            return inView() ? Math.max(0f, 1f - over / (float) EDGE_FADE) : 0f;
        }
    }

    // Constants
    private static final int ROW_H = 14;
    private static final int PAD = 3;
    private static final int TEXT_PAD = 8;
    private static final int MIN_W = 90;
    private static final int CHILD_GAP = 5;
    private static final int ARROW = CHILD_GAP + 1;
    private static final float FADE_MS = 180f;
    private static final int EDGE_FADE = 24;
    private static final int MARK_PULSES = 2;

    // State
    private final Font font;
    private final int screenW;
    private final int screenH;
    private final List<Item> items;
    private int x;
    private int y;
    private int width;
    private final int height;
    private int markedRow = -1;
    private long markedAt;
    private Supplier<GlassDropdown.Palette> palette = GlassDropdown.Palette::standard;
    private boolean centered;
    private EditorMenu child;
    private int childRow = -1;
    private Supplier<Row> anchor;
    private int anchorOffset;
    private int viewTop;
    private int viewBottom;
    private float visible = 1f;
    private float shown = 1f;
    private long lastNanos;

    // Construction
    EditorMenu(Font font, int anchorX, int anchorY, boolean alignRight, boolean above, List<Item> items,
            int screenW, int screenH) {
        this.font = font;
        this.screenW = screenW;
        this.screenH = screenH;
        this.items = items;
        int w = MIN_W;
        for (Item item : items) {
            w = Math.max(w, font.width(item.label()) + TEXT_PAD * 2);
        }
        this.width = w;
        this.height = rowTop(items.size()) + PAD;
        this.x = Mth.clamp(alignRight ? anchorX - w : anchorX, 2, Math.max(2, screenW - w - 2));
        this.y = Mth.clamp(above ? anchorY - height : anchorY, 2, Math.max(2, screenH - height - 2));
    }

    EditorMenu palette(Supplier<GlassDropdown.Palette> value) {
        this.palette = value;
        return this;
    }

    EditorMenu centered(int centerX, int minWidth, int screenW) {
        this.centered = true;
        this.width = Math.max(width, minWidth);
        this.x = Mth.clamp(centerX - width / 2, 2, Math.max(2, screenW - width - 2));
        return this;
    }

    EditorMenu markLast() {
        this.markedRow = items.size() - 1;
        this.markedAt = System.currentTimeMillis();
        return this;
    }

    // Following a scrolling row
    EditorMenu follow(Supplier<Row> row) {
        Row start = row.get();
        if (start != null) {
            this.anchor = row;
            bounds(start);
            this.y = Mth.clamp(y, viewTop + 1, Math.max(viewTop + 1, viewBottom - height - 1));
            this.anchorOffset = y - start.top();
        }
        return this;
    }

    boolean following() {
        return anchor != null;
    }

    boolean track() {
        if (anchor == null) {
            return true;
        }
        Row row = anchor.get();
        if (row == null) {
            return false;
        }
        bounds(row);
        moveBy(row.top() + anchorOffset - y);
        visible = row.visibility(y, y + extent());
        return true;
    }

    boolean hidden() {
        return visible <= 0f;
    }

    private void bounds(Row row) {
        viewTop = row.viewTop();
        viewBottom = row.viewBottom();
    }

    int left() {
        return x;
    }

    int anchorOffset() {
        return anchorOffset;
    }

    int openRow() {
        return childRow;
    }

    void reopen(int row) {
        if (row >= 0 && row < items.size() && items.get(row).enabled().getAsBoolean()) {
            openChild(row);
        }
    }

    private void moveBy(int delta) {
        y += delta;
        if (child != null) {
            child.moveBy(delta);
        }
    }

    private int extent() {
        return child == null ? height : Math.max(height, child.y - y + child.extent());
    }

    // Hit testing
    boolean contains(double mouseX, double mouseY) {
        if (anchor != null && (hidden() || mouseY < viewTop || mouseY >= viewBottom)) {
            return false;
        }
        return inside(mouseX, mouseY) || onArrow(mouseX, mouseY)
                || (child != null && child.contains(mouseX, mouseY));
    }

    private boolean onArrow(double mouseX, double mouseY) {
        if (child == null) {
            return false;
        }
        boolean right = child.x > x;
        int from = right ? x + width : child.x + child.width;
        int to = right ? child.x : x;
        int top = y + rowTop(childRow);
        return mouseX >= from && mouseX < to && mouseY >= top && mouseY < top + ROW_H;
    }

    private boolean inside(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY)) {
            return -1;
        }
        for (int i = 0; i < items.size(); i++) {
            int top = y + rowTop(i);
            if (mouseY >= top && mouseY < top + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    private int rowTop(int row) {
        return PAD + row * ROW_H;
    }

    // Rendering
    void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        fade();
        if (shown <= 0f) {
            return;
        }
        if (anchor != null) {
            g.enableScissor(0, viewTop, screenW, viewBottom);
        }
        draw(g, font, mouseX, mouseY, shown);
        if (anchor != null) {
            g.disableScissor();
        }
    }

    private void fade() {
        long now = System.nanoTime();
        float step = lastNanos == 0L ? 0f : (now - lastNanos) / 1_000_000f / FADE_MS;
        lastNanos = now;
        shown = Config.ANIM_ENABLED.get() ? Mth.approach(shown, visible, step) : visible;
    }

    private void draw(GuiGraphics g, Font font, int mouseX, int mouseY, float alpha) {
        if (alpha < 1f) {
            g.setColor(1f, 1f, 1f, alpha);
        }
        GlassDropdown.Palette colors = palette.get();
        GlassDropdown.panel(g, x, y, width, height, colors);
        int hot = contains(mouseX, mouseY) ? rowAt(mouseX, mouseY) : -1;
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            boolean enabled = item.enabled().getAsBoolean();
            int top = y + rowTop(i);
            boolean hovered = enabled && i == hot;
            GlassDropdown.row(g, x, top, width, ROW_H, hovered);
            int color = item.danger() && enabled
                    ? GlassSkin.dangerTextColor(hovered)
                    : GlassDropdown.rowText(false, enabled);
            if (i == markedRow) {
                color = MenuSkin.mixColor(color, GlassSkin.accent(), MenuTour.pulse(markedAt, MARK_PULSES));
            }
            int textX = centered ? x + (width - font.width(item.label())) / 2 : x + TEXT_PAD;
            g.drawString(font, item.label(), textX, top + (ROW_H - 8) / 2, color, GlassSkin.shadow());
        }
        if (child != null) {
            drawChild(g, font, mouseX, mouseY, alpha, colors);
        }
        g.setColor(1f, 1f, 1f, 1f);
    }

    private void drawChild(GuiGraphics g, Font font, int mouseX, int mouseY, float alpha,
            GlassDropdown.Palette colors) {
        boolean right = child.x > x;
        child.draw(g, font, mouseX, mouseY, alpha);
        if (right ? child.x == x + width + CHILD_GAP : child.x + child.width == x - CHILD_GAP) {
            g.setColor(1f, 1f, 1f, alpha);
            GlassDropdown.arrow(g, right ? x + width - 1 : x, y + rowTop(childRow) + ROW_H / 2, right ? 1 : -1, ARROW,
                    x, y, width, height, colors, rowAt(mouseX, mouseY) == childRow || onArrow(mouseX, mouseY));
        }
    }

    // Input
    boolean click(double mouseX, double mouseY) {
        if (child != null && child.contains(mouseX, mouseY)) {
            boolean used = child.click(mouseX, mouseY);
            if (!child.childOpen()) {
                closeChild();
            }
            return used;
        }
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        if (onArrow(mouseX, mouseY)) {
            return true;
        }
        int row = rowAt(mouseX, mouseY);
        boolean wasOpen = row == childRow;
        closeChild();
        if (row >= 0 && items.get(row).enabled().getAsBoolean()) {
            UiSound.click();
            Item item = items.get(row);
            if (item.children().isEmpty()) {
                item.action().run();
            } else if (!wasOpen) {
                openChild(row);
            }
        }
        return true;
    }

    MenuTour.Rect rowBounds(int row) {
        return new MenuTour.Rect(x, y + rowTop(row), width, ROW_H);
    }

    EditorMenu submenu() {
        return child;
    }

    // Submenus
    boolean childOpen() {
        return child != null;
    }

    private void openChild(int row) {
        int top = y + rowTop(row) - PAD;
        List<Item> children = items.get(row).children();
        child = new EditorMenu(font, x + width + CHILD_GAP, top, false, false, children, screenW, screenH);
        if (child.x < x + width + CHILD_GAP) {
            child = new EditorMenu(font, x - CHILD_GAP, top, true, false, children, screenW, screenH);
        }
        child.palette(palette);
        if (anchor != null) {
            child.y = Mth.clamp(child.y, viewTop + 1, Math.max(viewTop + 1, viewBottom - child.height - 1));
        }
        childRow = row;
    }

    private void closeChild() {
        child = null;
        childRow = -1;
    }
}
