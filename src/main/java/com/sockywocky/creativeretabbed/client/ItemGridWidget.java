package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.Config;

public class ItemGridWidget extends AbstractWidget {

    // Constants
    public static final int CELL = 18;
    private static final int INSET = 1;
    private static final int EDGE_FADE = 12;
    private static final long SLIDE_MS = 130;
    private static final long FADE_MS = 150;
    static final int HOVER = (0x55 << 24) | (GlassSkin.DEFAULT_ACCENT_LIT & 0x00FFFFFF);
    private static final float BADGE_Z = 300f;
    private static final String HEADER_KEY = "\u0000header:";

    // State
    private List<ItemLibrary.Entry> entries = List.of();
    private final HoverFade hoverFade = new HoverFade();
    private final List<Row> rows = new ArrayList<>();
    private int builtCols = -1;
    private Consumer<ItemLibrary.Entry> onClick = e -> {};
    private ToIntFunction<ItemLibrary.Entry> placedCount = e -> 0;
    private int scrollRow;
    private final SmoothScroll rowGlide = new SmoothScroll();
    private float glideTopPx;

    private boolean animate;
    private boolean justEnabled;
    boolean iconsLoose;
    final List<ItemShake.Home> drawnIcons = new ArrayList<>();
    private final Map<String, Cell> anims = new HashMap<>();

    // Row and cell types
    private record Row(Component header, int from, int to) {}

    private static final class Cell {
        float fromX;
        float fromY;
        int toX;
        int toY;
        long moveStart;
        long appearStart;
    }

    // Construction
    public ItemGridWidget(int x, int y, int width, int height) {
        super(x, y, width, height, Component.empty());
    }

    // Setters
    public void setEntries(List<ItemLibrary.Entry> list) {
        this.entries = list == null ? List.of() : list;
        this.builtCols = -1;
        this.scrollRow = 0;
        rowGlide.jumpTo(0);
        anims.clear();
    }

    public void setOnClick(Consumer<ItemLibrary.Entry> handler) {
        this.onClick = handler == null ? e -> {} : handler;
    }

    public void setPlacedCount(ToIntFunction<ItemLibrary.Entry> counter) {
        this.placedCount = counter == null ? e -> 0 : counter;
    }

    // Placed count badge
    private void drawPlacedBadge(GuiGraphics g, ItemLibrary.Entry entry, int x, int y, int w) {
        int count = placedCount.applyAsInt(entry);
        if (count <= 0) {
            return;
        }
        String text = count > 99 ? "99+" : String.valueOf(count);
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, BADGE_Z);
        g.drawString(font, text, x + w - 1 - font.width(text), y + CELL - 9,
                0xDDE0E0E0, true);
        g.pose().popPose();
    }

    // Animation toggle
    public void setAnimate(boolean value) {
        if (value && !animate) {
            justEnabled = true;
        }
        if (!value) {
            anims.clear();
        }
        animate = value;
    }

    // Layout queries
    public int columns() {
        return Math.max(1, (this.width - 8) / CELL);
    }

    static int columnX(int col, int cols, int gridW) {
        return col * Math.max(gridW, cols * CELL) / cols;
    }

    static int columnW(int col, int cols, int gridW) {
        return columnX(col + 1, cols, gridW) - columnX(col, cols, gridW);
    }

    int columnX(int col) {
        return columnX(col, columns(), this.width - 8);
    }

    int columnW(int col) {
        return columnW(col, columns(), this.width - 8);
    }

    private int columnAt(double localX) {
        if (localX < 0) {
            return -1;
        }
        int col = 0;
        while (col < columns() && localX >= columnX(col + 1)) {
            col++;
        }
        return col;
    }

    public int visibleRows() {
        return Math.max(1, this.height / CELL);
    }

    private int drawnRows() {
        return Math.max(1, (this.height + CELL - 1) / CELL);
    }

    public int totalRows() {
        return rows().size();
    }

    // Row building
    private List<Row> rows() {
        int cols = columns();
        if (cols != builtCols) {
            builtCols = cols;
            rows.clear();
            List<ItemLibrary.Group> groups = Config.libraryGroupByMod()
                    ? ItemLibrary.grouped(entries) : List.of();
            if (groups.size() > 1) {
                int start = 0;
                for (ItemLibrary.Group group : groups) {
                    rows.add(new Row(Component.literal(group.displayName()), start, start));
                    addItemRows(start, start + group.entries().size(), cols);
                    start += group.entries().size();
                }
            } else {
                addItemRows(0, entries.size(), cols);
            }
        }
        return rows;
    }

    private void addItemRows(int from, int to, int cols) {
        for (int i = from; i < to; i += cols) {
            rows.add(new Row(null, i, Math.min(to, i + cols)));
        }
    }

    private int maxScrollRow() {
        return Math.max(0, totalRows() - visibleRows());
    }

    // Hit testing
    public ItemLibrary.Entry entryAt(double mouseX, double mouseY) {
        if (!isMouseOver(mouseX, mouseY)) {
            return null;
        }
        int col = columnAt(mouseX - this.getX() - INSET);
        float top = animate ? scrollRow * (float) CELL : glideTopPx;
        int row = (int) Math.floor((mouseY - this.getY() + top) / CELL);
        List<Row> layout = rows();
        if (col < 0 || col >= columns() || row < 0 || row >= layout.size()) {
            return null;
        }
        Row r = layout.get(row);
        int index = r.from() + col;
        return r.header() == null && index < r.to() ? entries.get(index) : null;
    }

    public int[] firstItemCell() {
        float top = animate ? scrollRow * (float) CELL : glideTopPx;
        List<Row> layout = rows();
        for (int i = 0; i < layout.size(); i++) {
            Row r = layout.get(i);
            if (r.header() == null && r.from() < r.to()) {
                int y = Math.round(this.getY() + i * CELL - top);
                if (y < this.getY() || y + CELL > this.getY() + this.height) {
                    return null;
                }
                return new int[] {this.getX() + INSET, y};
            }
        }
        return null;
    }

    // Rendering
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderGrid(g, mouseX, mouseY);
    }

    // Grid frame
    @SuppressWarnings("deprecation")
    private void renderGrid(GuiGraphics g, int mouseX, int mouseY) {
        this.scrollRow = Mth.clamp(this.scrollRow, 0, maxScrollRow());
        rowGlide.setTarget(scrollRow * (double) CELL);
        glideTopPx = (float) rowGlide.advance();
        int cols = columns();

        IconAtlas.uploadPending(g);
        drawnIcons.clear();
        g.enableScissor(this.getX(), this.getY(), this.getX() + this.width, this.getY() + this.height);
        if (animate) {
            hoverFade.frame(null);
            g.drawManaged(() -> renderAnimated(g, cols, drawnRows(), mouseX, mouseY));
        } else {
            g.drawManaged(() -> renderStatic(g, cols, mouseX, mouseY));
        }
        g.disableScissor();

        g.drawManaged(() -> {
            renderEdgeFades(g);
            renderScrollbar(g, mouseX, mouseY);
        });
    }

    // Static rendering
    private void renderStatic(GuiGraphics g, int cols, int mouseX, int mouseY) {
        List<Row> layout = rows();
        int firstRow = Math.max(0, (int) Math.floor(glideTopPx / CELL));
        int lastRow = Math.min(layout.size() - 1, (int) Math.floor((glideTopPx + this.height) / CELL));

        SafeIcon.beginBatch();
        for (int row = firstRow; row <= lastRow; row++) {
            Row r = layout.get(row);
            if (r.header() != null) {
                continue;
            }
            int y = this.getY() + Math.round(row * CELL - glideTopPx);
            for (int index = r.from(); index < r.to(); index++) {
                int col = index - r.from();
                int x = this.getX() + INSET + columnX(col);
                int w = columnW(col);
                TabEditorScreen.drawCell(g, x, y, w, false);
                ItemStack stack = entries.get(index).stack();
                int iconX = x + (w - 16) / 2;
                drawnIcons.add(new ItemShake.Home(entries.get(index).id(), stack, iconX, y + 1));
                if (!iconsLoose && !IconAtlas.queue(stack, iconX, y + 1)) {
                    SafeIcon.batched(g, stack, iconX, y + 1);
                }
            }
        }
        SafeIcon.endBatch(g);
        IconAtlas.flushQuads(g);

        boolean inside = isMouseOver(mouseX, mouseY);
        ItemLibrary.Entry hovered = null;
        for (int row = firstRow; inside && hovered == null && row <= lastRow; row++) {
            Row r = layout.get(row);
            int y = this.getY() + Math.round(row * CELL - glideTopPx);
            if (r.header() != null || mouseY < y || mouseY >= y + CELL) {
                continue;
            }
            int index = r.from() + columnAt(mouseX - this.getX() - INSET);
            if (mouseX >= this.getX() + INSET && index < r.to()) {
                hovered = entries.get(index);
            }
        }
        hoverFade.frame(hovered);
        int hover = MenuSkin.accent(HOVER);
        for (int row = firstRow; row <= lastRow; row++) {
            Row r = layout.get(row);
            int y = this.getY() + Math.round(row * CELL - glideTopPx);
            if (r.header() != null) {
                drawHeader(g, r, y, cols);
                continue;
            }
            for (int index = r.from(); index < r.to(); index++) {
                int x = this.getX() + INSET + columnX(index - r.from());
                int w = columnW(index - r.from());
                ItemLibrary.Entry entry = entries.get(index);
                int wash = hoverFade.tint(hover, entry);
                if (wash != 0) {
                    fillOverIcon(g, x + 1, y + 1, x + w - 1, y + CELL - 1, wash);
                }
                if (entry == hovered) {
                    drawPlacedBadge(g, entry, x, y, w);
                }
            }
        }
    }

    // Drawing helpers
    private void drawHeader(GuiGraphics g, Row r, int y, int cols) {
        Font font = Minecraft.getInstance().font;
        GlassSkin.header(g, font, r.header(), this.getX() + INSET, y + (CELL - 8) / 2, Math.max(this.width - 8, cols * CELL), 1f);
    }

    private static void fillOverIcon(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(RenderType.guiOverlay(), x1, y1, x2, y2, color);
    }

    // Animated rendering
    private void renderAnimated(GuiGraphics g, int cols, int drawn, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        List<Row> layout = rows();
        int last = Math.min(layout.size(), scrollRow + drawn);
        Set<String> live = new HashSet<>();
        for (int row = scrollRow; row < last; row++) {
            Row r = layout.get(row);
            int ty = (row - scrollRow) * CELL;
            if (r.header() != null) {
                String key = HEADER_KEY + r.header().getString();
                live.add(key);
                Cell cell = slide(key, Math.max(this.width - 8, cols * CELL), ty, now);
                float t = ease(cell.moveStart, now, SLIDE_MS);
                int width = Math.round(Mth.lerp(t, cell.fromX, cell.toX));
                int dy = this.getY() + Math.round(Mth.lerp(t, cell.fromY, cell.toY));
                Font font = Minecraft.getInstance().font;
                GlassSkin.header(g, font, r.header(), this.getX() + INSET, dy + (CELL - 8) / 2, width, 1f);
                continue;
            }
            for (int index = r.from(); index < r.to(); index++) {
                ItemLibrary.Entry entry = entries.get(index);
                String id = entry.id();
                live.add(id);
                int tx = INSET + columnX(index - r.from());
                int w = columnW(index - r.from());

                Cell cell = slide(id, tx, ty, now);

                float t = ease(cell.moveStart, now, SLIDE_MS);
                int dx = this.getX() + Math.round(Mth.lerp(t, cell.fromX, cell.toX));
                int dy = this.getY() + Math.round(Mth.lerp(t, cell.fromY, cell.toY));

                TabEditorScreen.drawCell(g, dx, dy, w, false);
                drawnIcons.add(new ItemShake.Home(id, entry.stack(), dx + (w - 16) / 2, dy + 1));
                if (!iconsLoose) {
                    SafeIcon.render(g, entry.stack(), dx + (w - 16) / 2, dy + 1);
                }
                if (isMouseOver(mouseX, mouseY) && mouseX >= dx && mouseX < dx + w
                        && mouseY >= dy && mouseY < dy + CELL) {
                    drawPlacedBadge(g, entry, dx, dy, w);
                }
                float fade = Mth.clamp((now - cell.appearStart) / (float) FADE_MS, 0f, 1f);
                if (fade < 1f) {
                    int a = Math.round((1f - fade) * 0xDD);
                    fillOverIcon(g, dx + 1, dy + 1, dx + w - 1, dy + CELL - 1, a << 24);
                }
            }
        }
        // Drop animations for cells no longer shown
        anims.keySet().retainAll(live);
        justEnabled = false;
    }

    // Slide tracking
    private Cell slide(String key, int tx, int ty, long now) {
        Cell cell = anims.get(key);
        if (cell == null) {
            cell = new Cell();
            cell.fromX = tx;
            cell.fromY = ty;
            cell.toX = tx;
            cell.toY = ty;
            cell.moveStart = now - SLIDE_MS;
            cell.appearStart = justEnabled ? now - FADE_MS : now;
            anims.put(key, cell);
        } else if (cell.toX != tx || cell.toY != ty) {
            float moved = ease(cell.moveStart, now, SLIDE_MS);
            cell.fromX = Mth.lerp(moved, cell.fromX, cell.toX);
            cell.fromY = Mth.lerp(moved, cell.fromY, cell.toY);
            cell.toX = tx;
            cell.toY = ty;
            cell.moveStart = now;
        }
        return cell;
    }

    // Edge fades and scrollbar
    private void renderEdgeFades(GuiGraphics g) {
        int x1 = this.getX();
        int x2 = this.getX() + this.width;
        int top = this.getY();
        int bottom = this.getY() + this.height;
        if (scrollRow > 0) {
            g.fillGradient(RenderType.guiOverlay(), x1, top, x2, top + EDGE_FADE, 0x90000000, 0x00000000, 0);
        }
        if (scrollRow < maxScrollRow()) {
            g.fillGradient(RenderType.guiOverlay(), x1, bottom - EDGE_FADE, x2, bottom, 0x00000000, 0x90000000, 0);
        }
    }

    // Scrollbar
    public boolean overScrollbar(double mouseX, double mouseY) {
        int max = maxScrollRow();
        if (max <= 0) {
            return false;
        }
        int trackX = this.getX() + this.width - 6;
        return mouseX >= trackX && mouseX < trackX + 6
                && mouseY >= this.getY() && mouseY < this.getY() + this.height;
    }

    public void dragScrollbar(double mouseY) {
        int max = maxScrollRow();
        if (max <= 0) {
            return;
        }
        int thumbH = Math.max(8, this.height * visibleRows() / Math.max(1, totalRows()));
        float usable = Math.max(1, this.height - thumbH);
        float frac = (float) (mouseY - this.getY() - thumbH / 2.0) / usable;
        scrollRow = Mth.clamp(Math.round(frac * max), 0, max);
        rowGlide.setTarget(scrollRow * (double) CELL);
    }

    private void renderScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        int max = maxScrollRow();
        if (max <= 0) {
            return;
        }
        int trackX = this.getX() + this.width - 6;
        int thumbH = Math.max(8, this.height * visibleRows() / Math.max(1, totalRows()));
        float rowPos = glideTopPx / CELL;
        int thumbY = this.getY() + Math.round((this.height - thumbH) * rowPos / max);
        Scrollbar.paint(g, trackX, this.getY(), 6, this.height, thumbY, thumbH,
                overScrollbar(mouseX, mouseY));
    }

    // Easing
    private static float ease(long start, long now, long dur) {
        float t = Mth.clamp((now - start) / (float) dur, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    // Tooltip
    public Component tooltipAt(double mouseX, double mouseY) {
        ItemLibrary.Entry entry = entryAt(mouseX, mouseY);
        return entry == null ? null : entry.stack().getHoverName();
    }

    // Clicks and wheel
    @Override
    public void onClick(double mouseX, double mouseY) {
        ItemLibrary.Entry entry = entryAt(mouseX, mouseY);
        if (entry != null) {
            onClick.accept(entry);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }
        int max = maxScrollRow();
        scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, max);
        return true;
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
    }
}
