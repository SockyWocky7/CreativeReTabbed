package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.client.bannerstudio.ColorField;
import com.sockywocky.creativeretabbed.client.bannerstudio.NamePool;
import com.sockywocky.creativeretabbed.client.bannerstudio.Recolor;
import com.sockywocky.creativeretabbed.client.bannerstudio.StudioDoc;
import com.sockywocky.creativeretabbed.client.bannerstudio.StudioPresets;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileLook;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileSet;
import com.sockywocky.creativeretabbed.client.bannerstudio.WallLayout;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class BannerStudioScreen extends Screen
        implements BannerStudioFlyouts.PointHost, BannerStudioFlyouts.AdjustHost, BannerStudioFlyouts.LookHost {
    // Constants
    private static final String K = BannerStudioFlyouts.K;
    private static final int M = 6;
    private static final int TOOL = 18;
    private static final int ROW = 20;
    private static final int GAP = 2;
    private static final int TOP = 20;
    private static final int CHECK = 8;
    private static final int POINT_R = 5;
    private static final int PREVIEW_CAP = 1280;
    private static final long AUTOSAVE_MS = 3000;
    private static final long SCROLL_MERGE_MS = 600;
    private static final int[][] CANVAS_PRESETS = {{1920, 1080}, {1280, 720}, {1024, 1024}, {512, 512}, {256, 256}};

    // Types
    private enum Tool { POINT, PAN, WALL }

    private record LayoutKey(int w, int h, float scale, float rotation, float ox, float oy, float rowGap, float colGap,
            float stagger, long seed, boolean onePerMod, int poolHash) {}

    private record PreviewKey(StudioDoc doc, WallLayout layout, int w, int h) {}

    private record Label(AbstractWidget widget, Supplier<Component> text) {}

    private static final int CELL_PAD = 6;
    private final Map<AbstractWidget, Integer> cellWidths = new IdentityHashMap<>();

    // Document state
    private StudioDoc doc;
    private final UndoStack<StudioDoc> undo = new UndoStack<>();
    private StudioDoc gestureStart;
    private long lastScrollPush;
    private Tool tool = Tool.POINT;

    // Wall and preview state
    private final BannerStudioTiles tiles = new BannerStudioTiles();
    private int lookX;
    private int lookY;
    private List<String> labels;
    private boolean labelsOnePerMod;
    private StudioDoc.Pool labelsPool;
    private List<String> order = List.of();
    private WallLayout layout;
    private LayoutKey layoutKey;
    private BannerStudioPreview preview;
    private PreviewKey previewKey;

    // View state
    private float zoom = 1f;
    private float panX;
    private float panY;
    private int areaX;
    private int areaY;
    private int areaW;
    private int areaH;

    // Pointer state
    private int dragPoint = -1;
    private int selectedPoint = -1;
    private double pressX;
    private double pressY;
    private boolean dragMoved;
    private boolean panning;
    private boolean wallDragging;
    private boolean wallMoving;
    private double wallStartAngle;
    private float wallStartRotation;

    // Popups and widgets
    private BannerStudioFlyouts.Flyout flyout;
    private EditorMenu menu;
    private final List<Label> labelsToRefresh = new ArrayList<>();
    private GlassButton exportButton;
    private ToolIconButton moreButton;

    // Save state
    private boolean dirty;
    private boolean rebuildPending;
    private AbstractWidget canvasButton;
    private long lastSave;
    private long openedAt;

    // Construction
    public BannerStudioScreen() {
        super(Component.translatable(K + "title"));
        this.doc = BannerStudioStore.loadAutosave();
    }

    // Setup
    @Override
    protected void init() {
        if (preview == null) {
            preview = new BannerStudioPreview();
            previewKey = null;
        }
        openedAt = Util.getMillis();
        labelsToRefresh.clear();
        areaX = M + TOOL + M;
        areaY = TOP;
        areaW = this.width - M - areaX;
        initRail();
        initStrip();
    }

    // Left tool rail
    private void initRail() {
        int y = TOP;
        addRenderableWidget(railTool(y, ToolGlyph.POINT, "tool.point", Tool.POINT));
        y += TOOL + GAP;
        addRenderableWidget(railTool(y, ToolGlyph.PAN, "tool.pan", Tool.PAN));
        y += TOOL + GAP;
        addRenderableWidget(railTool(y, ToolGlyph.ROTATE, "tool.wall", Tool.WALL));
        y += TOOL + GAP;
        ToolGlyph maskGlyph = switch (doc.mask()) {
            case RECT -> ToolGlyph.MASK_RECT;
            case ROUNDED -> ToolGlyph.MASK_ROUNDED;
            case CIRCLE -> ToolGlyph.MASK_CIRCLE;
        };
        Component maskLabel = Component.translatable(K + "tool.mask",
                Component.translatable(K + "mask." + doc.mask().name().toLowerCase(Locale.ROOT)));
        ToolIconButton mask = new ToolIconButton(M, y, TOOL, maskGlyph, maskLabel, b -> cycleMask());
        mask.setTooltip(Tooltip.create(maskLabel));
        addRenderableWidget(mask);
        y += TOOL + GAP * 4;
        ToolIconButton undoButton = new ToolIconButton(M, y, TOOL, ToolGlyph.UNDO,
                Component.translatable("creativeretabbed.undo.tooltip"), b -> undo());
        undoButton.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.undo.tooltip")));
        addRenderableWidget(undoButton);
        y += TOOL + GAP;
        ToolIconButton redoButton = new ToolIconButton(M, y, TOOL, ToolGlyph.REDO,
                Component.translatable("creativeretabbed.redo.tooltip"), b -> redo());
        redoButton.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.redo.tooltip")));
        addRenderableWidget(redoButton);
        y += TOOL + GAP * 4;
        moreButton = new ToolIconButton(M, y, TOOL, ToolGlyph.MORE,
                Component.translatable("creativeretabbed.tabs.more"), b -> openMenu());
        addRenderableWidget(moreButton);
    }

    private ToolIconButton railTool(int y, ToolGlyph glyph, String key, Tool which) {
        Component label = Component.translatable(K + key);
        ToolIconButton b = new ToolIconButton(M, y, TOOL, glyph, label, x -> tool = which).lit(() -> tool == which);
        b.setTooltip(Tooltip.create(Component.translatable(K + key + ".hint")));
        return b;
    }

    // Bottom option strip
    private void initStrip() {
        int x0 = areaX;
        int w = areaW;
        cellWidths.clear();
        List<AbstractWidget> row1 = new ArrayList<>();
        row1.add(sized(GlassButton.of(Component.translatable(K + "look"), this::openLook).size(10, ROW).build(),
                Component.translatable(K + "look")));
        row1.add(sized(labelled(new CycleActionButton(0, 0, 10, ROW, Component.empty(), this::cyclePool,
                this::cyclePool), () -> Component.translatable(K + "pool", Component.translatable(
                        doc.pool() == StudioDoc.Pool.ALL ? K + "pool.all" : K + "pool.installed"))),
                Component.translatable(K + "pool", Component.translatable(K + "pool.all")),
                Component.translatable(K + "pool", Component.translatable(K + "pool.installed"))));
        row1.add(sized(labelled(new CycleActionButton(0, 0, 10, ROW, Component.empty(), this::cycleSampling,
                this::cycleSampling), () -> Component.translatable(K + "sampling",
                Component.translatable(doc.sampling() == StudioDoc.Sampling.PER_BANNER
                        ? K + "sampling.perBanner" : K + "sampling.continuous"))),
                Component.translatable(K + "sampling", Component.translatable(K + "sampling.perBanner")),
                Component.translatable(K + "sampling", Component.translatable(K + "sampling.continuous"))));
        row1.add(sized(slider(1, 16, () -> doc.scale(), v -> edit(doc.withScale((float) v)),
                v -> Math.round(v * 10) / 10.0, v -> {
                    String n = v == Math.rint(v) ? String.format(Locale.ROOT, "%.0fx", v)
                            : String.format(Locale.ROOT, "%.1fx", v);
                    return v == Math.rint(v) ? Component.translatable(K + "scale", n)
                            : Component.translatable(K + "scale", Component.translatable(K + "scale.uneven", n));
                }), Component.translatable(K + "scale", "16x"),
                Component.translatable(K + "scale", Component.translatable(K + "scale.uneven", "2.5x"))));
        row1.add(sized(slider(-90, 90, () -> doc.rotation(), v -> edit(doc.withRotation((float) v)), Math::rint,
                v -> Component.translatable(K + "rotation", Math.round(v))),
                Component.translatable(K + "rotation", -90)));
        row1.add(sized(slider(0, 8, () -> doc.colGap(), v -> edit(doc.withGaps((float) v, (float) v)), Math::rint,
                v -> Component.translatable(K + "gap", Math.round(v))),
                Component.translatable(K + "gap", 8)));
        row1.add(sized(slider(0, 1, () -> doc.stagger(), v -> edit(doc.withStagger((float) v)),
                v -> Math.round(v * 100) / 100.0, v -> Component.translatable(K + "stagger", Math.round(v * 100))),
                Component.translatable(K + "stagger", 100)));

        List<AbstractWidget> row2 = new ArrayList<>();
        row2.add(sized(GlassButton.of(Component.translatable(K + "reroll"), b -> reroll()).size(10, ROW).build(),
                Component.translatable(K + "reroll")));
        Button seed = GlassButton.of(Component.empty(), b -> openSeed(b)).size(10, ROW).build();
        row2.add(sized(labelled(seed, () -> Component.translatable(K + "seed", Long.toString(doc.seed()))),
                Component.translatable(K + "seed", "00000000")));
        row2.add(sized(GlassButton.of(Component.translatable(K + "adjust"), this::openAdjust).size(10, ROW).build(),
                Component.translatable(K + "adjust")));
        canvasButton = labelled(new CycleActionButton(0, 0, 10, ROW, Component.empty(), () -> cycleCanvas(1),
                () -> cycleCanvas(-1)), () -> Component.translatable(K + "canvas", canvasLabel()));
        row2.add(sized(canvasButton, Component.translatable(K + "canvas", "0000x0000")));
        if (doc.mask() == StudioDoc.Mask.ROUNDED) {
            row2.add(sized(slider(0, 0.5, () -> doc.cornerRadius(), v -> edit(doc.withCornerRadius((float) v)),
                    v -> Math.round(v * 100) / 100.0, v -> Component.translatable(K + "corner", Math.round(v * 100))),
                    Component.translatable(K + "corner", 50)));
        }
        Component[] backgrounds = new Component[StudioDoc.Background.values().length];
        for (StudioDoc.Background value : StudioDoc.Background.values()) {
            backgrounds[value.ordinal()] = Component.translatable(K + "background",
                    Component.translatable(K + "background." + value.name().toLowerCase(Locale.ROOT)));
        }
        row2.add(sized(labelled(new CycleActionButton(0, 0, 10, ROW, Component.empty(), () -> cycleBackground(1),
                () -> cycleBackground(-1)), () -> Component.translatable(K + "background",
                Component.translatable(K + "background." + doc.background().name().toLowerCase(Locale.ROOT)))),
                backgrounds));
        exportButton = GlassButton.of(Component.translatable(K + "export"), b -> export()).size(10, ROW).build();
        row2.add(sized(exportButton, Component.translatable(K + "export")));
        layoutStrip(row1, row2, x0, w);
        refreshLabels();
    }

    // Widget helpers
    private AbstractWidget labelled(AbstractWidget widget, Supplier<Component> text) {
        labelsToRefresh.add(new Label(widget, text));
        return widget;
    }

    private AbstractWidget slider(double min, double max, java.util.function.DoubleSupplier get,
            java.util.function.DoubleConsumer set, java.util.function.DoubleUnaryOperator snap,
            java.util.function.DoubleFunction<Component> message) {
        return new LayerWidgets.ValueSlider(0, 0, 10, ROW, min, max, get, set, snap, message);
    }

    private AbstractWidget sized(AbstractWidget widget, Component... labels) {
        int widest = 0;
        for (Component label : labels) {
            widest = Math.max(widest, this.font.width(label));
        }
        cellWidths.put(widget, widest + CELL_PAD * 2);
        return widget;
    }

    private int neededWidth(List<AbstractWidget> row) {
        int total = GAP * (row.size() - 1);
        for (AbstractWidget widget : row) {
            total += cellWidths.get(widget);
        }
        return total;
    }

    private void layoutStrip(List<AbstractWidget> first, List<AbstractWidget> second, int x0, int w) {
        List<List<AbstractWidget>> rows = new ArrayList<>();
        if (neededWidth(first) <= w && neededWidth(second) <= w) {
            rows.add(first);
            rows.add(second);
        } else {
            List<AbstractWidget> all = new ArrayList<>(first);
            all.addAll(second);
            List<AbstractWidget> row = new ArrayList<>();
            for (AbstractWidget widget : all) {
                row.add(widget);
                if (row.size() > 1 && neededWidth(row) > w) {
                    row.remove(row.size() - 1);
                    rows.add(row);
                    row = new ArrayList<>(List.of(widget));
                }
            }
            rows.add(row);
        }
        int height = rows.size() * ROW + (rows.size() - 1) * GAP;
        areaH = this.height - M - height - M - areaY;
        int y = this.height - M - height;
        for (List<AbstractWidget> row : rows) {
            layoutRow(row, x0, y, w);
            y += ROW + GAP;
        }
    }

    private void layoutRow(List<AbstractWidget> row, int x0, int y, int w) {
        int n = row.size();
        int spare = (w - neededWidth(row)) / n;
        int x = x0;
        for (int i = 0; i < n; i++) {
            AbstractWidget widget = row.get(i);
            int ww = i == n - 1 ? x0 + w - x : cellWidths.get(widget) + spare;
            widget.setX(x);
            widget.setY(y);
            widget.setWidth(ww);
            widget.setHeight(ROW);
            addRenderableWidget(widget);
            x += ww + GAP;
        }
    }

    private void refreshLabels() {
        for (Label l : labelsToRefresh) {
            l.widget().setMessage(l.text().get());
        }
    }

    private Component canvasLabel() {
        for (int[] p : CANVAS_PRESETS) {
            if (p[0] == doc.canvasW() && p[1] == doc.canvasH()) {
                return Component.literal(p[0] + "x" + p[1]);
            }
        }
        return Component.translatable(K + "canvas.customSize", doc.canvasW() + "x" + doc.canvasH());
    }

    // Document edits
    private void edit(StudioDoc next) {
        if (next.equals(doc)) {
            return;
        }
        doc = next;
        dirty = true;
        refreshLabels();
    }

    private void commit(StudioDoc next) {
        if (next.equals(doc)) {
            return;
        }
        undo.push(doc);
        doc = next;
        dirty = true;
        refreshLabels();
    }

    // Undo and redo
    private void undo() {
        gestureStart = null;
        if (undo.canUndo()) {
            doc = undo.undo(doc);
            afterStructuralChange();
        }
    }

    private void redo() {
        gestureStart = null;
        if (undo.canRedo()) {
            doc = undo.redo(doc);
            afterStructuralChange();
        }
    }

    private void afterStructuralChange() {
        dirty = true;
        selectedPoint = -1;
        flyout = null;
        rebuildPending = true;
    }

    // Option cycling
    private void cycleMask() {
        StudioDoc.Mask[] all = StudioDoc.Mask.values();
        edit(doc.withMask(all[(doc.mask().ordinal() + 1) % all.length]));
        rebuildPending = true;
    }

    private void cyclePool() {
        edit(doc.withPool(doc.pool() == StudioDoc.Pool.ALL ? StudioDoc.Pool.INSTALLED : StudioDoc.Pool.ALL));
    }

    private void cycleSampling() {
        edit(doc.withSampling(doc.sampling() == StudioDoc.Sampling.PER_BANNER
                ? StudioDoc.Sampling.CONTINUOUS : StudioDoc.Sampling.PER_BANNER));
    }

    private void cycleBackground(int step) {
        StudioDoc.Background[] all = StudioDoc.Background.values();
        edit(doc.withBackground(all[Math.floorMod(doc.background().ordinal() + step, all.length)]));
    }

    private void cycleCanvas(int step) {
        int current = -1;
        for (int i = 0; i < CANVAS_PRESETS.length; i++) {
            if (CANVAS_PRESETS[i][0] == doc.canvasW() && CANVAS_PRESETS[i][1] == doc.canvasH()) {
                current = i;
            }
        }
        int slots = CANVAS_PRESETS.length + 1;
        int next = Math.floorMod((current < 0 ? CANVAS_PRESETS.length : current) + step, slots);
        if (next == CANVAS_PRESETS.length) {
            openCustomCanvas();
            return;
        }
        edit(doc.withCanvas(CANVAS_PRESETS[next][0], CANVAS_PRESETS[next][1]));
        resetView();
    }

    // Custom canvas size
    private void openCustomCanvas() {
        AbstractWidget anchor = canvasButton;
        openFlyout(new BannerStudioFlyouts.TextFlyout(this.font, doc.canvasW() + "x" + doc.canvasH(), 11, text -> {
            String[] parts = text.toLowerCase(Locale.ROOT).replace(" ", "").split("x");
            if (parts.length != 2) {
                return false;
            }
            try {
                edit(doc.withCanvas(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                resetView();
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }, anchor == null ? areaX : anchor.getX(), (anchor == null ? this.height : anchor.getY()) - 30, this.width,
                this.height));
    }

    private void reroll() {
        edit(doc.withSeed(ThreadLocalRandom.current().nextLong()));
    }

    private void openSeed(Button anchor) {
        openFlyout(new BannerStudioFlyouts.TextFlyout(this.font, Long.toString(doc.seed()), 24, text -> {
            String t = text.trim();
            if (t.isEmpty()) {
                return false;
            }
            long value;
            try {
                value = Long.parseLong(t);
            } catch (NumberFormatException e) {
                value = t.hashCode();
            }
            edit(doc.withSeed(value));
            return true;
        }, anchor.getX(), anchor.getY() - 30, this.width, this.height));
    }

    private void openAdjust(Button anchor) {
        openFlyout(new BannerStudioFlyouts.AdjustFlyout(this, anchor.getX(), anchor.getY() - 132, this.width,
                this.height));
    }

    // Menu actions
    private void openMenu() {
        List<EditorMenu.Item> items = new ArrayList<>();
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.new"), () -> {
            commit(StudioDoc.defaults(ThreadLocalRandom.current().nextLong()));
            afterStructuralChange();
            resetView();
        }));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.open"), this::openDocMenu));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.saveAs"), this::openSaveAs));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.duplicate"), () -> {
            commit(doc.withName(BannerStudioStore.freeName(doc.name() + " copy", doc.name())));
            saveNamed();
        }));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.thumbnail"), () -> {
            commit(StudioPresets.thumbnail(ThreadLocalRandom.current().nextLong()));
            afterStructuralChange();
            resetView();
        }));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.resetField"),
                () -> commit(doc.withPoints(StudioDoc.defaults(0L).points()).withSmoothness(2.2f)
                        .withAdjust(Recolor.Adjust.NEUTRAL))));
        items.add(EditorMenu.Item.of(Component.translatable(K + "menu.openFolder"), this::openExportFolder));
        menu = new EditorMenu(this.font, moreButton.getX() + TOOL + 2, moreButton.getY(), false, false, items,
                this.width, this.height);
    }

    private void openDocMenu() {
        List<String> names = BannerStudioStore.list();
        List<EditorMenu.Item> items = new ArrayList<>();
        if (names.isEmpty()) {
            items.add(new EditorMenu.Item(Component.translatable(K + "menu.noDocs"), false, () -> false, () -> {}));
        }
        for (String name : names) {
            items.add(EditorMenu.Item.of(Component.literal(name), () -> {
                commit(BannerStudioStore.load(name));
                afterStructuralChange();
                resetView();
            }));
        }
        menu = new EditorMenu(this.font, moreButton.getX() + TOOL + 2, moreButton.getY(), false, false, items,
                this.width, this.height);
    }

    private void openSaveAs() {
        openFlyout(new BannerStudioFlyouts.TextFlyout(this.font, doc.name(), 48, text -> {
            if (text.isBlank()) {
                return false;
            }
            edit(doc.withName(BannerStudioStore.freeName(text.trim(), doc.name())));
            saveNamed();
            return true;
        }, moreButton.getX() + TOOL + 2, moreButton.getY(), this.width, this.height));
    }

    private void saveNamed() {
        if (BannerStudioStore.save(doc)) {
            Feedback.info(Component.translatable(K + "saved", doc.name()));
        } else {
            Feedback.error(Component.translatable(K + "saveFailed"));
        }
    }

    private void openExportFolder() {
        try {
            Files.createDirectories(BannerStudioExport.folder());
            Util.getPlatform().openPath(BannerStudioExport.folder());
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to open banner studio export folder", e);
        }
    }

    // Export
    private void export() {
        if (!canExport()) {
            return;
        }
        BannerStudioExport.start(doc, layout, snapshot());
    }

    private boolean canExport() {
        return layout != null && !order.isEmpty() && tiles != null && tiles.ready(layout.names())
                && !BannerStudioExport.running();
    }

    private TileSet snapshot() {
        Map<String, TileSet.Tile> copy = new HashMap<>();
        for (String name : layout.names()) {
            TileSet.Tile t = tiles.get(name);
            if (t != null) {
                copy.put(name, t);
            }
        }
        return copy::get;
    }

    // Wall layout
    private void ensureLayout() {
        if (labels == null || labelsOnePerMod != doc.onePerMod() || labelsPool != doc.pool()) {
            labels = BannerStudioPool.labels(doc.onePerMod(), doc.pool() == StudioDoc.Pool.INSTALLED);
            labelsOnePerMod = doc.onePerMod();
            labelsPool = doc.pool();
            layoutKey = null;
        }
        LayoutKey key = new LayoutKey(doc.canvasW(), doc.canvasH(), doc.scale(), doc.rotation(), doc.originX(),
                doc.originY(), doc.rowGap(), doc.colGap(), doc.stagger(), doc.seed(), doc.onePerMod(),
                labels.hashCode());
        if (key.equals(layoutKey)) {
            return;
        }
        order = NamePool.prepare(labels, doc.seed());
        layout = WallLayout.build(doc, order, tiles::widthOf);
        layoutKey = key;
    }

    // Ticking and autosave
    @Override
    public void tick() {
        super.tick();
        if (rebuildPending) {
            rebuildPending = false;
            rebuildWidgets();
        }
        ensureLayout();
        tiles.ensure(layout.names());
        long now = Util.getMillis();
        if (dirty && now - lastSave > AUTOSAVE_MS) {
            dirty = !BannerStudioStore.saveAutosave(doc);
            if (dirty) {
                Feedback.error(Component.translatable(K + "saveFailed"));
            }
            lastSave = now;
        }
    }

    // View geometry
    private float[] fitRect() {
        float aspect = doc.canvasW() / (float) doc.canvasH();
        float fw = areaW;
        float fh = fw / aspect;
        if (fh > areaH) {
            fh = areaH;
            fw = fh * aspect;
        }
        return new float[] {fw, fh};
    }

    private float[] displayRect() {
        float[] fit = fitRect();
        float dw = fit[0] * zoom;
        float dh = fit[1] * zoom;
        float cx = areaX + areaW / 2f + panX;
        float cy = areaY + areaH / 2f + panY;
        return new float[] {cx - dw / 2f, cy - dh / 2f, dw, dh};
    }

    private void resetView() {
        zoom = 1f;
        panX = 0f;
        panY = 0f;
    }

    // Hit testing
    private boolean inArea(double mx, double my) {
        return mx >= areaX && mx < areaX + areaW && my >= areaY && my < areaY + areaH;
    }

    private float[] toNorm(double mx, double my) {
        float[] d = displayRect();
        return new float[] {(float) ((mx - d[0]) / d[2]), (float) ((my - d[1]) / d[3])};
    }

    private int pointAt(double mx, double my) {
        float[] d = displayRect();
        List<ColorField.Point> pts = doc.points();
        for (int i = pts.size() - 1; i >= 0; i--) {
            ColorField.Point p = pts.get(i);
            double px = d[0] + p.x() * d[2];
            double py = d[1] + p.y() * d[3];
            if (Math.hypot(mx - px, my - py) <= POINT_R + 2) {
                return i;
            }
        }
        return -1;
    }

    // Preview requests
    private void requestPreview() {
        if (layout == null || order.isEmpty() || !tiles.ready(layout.names())) {
            return;
        }
        float[] d = displayRect();
        double gs = this.minecraft.getWindow().getGuiScale();
        double pw = d[2] * gs;
        double ph = d[3] * gs;
        double cap = PREVIEW_CAP / Math.max(pw, ph);
        if (cap < 1) {
            pw *= cap;
            ph *= cap;
        }
        int w = Math.max(1, (int) Math.round(pw));
        int h = Math.max(1, (int) Math.round(ph));
        PreviewKey key = new PreviewKey(doc, layout, w, h);
        if (key.equals(previewKey)) {
            return;
        }
        previewKey = key;
        preview.request(doc, layout, snapshot(), w, h);
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (exportButton != null) {
            exportButton.active = canExport();
        }
        boolean popup = flyout != null || menu != null;
        int wmx = popup ? -1000 : mouseX;
        int wmy = popup ? -1000 : mouseY;
        super.render(g, wmx, wmy, partialTick);
        renderCanvas(g, mouseX, mouseY);

        Component heading = Component.translatable(K + "titleNamed", doc.name());
        g.drawString(this.font, heading, this.width / 2 - this.font.width(heading) / 2, 6, GlassSkin.titleTextColor(),
                GlassSkin.shadow());

        if (BannerStudioExport.running() && exportButton != null) {
            LoadingSpinner.renderCentered(g, exportButton.getX(), exportButton.getY(), exportButton.getWidth(),
                    exportButton.getHeight(), Util.getMillis() - openedAt);
        }
        if (flyout != null) {
            flyout.render(g, this.font, mouseX, mouseY, partialTick);
        }
        if (menu != null) {
            GlassDropdown.begin(g);
            menu.render(g, this.font, mouseX, mouseY);
            GlassDropdown.end(g);
        }
    }

    // Canvas drawing
    private void renderCanvas(GuiGraphics g, int mouseX, int mouseY) {
        g.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);
        float[] d = displayRect();
        int x0 = Math.round(d[0]);
        int y0 = Math.round(d[1]);
        int x1 = Math.round(d[0] + d[2]);
        int y1 = Math.round(d[1] + d[3]);
        int cx0 = Math.max(x0, areaX);
        int cy0 = Math.max(y0, areaY);
        int cx1 = Math.min(x1, areaX + areaW);
        int cy1 = Math.min(y1, areaY + areaH);
        for (int y = cy0 - Math.floorMod(cy0 - y0, CHECK); y < cy1; y += CHECK) {
            for (int x = cx0 - Math.floorMod(cx0 - x0, CHECK); x < cx1; x += CHECK) {
                boolean dark = (((x - x0) / CHECK) + ((y - y0) / CHECK)) % 2 == 0;
                g.fill(Math.max(x, cx0), Math.max(y, cy0), Math.min(x + CHECK, cx1), Math.min(y + CHECK, cy1),
                        dark ? 0xFF2A2A2A : 0xFF3A3A3A);
            }
        }
        if (tiles != null && layout != null) {
            requestPreview();
        }
        ResourceLocation tex = preview == null ? null : preview.texture();
        if (tex != null) {
            g.blit(tex, x0, y0, x1 - x0, y1 - y0, 0f, 0f, preview.textureWidth(), preview.textureHeight(),
                    preview.textureWidth(), preview.textureHeight());
        }
        GlassSkin.outline(g, x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, 0xFF000000);

        List<ColorField.Point> pts = doc.points();
        for (int i = 0; i < pts.size(); i++) {
            ColorField.Point p = pts.get(i);
            int px = Math.round(d[0] + p.x() * d[2]);
            int py = Math.round(d[1] + p.y() * d[3]);
            boolean hot = i == selectedPoint || (flyout == null && menu == null && pointAt(mouseX, mouseY) == i);
            int ring = hot ? 0xFFFFFF55 : 0xFFFFFFFF;
            g.fill(px - POINT_R - 1, py - POINT_R - 1, px + POINT_R + 2, py + POINT_R + 2, 0xFF000000);
            g.fill(px - POINT_R, py - POINT_R, px + POINT_R + 1, py + POINT_R + 1, ring);
            g.fill(px - POINT_R + 2, py - POINT_R + 2, px + POINT_R - 1, py + POINT_R - 1, p.argb() | 0xFF000000);
        }
        g.disableScissor();

        if (order.isEmpty() && labels != null) {
            Component hint = Component.translatable(K + "emptyPool");
            g.drawString(this.font, hint, areaX + areaW / 2 - this.font.width(hint) / 2, areaY + areaH / 2 - 4,
                    GlassSkin.bodyTextColor(), GlassSkin.shadow());
        } else if (tex == null || (tiles != null && layout != null && !tiles.ready(layout.names()))) {
            LoadingSpinner.renderCentered(g, areaX, areaY, areaW, areaH, Util.getMillis() - openedAt);
        }
    }

    // Flyouts
    private void openFlyout(BannerStudioFlyouts.Flyout next) {
        menu = null;
        flyout = next;
        gestureStart = doc;
    }

    private void closeFlyout() {
        flyout = null;
        selectedPoint = -1;
    }

    private void openPointFlyout(int index) {
        selectedPoint = index;
        float[] d = displayRect();
        ColorField.Point p = doc.points().get(index);
        int px = Math.round(d[0] + p.x() * d[2]);
        int py = Math.round(d[1] + p.y() * d[3]);
        gestureStart = doc;
        flyout = new BannerStudioFlyouts.PointFlyout(this.font, this, px + 12, py - 20, this.width, this.height);
        menu = null;
    }

    private void finishFlyoutGesture() {
        if (gestureStart != null && !gestureStart.equals(doc)) {
            undo.push(gestureStart);
        }
        gestureStart = null;
    }

    // Mouse input
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            EditorMenu before = menu;
            before.click(mx, my);
            if (menu == before) {
                menu = null;
            }
            return true;
        }
        if (flyout != null) {
            if (flyout.contains(mx, my)) {
                if (flyout.mouseClicked(mx, my, button) && flyout.wantsClose()) {
                    finishFlyoutGesture();
                    closeFlyout();
                }
                return true;
            }
            finishFlyoutGesture();
            closeFlyout();
            return true;
        }
        gestureStart = doc;
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (!inArea(mx, my)) {
            return false;
        }
        pressX = mx;
        pressY = my;
        dragMoved = false;
        if (button == 2 || (button == 0 && tool == Tool.PAN)) {
            panning = true;
            return true;
        }
        if (button == 0 && tool == Tool.WALL) {
            float[] d = displayRect();
            wallDragging = true;
            wallMoving = hasControlDown();
            wallStartAngle = Math.atan2(my - (d[1] + d[3] / 2), mx - (d[0] + d[2] / 2));
            wallStartRotation = doc.rotation();
            return true;
        }
        int hit = pointAt(mx, my);
        if (button == 1) {
            if (hit >= 0 && doc.points().size() > 1) {
                List<ColorField.Point> pts = new ArrayList<>(doc.points());
                pts.remove(hit);
                edit(doc.withPoints(pts));
            }
            return true;
        }
        if (button == 0) {
            if (hit >= 0) {
                dragPoint = hit;
            } else {
                float[] n = toNorm(mx, my);
                if (n[0] >= 0 && n[0] <= 1 && n[1] >= 0 && n[1] <= 1) {
                    ColorField field = new ColorField(doc.points(), doc.smoothness(), doc.canvasW(), doc.canvasH(),
                    doc.blend());
                    List<ColorField.Point> pts = new ArrayList<>(doc.points());
                    pts.add(new ColorField.Point(n[0], n[1], field.argbAt(n[0], n[1]), StudioDoc.DEFAULT_SPREAD));
                    edit(doc.withPoints(pts));
                    dragPoint = pts.size() - 1;
                    dragMoved = true;
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (flyout != null) {
            return flyout.mouseDragged(mx, my, button, dx, dy);
        }
        if (Math.hypot(mx - pressX, my - pressY) >= 3) {
            dragMoved = true;
        }
        if (panning) {
            panX += (float) dx;
            panY += (float) dy;
            return true;
        }
        if (wallDragging) {
            float[] d = displayRect();
            if (wallMoving) {
                float perGui = doc.canvasW() / d[2];
                double theta = Math.toRadians(doc.rotation());
                float cx = (float) (dx * perGui);
                float cy = (float) (dy * perGui);
                float wx = (float) (cx * Math.cos(theta) + cy * Math.sin(theta)) / doc.scale();
                float wy = (float) (-cx * Math.sin(theta) + cy * Math.cos(theta)) / doc.scale();
                edit(doc.withOrigin(doc.originX() + wx, doc.originY() + wy));
            } else {
                double a = Math.atan2(my - (d[1] + d[3] / 2), mx - (d[0] + d[2] / 2));
                float rot = wallStartRotation + (float) Math.toDegrees(a - wallStartAngle);
                rot = (float) Math.IEEEremainder(rot, 360.0);
                if (hasShiftDown()) {
                    rot = Math.round(rot / 5f) * 5f;
                }
                edit(doc.withRotation(Mth.clamp(rot, -90f, 90f)));
            }
            return true;
        }
        if (dragPoint >= 0 && dragPoint < doc.points().size()) {
            float[] n = toNorm(mx, my);
            List<ColorField.Point> pts = new ArrayList<>(doc.points());
            ColorField.Point p = pts.get(dragPoint);
            pts.set(dragPoint, new ColorField.Point(Mth.clamp(n[0], 0f, 1f), Mth.clamp(n[1], 0f, 1f), p.argb(),
                    p.spread()));
            edit(doc.withPoints(pts));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (flyout != null) {
            boolean handled = flyout.mouseReleased(mx, my, button);
            if (flyout.wantsClose()) {
                finishFlyoutGesture();
                closeFlyout();
            }
            return handled;
        }
        int clicked = dragPoint;
        boolean moved = dragMoved;
        dragPoint = -1;
        panning = false;
        wallDragging = false;
        boolean handled = super.mouseReleased(mx, my, button);
        if (gestureStart != null && !gestureStart.equals(doc)) {
            undo.push(gestureStart);
        }
        gestureStart = null;
        if (clicked >= 0 && !moved && button == 0) {
            openPointFlyout(clicked);
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (flyout != null || menu != null) {
            return true;
        }
        if (!inArea(mx, my)) {
            return super.mouseScrolled(mx, my, sx, sy);
        }
        int hit = pointAt(mx, my);
        if (hit >= 0) {
            long now = Util.getMillis();
            StudioDoc before = doc;
            List<ColorField.Point> pts = new ArrayList<>(doc.points());
            ColorField.Point p = pts.get(hit);
            pts.set(hit, new ColorField.Point(p.x(), p.y(), p.argb(), p.spread() + (float) Math.signum(sy) * 0.05f));
            edit(doc.withPoints(pts));
            if (now - lastScrollPush > SCROLL_MERGE_MS && !before.equals(doc)) {
                undo.push(before);
            }
            lastScrollPush = now;
            return true;
        }
        // Zoom toward the cursor
        float[] d = displayRect();
        float nx = (float) ((mx - d[0]) / d[2]);
        float ny = (float) ((my - d[1]) / d[3]);
        float next = Mth.clamp(zoom * (sy > 0 ? 1.25f : 0.8f), 1f, 8f);
        if (next == zoom) {
            return true;
        }
        zoom = next;
        float[] fit = fitRect();
        float dw = fit[0] * zoom;
        float dh = fit[1] * zoom;
        panX = (float) (mx - nx * dw + dw / 2f - (areaX + areaW / 2f));
        panY = (float) (my - ny * dh + dh / 2f - (areaY + areaH / 2f));
        if (zoom == 1f) {
            panX = 0f;
            panY = 0f;
        }
        return true;
    }

    // Keyboard input
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (flyout != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                finishFlyoutGesture();
                closeFlyout();
                return true;
            }
            boolean handled = flyout.keyPressed(key, scan, mods);
            if (flyout.wantsClose()) {
                finishFlyoutGesture();
                closeFlyout();
            }
            return true;
        }
        if (menu != null && key == GLFW.GLFW_KEY_ESCAPE) {
            menu = null;
            return true;
        }
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) {
            if (hasShiftDown()) {
                redo();
            } else {
                undo();
            }
            return true;
        }
        if (hasControlDown() && key == GLFW.GLFW_KEY_Y) {
            redo();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (flyout != null) {
            return flyout.charTyped(c, mods);
        }
        return super.charTyped(c, mods);
    }

    // Lifecycle
    @Override
    public void resize(net.minecraft.client.Minecraft mc, int w, int h) {
        BannerStudioTiles.invalidateAll();
        closeFlyout();
        menu = null;
        super.resize(mc, w, h);
    }

    @Override
    public void removed() {
        dirty = !BannerStudioStore.saveAutosave(doc);
        if (dirty) {
            Feedback.error(Component.translatable(K + "saveFailed"));
        }
        if (preview != null) {
            preview.close();
            preview = null;
        }
        super.removed();
    }

    @Override
    public void onClose() {
        ScreenNav.back();
    }

    // Point flyout host
    @Override
    public int pointColor() {
        return selectedPoint >= 0 && selectedPoint < doc.points().size() ? doc.points().get(selectedPoint).argb()
                : 0xFFFFFFFF;
    }

    @Override
    public void setPointColor(int argb) {
        updatePoint(p -> new ColorField.Point(p.x(), p.y(), argb, p.spread()));
    }

    @Override
    public float pointSpread() {
        return selectedPoint >= 0 && selectedPoint < doc.points().size() ? doc.points().get(selectedPoint).spread()
                : StudioDoc.DEFAULT_SPREAD;
    }

    @Override
    public void setPointSpread(float value) {
        updatePoint(p -> new ColorField.Point(p.x(), p.y(), p.argb(), value));
    }

    @Override
    public void deletePoint() {
        if (selectedPoint < 0 || selectedPoint >= doc.points().size() || doc.points().size() <= 1) {
            return;
        }
        List<ColorField.Point> pts = new ArrayList<>(doc.points());
        pts.remove(selectedPoint);
        edit(doc.withPoints(pts));
    }

    private void updatePoint(java.util.function.UnaryOperator<ColorField.Point> change) {
        if (selectedPoint < 0 || selectedPoint >= doc.points().size()) {
            return;
        }
        List<ColorField.Point> pts = new ArrayList<>(doc.points());
        pts.set(selectedPoint, change.apply(pts.get(selectedPoint)));
        edit(doc.withPoints(pts));
    }

    private void openLook(Button anchor) {
        lookX = anchor.getX();
        lookY = anchor.getY() - 150;
        openFlyout(new BannerStudioFlyouts.LookFlyout(this, lookX, lookY, this.width, this.height));
    }

    // Look and adjust host
    @Override
    public TileLook look() {
        return doc.look();
    }

    @Override
    public void setLook(TileLook look) {
        edit(doc.withLook(look));
    }

    @Override
    public void reopenLook() {
        flyout = new BannerStudioFlyouts.LookFlyout(this, lookX, lookY, this.width, this.height);
    }

    @Override
    public void editLookColor(IntSupplier get, IntConsumer set) {
        int ax = flyout == null ? lookX : flyout.x;
        int ay = flyout == null ? lookY : flyout.y;
        flyout = new BannerStudioFlyouts.ColorFlyout(this.font, get, set, 0, false, ax, ay, this.width, this.height);
    }

    @Override
    public float hue() {
        return doc.adjust().hue();
    }

    @Override
    public float saturation() {
        return doc.adjust().saturation();
    }

    @Override
    public float brightness() {
        return doc.adjust().brightness();
    }

    @Override
    public float contrast() {
        return doc.adjust().contrast();
    }

    @Override
    public float smoothness() {
        return doc.smoothness();
    }

    @Override
    public void setAdjust(float hue, float saturation, float brightness, float contrast) {
        edit(doc.withAdjust(new Recolor.Adjust(hue, saturation, brightness, contrast)));
    }

    @Override
    public void setSmoothness(float value) {
        edit(doc.withSmoothness(value));
    }

    @Override
    public ColorField.Blend blend() {
        return doc.blend();
    }

    @Override
    public void setBlend(ColorField.Blend blend) {
        edit(doc.withBlend(blend));
    }
}
