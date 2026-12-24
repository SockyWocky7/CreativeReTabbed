package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import org.lwjgl.glfw.GLFW;

public class LayerEditorScreen extends ColorEditorScreen {

    // Types
    private enum Tab { COLORS, DIRECTION, STYLE }

    private record Rect(int x, int y, int w, int h) {}

    // Constants
    private static final String K = "creativeretabbed.layers.";
    private static final int BANNER_W = BannerTextures.WIDTH;
    private static final int BANNER_H = CrtSection.CONTENT_H;

    // Layout
    private static final int ROW = MenuLayout.ROW_H;
    private static final int GAP = MenuLayout.GAP;
    private static final int PAD = MenuLayout.SPACE_WIDE;
    private static final int HUE_H = 12;
    private static final long TOUR_DELAY_MS = 350;
    private static final int LAYER_LIST_W = 140;

    // Lookup tables
    private static final List<GradientSpec.Pattern> PATTERNS = List.of(GradientSpec.Pattern.SMOOTH,
            GradientSpec.Pattern.BANDS, GradientSpec.Pattern.BAYER_2, GradientSpec.Pattern.BAYER_4,
            GradientSpec.Pattern.BAYER_8, GradientSpec.Pattern.NOISE);
    private static final int[] TONES = {0, 2, 3, 4, 6, 8};
    private static final int[][] OFFSETS = {{1, 1}, {0, 1}, {2, 2}};
    private static final LayerDraft.Fill[] SWITCH_ORDER = {LayerDraft.Fill.IMAGE, LayerDraft.Fill.SOLID,
            LayerDraft.Fill.AUTO, LayerDraft.Fill.OFF};

    // State
    private final ResourceLocation id;
    private final Component sectionName;
    private final boolean isMainTab;
    private final LayerDraft draft;
    private final String pristine;
    private final long openedAt = System.currentTimeMillis();
    private boolean settled;
    private final Set<String> pendingBannerDeletes = new LinkedHashSet<>();
    private final Set<String> pendingBoxDeletes = new LinkedHashSet<>();
    private LayerDraft.Kind selected = LayerDraft.Kind.BANNER;
    private Tab tab = Tab.COLORS;
    private LayerDraft.Kind flashKind;
    private long flashStart;

    // Undo history
    private record Step(LayerDraft draft, LayerDraft.Kind layer, Set<String> bannerDeletes,
            Set<String> boxDeletes) {}

    private static final int TITLE_TOOL = MenuLayout.ROW_H;
    private static final int TITLE_TOOL_GAP = 2;
    private static final int TITLE_GROUP_GAP = 9;
    private static final int BACK_CLEAR = 22;
    private final List<Integer> dividers = new ArrayList<>();
    private final UndoStack<Step> history = new UndoStack<>();
    private Step held;
    private String heldPrint;
    private ToolIconButton copyButton;
    private ToolIconButton undoButton;
    private ToolIconButton redoButton;
    private ToolIconButton pasteButton;
    private ToolIconButton moreButton;
    private EditorMenu menu;

    // Color widgets
    private final LayerWidgets.Hsv hsv = new LayerWidgets.Hsv();
    private int lastWritten;
    private EditBox hexBox;
    private boolean hexRefreshing;

    // Layout rects
    private Rect panel;
    private int titleY;
    private Rect area;

    // Embedded mode
    private boolean embedded;
    private int embedX;
    private int embedY;
    private int embedW;
    private int embedH;
    private Runnable onEmbeddedDone;

    // Layer menu and galleries
    private LayerWidgets.LayerMenu layerMenu;
    private EditorMenu layerList;
    private int titleX;
    private final Map<LayerDraft.Kind, LayerDraft.Fill> lastColor = new EnumMap<>(LayerDraft.Kind.class);

    private int galleryColumns = 1;
    private Component hoverBannerTooltip;
    private BannerGallery bannerGallery;
    private BoxGallery boxGallery;

    // Preview and mode widgets
    private LayerWidgets.Preview preview;
    private LayerWidgets.ValueSlider cutoffSlider;
    private final List<AbstractWidget> modeButtons = new ArrayList<>();
    private AbstractWidget imageButton;
    private AbstractWidget colorButton;
    private AbstractWidget gradientButton;
    private LayerWidgets.SvPad svPad;
    private LayerWidgets.HueStrip hueStrip;

    // Tours
    private final MenuTour tour = new MenuTour(Config.Tour.BANNER, this::tourReady)
            .add(MenuTour.page("banner.welcome", MenuTour.Kind.ASK)
                    .pic(MenuTour.Pic.LOOKS))
            .add(MenuTour.page("banner.switch", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.SWITCH)
                    .target(this::switchRect))
            .add(MenuTour.page("banner.layers", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.PICK)
                    .target(this::menuAndPreview)
                    .anchor(() -> MenuTour.Rect.of(preview)))
            .add(MenuTour.page("banner.tools", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.TOOLS)
                    .target(this::toolsRect)
                    .when(() -> moreButton != null));
    private final MenuTour imageTour = new MenuTour(Config.Tour.BANNER_IMAGE,
            () -> partReady(Config.Tour.BANNER_IMAGE, bannerGallery != null))
            .after(Config.Tour.BANNER)
            .add(MenuTour.page("banner.image", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.IMAGE)
                    .target(this::imageRect)
                    .anchor(() -> bannerGallery != null ? bannerGallery.topRow() : imageRect()));
    private final MenuTour colorTour = new MenuTour(Config.Tour.BANNER_COLOR,
            () -> partReady(Config.Tour.BANNER_COLOR, svPad != null))
            .after(Config.Tour.BANNER)
            .add(MenuTour.page("banner.color", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.COLOR)
                    .target(this::pickerRect)
                    .anchor(() -> MenuTour.Rect.of(hueStrip))
                    .above())
            .add(MenuTour.page("banner.gradient", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.RAMP)
                    .target(() -> MenuTour.Rect.of(gradientButton))
                    .when(() -> gradientButton != null));
    // Mirror state
    private boolean mirror;
    private long mirrorClock = -1L;
    private LayerWidgets.Ramp ramp;

    // Part identifiers
    enum Part { COPY, PASTE, UNDO, REDO, MORE, PREVIEW, MENU, IMAGE, COLOR, GRADIENT, RESET, HUE, SV, HEX, RAMP, GALLERY, PANEL }

    // Construction
    public LayerEditorScreen(ResourceLocation id, Component sectionName, boolean isMainTab) {
        super(Component.translatable("creativeretabbed.colors.pick"));
        this.id = id;
        this.sectionName = sectionName;
        this.isMainTab = isMainTab;
        this.draft = LayerDraft.load(id, isMainTab);
        this.pristine = draft.fingerprint();
        this.held = step();
        this.heldPrint = pristine;
    }

    // Embedding
    @Override
    public void embedInto(int x, int y, int width, int height, Runnable onDone) {
        this.embedded = true;
        this.embedX = x;
        this.embedY = y;
        this.embedW = width;
        this.embedH = height;
        this.onEmbeddedDone = onDone;
    }

    @Override
    public boolean isEmbedded() {
        return embedded;
    }

    // Release and tour shutdown
    @Override
    public void releaseEmbedded() {
        endTour();
        LayerWidgets.releaseTextures();
    }

    private void endTour() {
        tour.close();
        imageTour.close();
        colorTour.close();
        MenuTour.leave(Config.Tour.BANNER);
    }

    // Tour hooks
    @Override
    public void renderTour(GuiGraphics g, int mouseX, int mouseY) {
        if (imageTour.running() && bannerGallery == null) {
            imageTour.dismiss();
        }
        if (colorTour.running() && svPad == null) {
            colorTour.dismiss();
        }
        tour.render(g, this.font, this.width, this.height, mouseX, mouseY);
        imageTour.render(g, this.font, this.width, this.height, mouseX, mouseY);
        colorTour.render(g, this.font, this.width, this.height, mouseX, mouseY);
    }

    @Override
    public boolean tourCovers(double mouseX, double mouseY) {
        return tour.covers(mouseX, mouseY) || imageTour.covers(mouseX, mouseY) || colorTour.covers(mouseX, mouseY);
    }

    @Override
    public boolean tourClicked(double mouseX, double mouseY, int button) {
        return tour.mouseClicked(mouseX, mouseY, button) || imageTour.mouseClicked(mouseX, mouseY, button)
                || colorTour.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean tourKey(int keyCode) {
        return tour.keyPressed(keyCode) || imageTour.keyPressed(keyCode) || colorTour.keyPressed(keyCode);
    }

    @Override
    public boolean tourBlocksTyping() {
        return tour.blocksTyping() || imageTour.blocksTyping() || colorTour.blocksTyping();
    }

    // Tour helpers
    private boolean partReady(Config.Tour which, boolean part) {
        if (!part || !tourReady() || tour.running()) {
            return false;
        }
        return (which == Config.Tour.BANNER_IMAGE || !imageTour.running())
                && (which == Config.Tour.BANNER_COLOR || !colorTour.running());
    }

    void testFill(LayerDraft.Fill fill) {
        layer().setFill(fill);
        settled = true;
    }

    // Mirror setup
    static LayerEditorScreen mirror(ResourceLocation id, Component name, String bannerRef, int width, int height) {
        LayerEditorScreen screen = new LayerEditorScreen(id, name, false);
        screen.mirror = true;
        ResourceLocation texture = bannerRef == null ? null : BannerTextures.resolve(bannerRef);
        if (texture != null) {
            screen.draft.bannerRef = bannerRef;
            screen.draft.bannerTexture = texture;
            screen.draft.layer(LayerDraft.Kind.BANNER).fill = LayerDraft.Fill.IMAGE;
            screen.draft.syncAnimation();
        }
        screen.embedInto(0, 0, width, height, () -> {});
        screen.init(Minecraft.getInstance(), width, height);
        return screen;
    }

    // Mirror hooks
    void mirrorClock(long millis) {
        mirrorClock = millis;
    }

    void mirrorFill(LayerDraft.Fill fill) {
        layer().setFill(fill);
        hsv.owner = null;
        rebuildWidgets();
    }

    void mirrorColor(int argb) {
        layer().gradient.first().argb = argb;
        hsv.owner = null;
        syncHsv();
    }

    void mirrorStops(int... colors) {
        LayerDraft.Gradient grad = layer().gradient;
        grad.stops.clear();
        for (int i = 0; i < colors.length; i++) {
            grad.stops.add(new LayerDraft.Stop(colors.length == 1 ? 0f : i / (float) (colors.length - 1), colors[i]));
        }
        grad.selected = grad.first();
        hsv.owner = null;
        rebuildWidgets();
    }

    void mirrorBox() {
        LayerDraft.Layer box = draft.layer(LayerDraft.Kind.BOX);
        if (!box.on()) {
            box.setFill(LayerDraft.Fill.SOLID);
        }
        LayerDraft.Stop stop = box.gradient.first();
        if ((stop.argb >>> 24) < 0x40) {
            stop.argb = (0x64 << 24) | (stop.argb & 0xFFFFFF);
        }
        rebuildWidgets();
    }

    boolean mirrorHasImage() {
        return draft.bannerTexture != null;
    }

    int mirrorGallerySize() {
        return bannerGallery == null ? 0 : bannerGallery.size();
    }

    // Mirror lookups
    MenuTour.Rect mirrorPart(Part part) {
        return switch (part) {
            case COPY -> MenuTour.Rect.of(copyButton);
            case PASTE -> MenuTour.Rect.of(pasteButton);
            case UNDO -> MenuTour.Rect.of(undoButton);
            case REDO -> MenuTour.Rect.of(redoButton);
            case MORE -> MenuTour.Rect.of(moreButton);
            case PREVIEW -> MenuTour.Rect.of(preview);
            case MENU -> MenuTour.Rect.of(layerMenu);
            case IMAGE -> MenuTour.Rect.of(imageButton);
            case COLOR -> MenuTour.Rect.of(colorButton);
            case GRADIENT -> MenuTour.Rect.of(gradientButton);
            case RESET -> modeButtons.isEmpty() ? null : resetRect();
            case HUE -> MenuTour.Rect.of(hueStrip);
            case SV -> MenuTour.Rect.of(svPad);
            case HEX -> MenuTour.Rect.of(hexBox);
            case RAMP -> MenuTour.Rect.of(ramp);
            case GALLERY -> MenuTour.Rect.of(bannerGallery);
            case PANEL -> panel == null ? null : new MenuTour.Rect(panel.x(), panel.y(), panel.w(), panel.h());
        };
    }

    private MenuTour.Rect resetRect() {
        AbstractWidget last = modeButtons.get(modeButtons.size() - 1);
        int x = last.getX() + last.getWidth();
        return new MenuTour.Rect(x, last.getY(), area.x() + area.w() - x, last.getHeight());
    }

    MenuTour.Rect mirrorGalleryCell(int index) {
        return bannerGallery == null ? null : bannerGallery.cell(index);
    }

    MenuTour.Rect mirrorLayerRect(LayerDraft.Kind kind) {
        int[] r = preview == null ? null : rectFor(kind);
        return r == null ? null : new MenuTour.Rect(preview.getX() + r[0], preview.getY() + r[1], r[2], r[3]);
    }

    MenuTour.Rect mirrorStop(int index) {
        if (ramp == null || !gradient()) {
            return null;
        }
        List<LayerDraft.Stop> stops = layer().gradient.stops;
        if (index < 0 || index >= stops.size()) {
            return null;
        }
        int cx = ramp.getX() + Math.round(stops.get(index).pos * ramp.getWidth());
        return new MenuTour.Rect(cx - 3, ramp.getY() + 11, 6, 6);
    }

    int mirrorStopCount() {
        return gradient() ? layer().gradient.stops.size() : 0;
    }

    // Embedded close
    @Override
    public void leaveEmbedded() {
        keepEdits(false);
        releaseEmbedded();
    }

    // Keeping edits
    private void keepEdits(boolean forceSave) {
        if (settled) {
            return;
        }
        Config.batch(() -> {
            if (forceSave || !draft.fingerprint().equals(pristine)) {
                draft.write();
            }
            importedImages.saveBannerPool(id, pendingBannerDeletes);
        });
        importedImages.keep();
        settled = true;
        deletePending();
    }

    // Tour targets
    private boolean tourReady() {
        return preview != null && !menuOpen()
                && System.currentTimeMillis() - openedAt > TOUR_DELAY_MS;
    }

    private MenuTour.Rect menuAndPreview() {
        MenuTour.Rect menu = MenuTour.Rect.of(layerMenu);
        return menu == null ? MenuTour.Rect.of(preview) : menu.union(MenuTour.Rect.of(preview));
    }

    private MenuTour.Rect switchRect() {
        MenuTour.Rect out = null;
        for (AbstractWidget button : modeButtons) {
            MenuTour.Rect r = MenuTour.Rect.of(button);
            out = out == null ? r : out.union(r);
        }
        return out;
    }

    private MenuTour.Rect imageRect() {
        if (bannerGallery != null) {
            return MenuTour.Rect.of(bannerGallery);
        }
        return boxGallery != null ? MenuTour.Rect.of(boxGallery) : MenuTour.Rect.of(imageButton);
    }

    private MenuTour.Rect toolsRect() {
        MenuTour.Rect more = MenuTour.Rect.of(moreButton);
        return more == null ? null : more.union(MenuTour.Rect.of(copyButton)).union(MenuTour.Rect.of(undoButton));
    }

    private MenuTour.Rect pickerRect() {
        MenuTour.Rect pad = MenuTour.Rect.of(svPad);
        return pad == null ? null : pad.union(MenuTour.Rect.of(hueStrip)).union(MenuTour.Rect.of(hexBox));
    }

    // Selected layer
    private LayerDraft.Layer layer() {
        return draft.layer(selected);
    }

    private boolean gradient() {
        return layer().fill == LayerDraft.Fill.GRADIENT;
    }

    // Labels
    private Component layerName(LayerDraft.Kind kind) {
        return Component.translatable(K + "layer." + kind.name().toLowerCase(Locale.ROOT));
    }

    private Component layerAbout(LayerDraft.Kind kind) {
        return Component.translatable(K + "layer." + kind.name().toLowerCase(Locale.ROOT) + ".about");
    }

    private Component fillName(LayerDraft.Fill fill) {
        return Component.translatable(K + "fill." + fill.name().toLowerCase(Locale.ROOT));
    }

    private static Component nameValue(Component name, Component value) {
        return CommonComponents.optionNameValue(name, value);
    }

    private static Component nameValue(String key, Component value) {
        return nameValue(Component.translatable(K + key), value);
    }

    private SectionBanner.TitlePosition titlePosition() {
        boolean image = draft.layer(LayerDraft.Kind.BANNER).fill == LayerDraft.Fill.IMAGE;
        return SectionBanner.titlePosition(image ? draft.bannerTexture : null);
    }

    private int textWidth(SectionBanner.TitlePosition position) {
        return Math.min(position.width(draft.cutoff), Math.max(1, font.width(sectionName)));
    }

    // Color sync
    private LayerDraft.Stop editedStop() {
        LayerDraft.Layer l = layer();
        return l.fill == LayerDraft.Fill.GRADIENT ? l.gradient.selected : l.gradient.first();
    }

    private void syncHsv() {
        LayerDraft.Stop stop = editedStop();
        if (hsv.owner != stop || stop.argb != lastWritten) {
            hsv.load(stop.argb, stop);
            lastWritten = stop.argb;
            refreshHex();
        }
    }

    private void colorChanged() {
        LayerDraft.Stop stop = editedStop();
        stop.argb = hsv.argb();
        lastWritten = stop.argb;
        hsv.owner = stop;
        refreshHex();
    }

    private void refreshHex() {
        if (hexBox != null && !hexBox.isFocused()) {
            hexRefreshing = true;
            hexBox.setValue(String.format(Locale.ROOT, "#%06X", editedStop().argb & 0xFFFFFF));
            hexRefreshing = false;
        }
    }

    private void select(LayerDraft.Kind kind) {
        selected = kind;
        if (!gradient()) {
            tab = Tab.COLORS;
        }
        rebuildWidgets();
    }

    // Widget layout
    @Override
    protected void init() {
        // Reset widget references
        panel = null;
        hexBox = null;
        bannerGallery = null;
        boxGallery = null;
        preview = null;
        cutoffSlider = null;
        layerMenu = null;
        layerList = null;
        modeButtons.clear();
        imageButton = null;
        colorButton = null;
        gradientButton = null;
        svPad = null;
        hueStrip = null;
        ramp = null;
        copyButton = null;
        undoButton = null;
        redoButton = null;
        pasteButton = null;
        moreButton = null;
        menu = null;
        dividers.clear();
        area = embedded ? new Rect(embedX, embedY, embedW, embedH) : new Rect(0, 0, this.width, this.height);
        Rect e = area;
        if (!gradient()) {
            tab = Tab.COLORS;
        }
        int cw = Math.max(160, embedded ? MenuLayout.paneWidth(e.w()) : MenuLayout.panelWidth(e.w()));
        int x0 = e.x() + (e.w() - cw) / 2;

        titleY = e.y() + (embedded ? MenuLayout.HEADER_TEXT : MenuLayout.TITLE_Y);
        int pv = e.h() >= 360 && cw >= BANNER_W * 2 ? 2 : 1;
        int pvY = toolY() + TITLE_TOOL + MenuLayout.SPACE_WIDE;
        int pw = BANNER_W * pv;
        int px = e.x() + (e.w() - pw) / 2;
        if (embedded && pw > e.w()) {
            int roomLeft = e.x();
            int roomRight = this.width - (e.x() + e.w());
            px = roomRight <= roomLeft ? Math.min(e.x(), this.width - pw) : Math.max(0, e.x() + e.w() - pw);
        }
        addPreview(px, pvY, pv);
        addTitleTools(x0, cw);

        int footY = embedded ? MenuLayout.paneFooterY(e.y() + e.h()) : MenuLayout.doneY(e.h());
        addFooter(x0, footY, cw);

        int y = addTopRow(x0, pvY + BANNER_H * pv + MenuLayout.SPACE_WIDE, cw);
        int bottom = footY - GAP;
        LayerDraft.Layer l = layer();

        if (l.fill == LayerDraft.Fill.IMAGE) {
            if (selected == LayerDraft.Kind.BOX) {
                addBoxImage(new Rect(x0, y, cw, bottom - y));
            } else {
                addBannerImage(new Rect(x0, y, cw, bottom - y));
            }
            syncHsv();
            return;
        }

        if (hasOption()) {
            bottom -= ROW;
            addOptionRow(x0, bottom, cw);
            bottom -= GAP;
        }
        if (gradient()) {
            addTabs(x0, y, cw);
            y += ROW + GAP;
        }
        panel = new Rect(x0, y, cw, bottom - y);
        Rect inner = new Rect(x0 + PAD, y + PAD, cw - PAD * 2, bottom - y - PAD * 2);
        switch (l.fill) {
            case OFF -> addHint(inner, Component.translatable(K + "hint.off", layerName(selected))
                    .append(" ").append(layerAbout(selected)).append("."));
            case AUTO -> addHint(inner, Component.translatable(K + "hint.auto"));
            default -> {
                switch (gradient() ? tab : Tab.COLORS) {
                    case DIRECTION -> addDirection(inner);
                    case STYLE -> addStyle(inner);
                    default -> addColors(inner);
                }
            }
        }
        syncHsv();
    }

    // Hints
    private void addHint(Rect r, Component text) {
        addRenderableWidget(new LayerWidgets.Hint(r.x() + 8, r.y(), r.w() - 16, r.h(), () -> text));
    }

    // Preview
    private void addPreview(int x, int y, int scale) {
        preview = new LayerWidgets.Preview(x, y, BANNER_W, BANNER_H, scale,
                (g, hovered) -> paintBanner(g, false, hovered), this::hitLayer, () -> selected,
                this::select, this::hoverShape, this::flashingLayer, this::cutoffColumn);
        addRenderableWidget(preview);
    }

    private int cutoffColumn() {
        if (cutoffSlider == null || !cutoffSlider.engaged()) {
            return -1;
        }
        var position = titlePosition();
        return position.x() + position.width(draft.cutoff);
    }

    private LayerDraft.Kind flashingLayer() {
        return !menuOpen() && flashKind == selected && Util.getMillis() - flashStart < HoverGlow.PERIOD_MS
                ? flashKind : null;
    }

    // Layer hit testing
    private LayerDraft.Kind hitLayer(int bx, int by) {
        if (bx < 0 || by < 0 || bx >= BANNER_W || by >= BANNER_H) {
            return null;
        }
        var position = titlePosition();
        int tw = textWidth(position);
        if (bx >= position.x() && bx < position.x() + tw && by >= position.y() && by < position.y() + 9) {
            int splitRow = position.y() + Math.round(9 * draft.split);
            return draft.layer(LayerDraft.Kind.TEXT2).on() && by >= splitRow
                    ? LayerDraft.Kind.TEXT2 : LayerDraft.Kind.TEXT;
        }
        if (draft.boxVisible() && bx >= position.x() - 4 && bx < position.x() + tw + 3
                && by >= position.y() - 3 && by < position.y() + 11) {
            return LayerDraft.Kind.BOX;
        }
        return LayerDraft.Kind.BANNER;
    }

    private int[] rectFor(LayerDraft.Kind kind) {
        var position = titlePosition();
        int tw = textWidth(position);
        return switch (kind) {
            case BANNER -> new int[] {-1, -1, BANNER_W + 2, BANNER_H + 2};
            case BOX -> new int[] {position.x() - 4, position.y() - 3, tw + 7, 14};
            case HIGHLIGHT -> null;
            default -> new int[] {position.x() - 1, position.y() - 1, tw + 2, 11};
        };
    }

    // Silhouettes for the hover highlight
    private HoverGlow.Shape hoverShape(LayerDraft.Kind kind) {
        var position = titlePosition();
        int available = position.width(draft.cutoff);
        int overflow = font.width(sectionName) - available;
        int splitRow = position.y() + Math.round(9 * draft.split);
        boolean twoTone = draft.layer(LayerDraft.Kind.TEXT2).on();
        Consumer<GuiGraphics> text = g -> g.drawString(font, sectionName,
                position.x() - TwoToneText.scrollShift(overflow, Util.getMillis()), position.y(), 0xFFFFFFFF, false);
        Consumer<GuiGraphics> box = g -> BoxTextures.draw(g, draft.boxImage(), position.x() - 4, position.y() - 3,
                position.x() + Math.min(font.width(sectionName), available) + 3, position.y() + 11,
                draft.boxArgb(), draft.boxDarken, draft.boxOpacity);
        int right = position.x() + available;
        Consumer<GuiGraphics> boxArea = draft.boxVisible() ? box : g -> g.fill(position.x() - 4, position.y() - 3,
                position.x() + Math.min(font.width(sectionName), available) + 3, position.y() + 11, 0xFFFFFFFF);
        Consumer<GuiGraphics> outline = g -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if ((dx != 0 || dy != 0) && (draft.outlineSquare || dx == 0 || dy == 0)) {
                        drawShifted(g, text, dx, dy);
                    }
                }
            }
        };
        return switch (kind) {
            case TEXT -> new HoverGlow.Shape(text, position.x(), 0, right, twoTone ? splitRow : BANNER_H, null,
                    overflow > 0);
            case TEXT2 -> new HoverGlow.Shape(text, position.x(), splitRow, right, BANNER_H, null,
                    overflow > 0);
            case BOX -> new HoverGlow.Shape(boxArea, 0, 0, BANNER_W, BANNER_H, text, overflow > 0);
            case OUTLINE -> new HoverGlow.Shape(outline, position.x() - 1, 0, right + 1, BANNER_H, text,
                    overflow > 0);
            case SHADOW -> new HoverGlow.Shape(g -> drawShifted(g, text, draft.shadowDx, draft.shadowDy),
                    position.x() - 2, 0, right + 2, BANNER_H, text, overflow > 0);
            case BANNER -> new HoverGlow.Shape(g -> g.fill(0, 0, BANNER_W, BANNER_H, 0xFFFFFFFF), 0, 0, BANNER_W,
                    BANNER_H, g -> {
                        if (draft.boxVisible()) {
                            box.accept(g);
                        }
                        text.accept(g);
                    }, overflow > 0);
            default -> null;
        };
    }

    private static void drawShifted(GuiGraphics g, Consumer<GuiGraphics> paint, int dx, int dy) {
        g.pose().pushPose();
        g.pose().translate(dx, dy, 0);
        paint.accept(g);
        g.pose().popPose();
    }

    // Banner painting
    private void paintBanner(GuiGraphics g, boolean staticFrame, boolean hovered) {
        LayerDraft.Layer banner = draft.layer(LayerDraft.Kind.BANNER);
        if (banner.fill == LayerDraft.Fill.IMAGE) {
            if (draft.bannerTexture != null) {
                float v = 0f;
                int texHeight = BannerTextures.HEIGHT;
                var anim = BannerAnimation.preview(draft.bannerTexture, draft.bannerAnimated, draft.bannerFrameTicks);
                if (anim.isPresent()) {
                    int frame = staticFrame ? 0 : mirrorClock >= 0L
                            ? (int) (mirrorClock / (Math.max(1, draft.bannerFrameTicks) * 50L) % anim.get().frameCount())
                            : BannerAnimation.currentFrame(draft.bannerTexture, anim.get(), hovered);
                    v = frame * BannerTextures.HEIGHT;
                    texHeight = anim.get().frameCount() * BannerTextures.HEIGHT;
                }
                g.blit(draft.bannerTexture, 0, 0, BANNER_W, BANNER_H, 0f, v, BANNER_W, BANNER_H, BANNER_W, texHeight);
            } else {
                g.fill(0, 0, BANNER_W, BANNER_H, 0xFF202020);
                g.drawCenteredString(this.font, Component.translatable("creativeretabbed.banner.none"),
                        BANNER_W / 2, (BANNER_H - 8) / 2, 0xFF888888);
                return;
            }
        } else {
            BannerFill.draw(g, 0, 0, BANNER_W, BANNER_H, draft.bannerSpec());
        }
        var position = titlePosition();
        int viewAvailable = position.width(draft.cutoff);
        int viewMaxX = position.x() + viewAvailable;
        Component shown = staticFrame ? SectionBanner.clampedTitle(font, sectionName, viewAvailable) : sectionName;
        if (draft.boxVisible()) {
            int w = Math.min(font.width(shown), viewAvailable);
            BoxTextures.draw(g, draft.boxImage(), position.x() - 4, position.y() - 3, position.x() + w + 3, position.y() + 9 + 2,
                    draft.boxArgb(), draft.boxDarken, draft.boxOpacity);
        }
        TwoToneText.draw(g, font, shown, position.x(), position.y(), viewMaxX, draft.look());
    }

    // Layer menu
    private void addLayerMenu(int titleW) {
        layerMenu = new LayerWidgets.LayerMenu(titleX, titleY, titleW,
                Component.translatable(K + "editing", layerName(selected)), () -> menu != null && menu == layerList,
                this::openLayerList);
        addRenderableWidget(layerMenu);
    }

    private void openLayerList() {
        List<EditorMenu.Item> items = new ArrayList<>();
        for (LayerDraft.Kind kind : draft.kinds()) {
            Component name = kind == selected
                    ? layerName(kind).copy().withStyle(ChatFormatting.UNDERLINE) : layerName(kind);
            items.add(EditorMenu.Item.of(name, () -> pickLayer(kind)));
        }
        layerList = new EditorMenu(this.font, layerMenu.getX(), layerMenu.getY() + layerMenu.getHeight() + 2, false,
                false, items, this.width, this.height)
                .centered(layerMenu.getX() + layerMenu.getWidth() / 2, LAYER_LIST_W, this.width);
        menu = layerList;
    }

    private void pickLayer(LayerDraft.Kind kind) {
        flashKind = kind;
        flashStart = Util.getMillis();
        select(kind);
    }

    private int toolY() {
        return titleY - (TITLE_TOOL - 8) / 2;
    }

    private void addTitleTools(int x, int w) {
        int pair = TITLE_TOOL * 2 + TITLE_TOOL_GAP;
        int titleW = font.width(Component.translatable(K + "title"));
        int headW = titleW + LayerWidgets.LayerMenu.ARROW_SPACE;
        int menuX = area.x() + (area.w() - headW) / 2;
        int room = x + w - (menuX + headW) - GAP;
        int spare = Math.max(0, menuX - area.x() - BACK_CLEAR);
        int used = 0;
        int groups = 0;
        for (int width : new int[] {TITLE_TOOL, pair, pair}) {
            int next = used + (groups > 0 ? TITLE_GROUP_GAP : 0) + width;
            if (next > room + spare) {
                break;
            }
            used = next;
            groups++;
        }
        titleX = menuX - Math.max(0, used - room);
        addLayerMenu(titleW);
        if (groups == 0) {
            return;
        }

        int y = toolY();
        int step = TITLE_TOOL + TITLE_TOOL_GAP;
        int left = x + w - TITLE_TOOL;
        moreButton = titleTool(left, y, ToolGlyph.MORE, "creativeretabbed.tabs.more", this::toggleMenu);
        if (groups > 1) {
            dividers.add(left - TITLE_GROUP_GAP / 2 - 1);
            left -= TITLE_GROUP_GAP + pair;
            undoButton = titleTool(left, y, ToolGlyph.UNDO, "creativeretabbed.undo.tooltip",
                    () -> stepHistory(false));
            redoButton = titleTool(left + step, y, ToolGlyph.REDO, "creativeretabbed.redo.tooltip",
                    () -> stepHistory(true));
        }
        if (groups > 2) {
            dividers.add(left - TITLE_GROUP_GAP / 2 - 1);
            left -= TITLE_GROUP_GAP + pair;
            copyButton = titleTool(left, y, ToolGlyph.COPY, "creativeretabbed.banner.style.copy", this::copyStyle);
            pasteButton = titleTool(left + step, y, ToolGlyph.PASTE, "creativeretabbed.banner.style.paste",
                    this::pasteStyle);
        }
        refreshTitleTools();
    }

    // More menu
    private void toggleMenu() {
        List<EditorMenu.Item> items = List.of(
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tour.replayHere"), this::replayDemo),
                new EditorMenu.Item(Component.translatable("creativeretabbed.colors.resetAll"), true, () -> true,
                        this::resetBanner));
        menu = new EditorMenu(this.font, moreButton.getX() + TITLE_TOOL, moreButton.getY() + TITLE_TOOL + 2, true,
                false, items, this.width, this.height);
    }

    private void replayDemo() {
        imageTour.dismiss();
        colorTour.dismiss();
        tour.replay();
    }

    private void resetBanner() {
        draft.kinds().forEach(draft::resetLayer);
        hsv.owner = null;
        rebuildWidgets();
    }

    private ToolIconButton titleTool(int x, int y, ToolGlyph glyph, String key, Runnable action) {
        Component label = Component.translatable(key);
        ToolIconButton button = new ToolIconButton(x, y, TITLE_TOOL, glyph, label, b -> action.run())
                .look(ToolIconButton.Look.PLAIN)
                .tooltip(label);
        return addRenderableWidget(button);
    }

    private void refreshTitleTools() {
        if (undoButton != null) {
            undoButton.active = history.canUndo();
            redoButton.active = history.canRedo();
        }
        if (pasteButton != null) {
            pasteButton.active = LayerDraft.hasClip();
        }
    }

    // Style copy and paste
    private void copyStyle() {
        if (mirror) {
            return;
        }
        LayerDraft.copy(draft);
        Feedback.info(Component.translatable("creativeretabbed.banner.style.copied"));
        refreshTitleTools();
    }

    private void pasteStyle() {
        if (mirror || !LayerDraft.hasClip()) {
            return;
        }
        draft.paste();
        pendingBannerDeletes.remove(draft.bannerRef);
        pendingBoxDeletes.remove(draft.boxRef);
        Feedback.info(Component.translatable("creativeretabbed.banner.style.pasted"));
        hsv.owner = null;
        rebuildWidgets();
    }

    // Undo and redo
    private Step step() {
        return new Step(draft.snapshot(), selected, new LinkedHashSet<>(pendingBannerDeletes),
                new LinkedHashSet<>(pendingBoxDeletes));
    }

    private boolean pointerDown() {
        long window = Minecraft.getInstance().getWindow().getWindow();
        return GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    private void recordHistory() {
        if (mirror || pointerDown()) {
            return;
        }
        String print = draft.fingerprint();
        if (print.equals(heldPrint)) {
            return;
        }
        history.push(new Step(held.draft(), selected, held.bannerDeletes(), held.boxDeletes()));
        held = step();
        heldPrint = print;
        refreshTitleTools();
    }

    private void stepHistory(boolean redo) {
        if (mirror) {
            return;
        }
        String print = draft.fingerprint();
        if (!print.equals(heldPrint)) {
            history.push(new Step(held.draft(), selected, held.bannerDeletes(), held.boxDeletes()));
            held = step();
            heldPrint = print;
        }
        if (redo ? !history.canRedo() : !history.canUndo()) {
            return;
        }
        Step to = redo ? history.redo(step()) : history.undo(step());
        draft.restore(to.draft());
        pendingBannerDeletes.clear();
        pendingBannerDeletes.addAll(to.bannerDeletes());
        pendingBoxDeletes.clear();
        pendingBoxDeletes.addAll(to.boxDeletes());
        selected = to.layer();
        held = step();
        heldPrint = draft.fingerprint();
        hsv.owner = null;
        rebuildWidgets();
    }

    // Fill modes
    private List<LayerDraft.Fill> modes() {
        List<LayerDraft.Fill> out = new ArrayList<>();
        for (LayerDraft.Fill f : SWITCH_ORDER) {
            if (selected.fills.contains(f)) {
                out.add(f);
            }
        }
        return out;
    }

    private LayerDraft.Fill modeOf(LayerDraft.Kind kind) {
        LayerDraft.Fill f = draft.layer(kind).fill;
        return f == LayerDraft.Fill.GRADIENT ? LayerDraft.Fill.SOLID : f;
    }

    private Component modeName(LayerDraft.Fill mode) {
        return mode == LayerDraft.Fill.SOLID ? Component.translatable(K + "fill.color") : fillName(mode);
    }

    private LayerDraft.Fill colorFill() {
        LayerDraft.Fill f = lastColor.get(selected);
        return f != null && selected.fills.contains(f) ? f : LayerDraft.Fill.SOLID;
    }

    private void setFill(LayerDraft.Fill fill) {
        LayerDraft.Fill current = layer().fill;
        if (current == LayerDraft.Fill.SOLID || current == LayerDraft.Fill.GRADIENT) {
            lastColor.put(selected, current);
        }
        layer().setFill(fill);
        if (!gradient()) {
            tab = Tab.COLORS;
        }
        rebuildWidgets();
    }

    private void resetLayer() {
        draft.resetLayer(selected);
        hsv.owner = null;
        if (!gradient()) {
            tab = Tab.COLORS;
        }
        rebuildWidgets();
    }

    // Top row
    private int addTopRow(int x, int y, int w) {
        List<AbstractWidget> row = new ArrayList<>();
        LayerDraft.Layer l = layer();
        List<LayerDraft.Fill> modes = modes();

        if (modes.size() > 1) {
            LayerDraft.Fill current = modeOf(selected);
            for (LayerDraft.Fill mode : modes) {
                MutableComponent label = modeName(mode).copy();
                if (mode == current) {
                    label = label.withStyle(ChatFormatting.UNDERLINE);
                }
                GlassButton button = new GlassButton(0, y, 1, ROW, label, b -> {
                    if (modeOf(selected) != mode) {
                        setFill(mode == LayerDraft.Fill.SOLID ? colorFill() : mode);
                    }
                });
                row.add(button);
                modeButtons.add(button);
                if (mode == LayerDraft.Fill.IMAGE) {
                    imageButton = button;
                } else if (mode == LayerDraft.Fill.SOLID) {
                    colorButton = button;
                }
            }
        }

        if (l.on() && l.fill != LayerDraft.Fill.AUTO && l.fill != LayerDraft.Fill.IMAGE
                && selected.fills.contains(LayerDraft.Fill.GRADIENT)) {
            Runnable flip = () -> setFill(gradient() ? LayerDraft.Fill.SOLID : LayerDraft.Fill.GRADIENT);
            CycleActionButton toggle = new CycleActionButton(0, y, 1, ROW,
                    nameValue(fillName(LayerDraft.Fill.GRADIENT), gradient() ? CommonComponents.OPTION_ON
                            : CommonComponents.OPTION_OFF), flip, flip);
            row.add(toggle);
            gradientButton = toggle;
        }

        row.add(new GlassButton(0, y, 1, ROW,
                Component.translatable("creativeretabbed.colors.resetShort"), b -> resetLayer()));

        int n = row.size();
        int each = MenuLayout.split(w, n);
        for (int i = 0; i < n; i++) {
            AbstractWidget widget = row.get(i);
            widget.setX(MenuLayout.splitX(x, w, n, i));
            widget.setWidth(each);
            addRenderableWidget(widget);
        }
        return y + ROW + GAP;
    }

    // Tabs and footer
    private void addTabs(int x, int y, int w) {
        Tab[] tabs = Tab.values();
        int each = MenuLayout.split(w, tabs.length);
        for (int i = 0; i < tabs.length; i++) {
            Tab page = tabs[i];
            MutableComponent label = Component.translatable(K + "tab." + page.name().toLowerCase(Locale.ROOT));
            if (page == tab) {
                label = label.withStyle(ChatFormatting.UNDERLINE);
            }
            addRenderableWidget(new GlassButton(MenuLayout.splitX(x, w, tabs.length, i), y, each, ROW, label, b -> {
                if (tab != page) {
                    tab = page;
                    rebuildWidgets();
                }
            }));
        }
    }

    private void addFooter(int x, int y, int w) {
        int each = MenuLayout.split(w, 2);
        addRenderableWidget(new GlassButton(MenuLayout.splitX(x, w, 2, 0), y, each, ROW,
                Component.translatable(K + "done"), b -> confirm())
                .style(GlassButton.Style.ACCENT));
        addRenderableWidget(new GlassButton(MenuLayout.splitX(x, w, 2, 1), y, each, ROW,
                Component.translatable(K + "discard"), b -> cancel()));
    }

    private boolean hasOption() {
        LayerDraft.Layer l = layer();
        if (!l.on()) {
            return false;
        }
        return switch (selected) {
            case TEXT, TEXT2, OUTLINE, SHADOW -> true;
            case BOX -> l.fill == LayerDraft.Fill.SOLID;
            default -> false;
        };
    }

    // Color pickers
    private void addColors(Rect r) {
        int y = r.y();
        int bottom = r.y() + r.h();
        if (gradient()) {
            ramp = new LayerWidgets.Ramp(r.x(), y, r.w(), 10, 6, () -> layer().gradient,
                    this::syncHsv, Component.translatable(K + "ramp.tip"));
            addRenderableWidget(ramp);
            y += 16 + GAP;
        }
        int hexY = bottom - ROW;
        int hueY = hexY - GAP - HUE_H;
        int svH = Math.max(20, hueY - GAP - y);
        svPad = new LayerWidgets.SvPad(r.x(), y, r.w(), svH, hsv, this::colorChanged);
        addRenderableWidget(svPad);
        hueStrip = new LayerWidgets.HueStrip(r.x(), hueY, r.w(), HUE_H, hsv, this::colorChanged);
        addRenderableWidget(hueStrip);
        int copyW = 50;
        addHexField(r.x(), hexY, r.w() - copyW - GAP, ROW);
        addRenderableWidget(new GlassButton(r.x() + r.w() - copyW, hexY, copyW, ROW,
                Component.translatable("creativeretabbed.colors.copy"),
                b -> {
                    if (!mirror) {
                        this.minecraft.keyboardHandler.setClipboard(
                                String.format(Locale.ROOT, "#%06X", editedStop().argb & 0xFFFFFF));
                    }
                }));
    }

    private void addHexField(int x, int y, int w, int h) {
        EditBox box = new EditBox(this.font, x, y, w, h, Component.empty());
        box.setMaxLength(7);
        box.setResponder(text -> {
            if (hexRefreshing) {
                return;
            }
            String s = text.startsWith("#") ? text.substring(1) : text;
            Integer parsed = s.length() == 6 ? ColorUtil.parseHex(s) : null;
            if (parsed == null) {
                return;
            }
            LayerDraft.Stop stop = editedStop();
            stop.argb = (stop.argb & 0xFF000000) | (parsed & 0xFFFFFF);
            hsv.load(stop.argb, stop);
            lastWritten = stop.argb;
        });
        hexBox = box;
        addRenderableWidget(box);
        refreshHex();
    }

    // Option rows
    private void addOptionRow(int x, int y, int w) {
        switch (selected) {
            case TEXT -> {
                cutoffSlider = new LayerWidgets.ValueSlider(x, y, w, ROW, 0.2, 1.0,
                        () -> draft.cutoff, v -> draft.cutoff = (float) v, v -> Math.round(v * 100) / 100.0,
                        v -> nameValue("cutoff.short", Component.literal(Math.round(v * 100) + "%")));
                addRenderableWidget(cutoffSlider);
            }
            case TEXT2 -> addRenderableWidget(new LayerWidgets.ValueSlider(x, y, w, ROW, 0, 8,
                    this::splitRow, v -> draft.split = Math.round(v) / 9f, v -> (double) Math.round(v),
                    v -> nameValue("split", Math.round(v) == 0 ? Component.translatable(K + "split.top")
                            : Component.translatable(K + "split.value", Math.round(v)))));
            case OUTLINE -> {
                Runnable flip = () -> {
                    draft.outlineSquare = !draft.outlineSquare;
                    rebuildWidgets();
                };
                addRenderableWidget(new CycleActionButton(x, y, w, ROW, cornersLabel(), flip, flip));
            }
            case SHADOW -> addRenderableWidget(new CycleActionButton(x, y, w, ROW, offsetLabel(),
                    () -> stepOffset(1), () -> stepOffset(-1)));
            case BOX -> addRenderableWidget(new LayerWidgets.ValueSlider(x, y, w, ROW, 0.0, 1.0,
                    () -> ((draft.boxArgb() >>> 24) & 0xFF) / 255.0, v -> {
                        LayerDraft.Stop stop = draft.layer(LayerDraft.Kind.BOX).gradient.first();
                        int a = (int) Math.round(Mth.clamp(v, 0, 1) * 255);
                        stop.argb = (a << 24) | (stop.argb & 0xFFFFFF);
                        syncHsv();
                    }, v -> Math.round(v * 100) / 100.0,
                    v -> nameValue("opacity", Component.literal(Math.round(v * 100) + "%"))));
            default -> { }
        }
    }

    // Option labels and steps
    private static final String[] OFFSET_KEYS = {"small", "down", "large"};

    private Component cornersLabel() {
        return nameValue("corners", Component.translatable(K + (draft.outlineSquare ? "corners.filled" : "corners.open")));
    }

    private Component offsetLabel() {
        int i = offsetIndex();
        return nameValue("offset", i < 0 ? Component.literal(draft.shadowDx + ", " + draft.shadowDy)
                : Component.translatable(K + "offset." + OFFSET_KEYS[i]));
    }

    private void stepOffset(int dir) {
        int i = Math.floorMod(Math.max(0, offsetIndex()) + dir, OFFSETS.length);
        draft.shadowDx = OFFSETS[i][0];
        draft.shadowDy = OFFSETS[i][1];
        rebuildWidgets();
    }

    private int offsetIndex() {
        for (int i = 0; i < OFFSETS.length; i++) {
            if (OFFSETS[i][0] == draft.shadowDx && OFFSETS[i][1] == draft.shadowDy) {
                return i;
            }
        }
        return -1;
    }

    private double splitRow() {
        return Mth.clamp(Math.round(draft.split * 9), 0, 8);
    }

    // Gradient geometry
    private LayerWidgets.Geometry geometry() {
        boolean text = selected.onText();
        var position = titlePosition();
        int tw = textWidth(position);
        return new LayerWidgets.Geometry() {
            @Override
            public GradientSpec spec() {
                return layer().gradient.spec();
            }

            @Override
            public void set(GradientSpec spec) {
                layer().gradient.apply(spec);
            }

            @Override
            public float boxX() {
                return text ? position.x() : 0;
            }

            @Override
            public float boxY() {
                return text ? position.y() : 0;
            }

            @Override
            public float boxW() {
                return text ? tw : BANNER_W;
            }

            @Override
            public float boxH() {
                return text ? 9 : BANNER_H;
            }
        };
    }

    private int[] viewRegion() {
        if (selected.onText()) {
            var position = titlePosition();
            int x = position.x() - 3;
            return new int[] {x, position.y() - 3, Math.min(BANNER_W - x, textWidth(position) + 6), 14};
        }
        return new int[] {0, 0, BANNER_W, BANNER_H};
    }

    // Direction tab
    private void addDirection(Rect r) {
        LayerWidgets.Geometry geo = geometry();
        boolean radial = layer().gradient.spec().shape() == GradientSpec.Shape.RADIAL;
        int bottom = r.y() + r.h();
        int sliderY = bottom - ROW;
        int shapeY = sliderY - GAP - ROW;
        int arrowY = shapeY - GAP - ROW;
        int[] region = viewRegion();

        addRenderableWidget(new LayerWidgets.DirectionPad(r.x(), r.y(), r.w(), Math.max(24, arrowY - GAP - r.y()),
                region[0], region[1], region[2], region[3], (g, hovered) -> paintBanner(g, false, hovered), geo,
                true, Component.translatable(K + "pad.tip")));

        int each = MenuLayout.split(r.w(), 8);
        for (int i = 0; i < 8; i++) {
            int deg = i * 45;
            LayerWidgets.ArrowButton arrow = new LayerWidgets.ArrowButton(MenuLayout.splitX(r.x(), r.w(), 8, i), arrowY,
                    each, ROW, i, b -> geo.set(geo.spec().pointing(
                            LayerWidgets.normalAngle(deg, geo.boxW(), geo.boxH()))));
            arrow.active = !radial;
            if (radial) {
                arrow.setTooltip(Tooltip.create(Component.translatable(K + "point.radial")));
            }
            addRenderableWidget(arrow);
        }

        int half = MenuLayout.split(r.w(), 2);
        addRenderableWidget(new CycleActionButton(r.x(), shapeY, half, ROW, shapeLabel(), () -> stepShape(1),
                () -> stepShape(-1)));
        addRenderableWidget(new GlassButton(MenuLayout.splitX(r.x(), r.w(), 2, 1), shapeY, half, ROW,
                Component.translatable(K + "reverse"), b -> layer().gradient.reverse()));

        LayerWidgets.ValueSlider angle = new LayerWidgets.ValueSlider(r.x(), sliderY, half, ROW, 0, 359,
                () -> LayerWidgets.pixelAngle(geo.spec(), geo.boxW(), geo.boxH()),
                v -> geo.set(geo.spec().withAngle(LayerWidgets.normalAngle(v, geo.boxW(), geo.boxH()))),
                v -> {
                    double n = Math.round(v / 45) * 45;
                    return Math.abs(v - n) < 4 ? n % 360 : Math.round(v);
                }, v -> nameValue("angle", Component.literal(Math.round(v) % 360 + "°")));
        angle.active = !radial;
        addRenderableWidget(angle);
        addRenderableWidget(new LayerWidgets.ValueSlider(MenuLayout.splitX(r.x(), r.w(), 2, 1), sliderY, half, ROW,
                0.25, 3.0, () -> layer().gradient.spec().spread(),
                v -> layer().gradient.apply(layer().gradient.spec().withSpread((float) v)),
                v -> Math.abs(v - 1) < 0.04 ? 1.0 : Math.round(v * 20) / 20.0,
                v -> nameValue("spread", Component.literal(Math.round(v * 100) + "%"))));
    }

    // Gradient shape
    private static String shapeKey(GradientSpec.Shape shape) {
        return switch (shape) {
            case LINEAR -> "linear";
            case MIRROR -> "mirror";
            case RADIAL -> "radial";
        };
    }

    private Component shapeLabel() {
        return nameValue("shape", Component.translatable(K + "shape." + shapeKey(layer().gradient.spec().shape())));
    }

    private void stepShape(int dir) {
        GradientSpec.Shape[] shapes = GradientSpec.Shape.values();
        GradientSpec spec = layer().gradient.spec();
        GradientSpec.Shape next = shapes[Math.floorMod(spec.shape().ordinal() + dir, shapes.length)];
        layer().gradient.apply(spec.withShape(next));
        rebuildWidgets();
    }

    // Style tab
    private void addStyle(Rect r) {
        int perRow = r.w() >= 300 ? 6 : 3;
        List<Component> names = new ArrayList<>();
        for (GradientSpec.Pattern p : PATTERNS) {
            names.add(Component.translatable(K + "pattern." + p.name().toLowerCase(Locale.ROOT)));
        }
        LayerWidgets.Tiles tiles = new LayerWidgets.Tiles(r.x(), r.y(), r.w(), 24, 10, perRow, PATTERNS, names,
                () -> layer().gradient.spec(), p -> {
                    layer().gradient.apply(layer().gradient.spec().withPattern(p));
                    rebuildWidgets();
                });
        addRenderableWidget(tiles);
        int y = r.y() + tiles.getHeight() + GAP;

        GradientSpec spec = layer().gradient.spec();
        boolean smooth = spec.pattern() == GradientSpec.Pattern.SMOOTH;
        int each = MenuLayout.split(r.w(), 3);
        CycleActionButton steps = new CycleActionButton(r.x(), y, each, ROW, stepsLabel(spec.tones()),
                () -> stepTones(1), () -> stepTones(-1));
        steps.active = !smooth;
        if (smooth) {
            steps.setTooltip(Tooltip.create(Component.translatable(K + "steps.smooth.tip")));
        }
        addRenderableWidget(steps);
        Runnable flipFine = () -> {
            layer().gradient.apply(layer().gradient.spec().withFine(!layer().gradient.spec().fine()));
            rebuildWidgets();
        };
        addRenderableWidget(new CycleActionButton(MenuLayout.splitX(r.x(), r.w(), 3, 1), y, each, ROW,
                nameValue("pixels", Component.translatable(K + (spec.fine() ? "pixels.fine" : "pixels.chunky"))),
                flipFine, flipFine));
        addRenderableWidget(new CycleActionButton(MenuLayout.splitX(r.x(), r.w(), 3, 2), y, each, ROW,
                nameValue("mix", blendName(spec.blend())), () -> stepBlend(1), () -> stepBlend(-1)));
        y += ROW + GAP;

        int[] region = viewRegion();
        if (r.y() + r.h() - y >= 20) {
            addRenderableWidget(new LayerWidgets.DirectionPad(r.x(), y, r.w(), r.y() + r.h() - y, region[0], region[1],
                    region[2], region[3], (g, hovered) -> paintBanner(g, false, hovered), geometry(), false, null));
        }
    }

    private Component stepsLabel(int tones) {
        return nameValue("steps", tones == 0 ? Component.translatable(K + "steps.auto")
                : Component.literal(String.valueOf(tones)));
    }

    private void stepTones(int dir) {
        int tones = layer().gradient.spec().tones();
        int i = 0;
        for (int k = 0; k < TONES.length; k++) {
            if (TONES[k] == tones) {
                i = k;
            }
        }
        layer().gradient.apply(layer().gradient.spec().withTones(TONES[Math.floorMod(i + dir, TONES.length)]));
        rebuildWidgets();
    }

    private Component blendName(GradientSpec.Blend blend) {
        return switch (blend) {
            case RGB -> Component.literal("RGB");
            case OKLAB -> Component.literal("OKLab");
            case HUE -> Component.translatable(K + "mix.hue");
        };
    }

    private void stepBlend(int dir) {
        GradientSpec.Blend[] blends = GradientSpec.Blend.values();
        GradientSpec spec = layer().gradient.spec();
        layer().gradient.apply(spec.withBlend(blends[Math.floorMod(spec.blend().ordinal() + dir, blends.length)]));
        rebuildWidgets();
    }

    // Upload row
    private Rect addUploadRow(Rect r, boolean box) {
        String ref = box ? draft.boxRef : draft.bannerRef;
        boolean isUpload = ref != null && ref.startsWith("file:");
        List<AbstractWidget> row = new ArrayList<>();
        row.add(new GlassButton(0, r.y(), 1, ROW, Component.translatable("creativeretabbed.banner.upload"), b -> {
            if (box) {
                uploadBox();
            } else {
                uploadBanner();
            }
        }));
        if (!box || isUpload) {
            GlassButton delete = new GlassButton(0, r.y(), 1, ROW,
                    Component.translatable("creativeretabbed.banner.delete"), b -> {
                        if (box) {
                            confirmDeleteBox();
                        } else {
                            confirmDeleteBanner();
                        }
                    }).style(GlassButton.Style.DANGER);
            delete.active = isUpload;
            if (!isUpload) {
                delete.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.banner.delete.onlyUploads")));
            }
            row.add(delete);
        }
        int n = row.size();
        for (int i = 0; i < n; i++) {
            AbstractWidget widget = row.get(i);
            widget.setX(MenuLayout.splitX(r.x(), r.w(), n, i));
            widget.setWidth(MenuLayout.split(r.w(), n));
            addRenderableWidget(widget);
        }
        int top = r.y() + ROW + GAP;
        return new Rect(r.x(), top, r.w(), Math.max(0, r.y() + r.h() - top));
    }

    // Banner image tab
    private void addBannerImage(Rect r) {
        r = addUploadRow(r, false);
        boolean canAnimate = draft.bannerTexture != null && BannerAnimation.isAnimatable(draft.bannerTexture);
        List<String> pool = BannerEditor.poolFor(id);
        boolean hasPool = !pool.isEmpty();
        List<AbstractWidget> options = new ArrayList<>();
        GlassToggle animated = new GlassToggle(0, 0, Component.translatable("creativeretabbed.banner.animated"),
                canAnimate && draft.bannerAnimated, checked -> {
                    draft.bannerAnimated = checked;
                    rebuildWidgets();
                });
        animated.active = canAnimate;
        if (!canAnimate) {
            animated.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.banner.animated.singleFrame")));
        }
        options.add(animated);
        if (canAnimate && draft.bannerAnimated) {
            options.add(new LayerWidgets.ValueSlider(0, 0, 96, ROW, 1, 10,
                    () -> draft.bannerFrameTicks, v -> draft.bannerFrameTicks = (int) Math.round(v), Math::round,
                    v -> nameValue(Component.translatable("creativeretabbed.banner.speed"),
                            Component.literal(Math.round(v) + "t"))));
        }
        if (hasPool) {
            options.add(new GlassToggle(0, 0, Component.translatable("creativeretabbed.banner.showAll"),
                    Config.showAllBanners(), checked -> {
                        if (!mirror) {
                            Config.setShowAllBanners(checked);
                        }
                        rebuildWidgets();
                    }));
        }
        if (BannerGrid.fitsTwo(r.w())) {
            options.add(new GlassToggle(0, 0, Component.translatable("creativeretabbed.banner.twoColumns"),
                    Config.bannerGalleryColumns() == 2, checked -> {
                        if (!mirror) {
                            Config.setBannerGalleryColumns(checked ? 2 : 1);
                        }
                        rebuildWidgets();
                    }));
        }
        int listTop = flow(options, r.x(), r.y(), r.w());
        galleryColumns = BannerGrid.columnsFor(r.w());
        bannerGallery = new BannerGallery(this.minecraft, r.w(), Math.max(20, r.y() + r.h() - listTop), listTop,
                BannerTextures.HEIGHT + 6);
        bannerGallery.setX(r.x());
        boolean restrict = hasPool && !Config.showAllBanners() && !(DevMode.isUnlocked() && Config.devAllBannerPools());
        Collection<String> refs;
        if (restrict) {
            LinkedHashSet<String> merged = new LinkedHashSet<>(pool);
            merged.addAll(Config.extraPoolFor(id));
            importedImages.includeBanners(merged);
            refs = merged;
        } else {
            refs = BannerTextures.gallery();
        }
        List<String> drawable = new ArrayList<>();
        for (String ref : refs) {
            if (!pendingBannerDeletes.contains(ref) && BannerTextures.available(ref)) {
                drawable.add(ref);
            }
        }
        bannerGallery.setRefs(drawable);
        addRenderableWidget(bannerGallery);
    }

    // Flow layout helper
    private int flow(List<AbstractWidget> widgets, int x, int y, int w) {
        int cx = x;
        for (AbstractWidget widget : widgets) {
            if (cx > x && cx + widget.getWidth() > x + w) {
                cx = x;
                y += ROW + GAP;
            }
            widget.setPosition(cx, y + (ROW - widget.getHeight()) / 2);
            addRenderableWidget(widget);
            cx += widget.getWidth() + GAP * 2;
        }
        return y + ROW + GAP;
    }

    // Box image tab
    private void addBoxImage(Rect r) {
        r = addUploadRow(r, true);
        int y = r.y();
        int half = MenuLayout.split(r.w(), 2);
        addRenderableWidget(new LayerWidgets.ValueSlider(r.x(), y, half, ROW, 0, 1, () -> draft.boxDarken,
                v -> draft.boxDarken = (float) v, v -> Math.round(v * 100) / 100.0,
                v -> nameValue(Component.translatable("creativeretabbed.colors.boxDarken"),
                        Component.literal(Math.round(v * 100) + "%"))));
        addRenderableWidget(new LayerWidgets.ValueSlider(MenuLayout.splitX(r.x(), r.w(), 2, 1), y, half, ROW, 0, 1,
                () -> draft.boxOpacity, v -> draft.boxOpacity = (float) v, v -> Math.round(v * 100) / 100.0,
                v -> nameValue(Component.translatable("creativeretabbed.colors.boxOpacity"),
                        Component.literal(Math.round(v * 100) + "%"))));
        int listTop = y + ROW + GAP;
        galleryColumns = BannerGrid.columnsFor(r.w());
        boxGallery = new BoxGallery(this.minecraft, r.w(), Math.max(20, r.y() + r.h() - listTop), listTop,
                BoxTextures.HEIGHT + 10);
        boxGallery.setX(r.x());
        List<String> boxRefs = new ArrayList<>(BoxTextures.gallery());
        boxRefs.removeAll(pendingBoxDeletes);
        boxGallery.setRefs(boxRefs);
        addRenderableWidget(boxGallery);
    }

    // Uploads and deletes
    private void uploadBanner() {
        if (mirror) {
            return;
        }
        Optional<Path> chosen = BannerTextures.chooseFile();
        if (chosen.isEmpty()) {
            return;
        }
        try {
            String ref = importedImages.importBanner(chosen.get());
            draft.bannerRef = ref;
            draft.bannerTexture = BannerTextures.resolve(ref);
            draft.syncAnimation();
            rebuildWidgets();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to import banner image", e);
        }
    }

    private void confirmDeleteBanner() {
        if (mirror) {
            return;
        }
        String ref = draft.bannerRef;
        Minecraft mc = this.minecraft;
        var host = mc.screen;
        mc.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                pendingBannerDeletes.add(ref);
                draft.bannerRef = null;
                draft.bannerTexture = null;
                draft.syncAnimation();
            }
            mc.setScreen(host);
        }, Component.translatable("creativeretabbed.banner.delete.title"),
                Component.translatable("creativeretabbed.banner.delete.message", ref)));
    }

    private void uploadBox() {
        if (mirror) {
            return;
        }
        Optional<Path> chosen = BoxTextures.chooseFile();
        if (chosen.isEmpty()) {
            return;
        }
        try {
            String ref = importedImages.importBox(chosen.get());
            draft.boxRef = ref;
            draft.boxTexture = BoxTextures.resolve(ref);
            rebuildWidgets();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to import box texture image", e);
        }
    }

    private void confirmDeleteBox() {
        if (mirror) {
            return;
        }
        String ref = draft.boxRef;
        Minecraft mc = this.minecraft;
        var host = mc.screen;
        mc.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                pendingBoxDeletes.add(ref);
                draft.boxRef = null;
                draft.boxTexture = null;
            }
            mc.setScreen(host);
        }, Component.translatable("creativeretabbed.box.delete.title"),
                Component.translatable("creativeretabbed.box.delete.message", ref)));
    }

    // Confirm and cancel
    private void confirm() {
        if (mirror) {
            return;
        }
        keepEdits(true);
        leave();
    }

    private void cancel() {
        if (mirror) {
            return;
        }
        settled = true;
        importedImages.discard();
        pendingBannerDeletes.clear();
        pendingBoxDeletes.clear();
        leave();
    }

    // Deleting pending files
    private void deletePending() {
        EditorImageImports.deleteSavedImages(pendingBannerDeletes, pendingBoxDeletes);
        pendingBannerDeletes.clear();
        pendingBoxDeletes.clear();
    }

    // Closing
    @Override
    public void onClose() {
        if (mirror) {
            return;
        }
        keepEdits(false);
        leave();
    }

    private void leave() {
        endTour();
        LayerWidgets.releaseTextures();
        if (embedded) {
            onEmbeddedDone.run();
            return;
        }
        ScreenNav.back();
    }

    // Screenshots
    @Override
    public void quickScreenshot(boolean textOnly) {
        String label = sectionName.getString();
        if (textOnly) {
            var position = titlePosition();
            int w = font.width(SectionBanner.clampedTitle(font, sectionName, position.width(draft.cutoff)));
            BannerScreenshot.captureText(BANNER_W, BANNER_H, label,
                    new BannerScreenshot.Crop(position.x() - 4, position.y() - 3, position.x() + w + 3, position.y() + 9 + 2),
                    g -> paintBanner(g, true, false));
        } else {
            BannerScreenshot.capture(BANNER_W, BANNER_H, label, g -> paintBanner(g, true, false));
        }
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!embedded) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
        if (panel != null) {
            GlassSkin.panel(g, panel.x(), panel.y(), panel.w(), panel.h());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        recordHistory();
        syncHsv();
        hoverBannerTooltip = null;
        boolean masked = menuOpen() || (!embedded && tourCovers(mouseX, mouseY));
        super.render(g, masked ? -1000 : mouseX, masked ? -1000 : mouseY, partialTick);
        for (int x : dividers) {
            g.fill(x, titleY - 1, x + 1, titleY + 9, (GlassSkin.mutedTextColor() & 0x00FFFFFF) | 0x80000000);
        }
        g.drawString(this.font, Component.translatable(K + "title"), titleX, titleY,
                GlassSkin.titleTextColor(), GlassSkin.shadow());
        if (menu != null) {
            GlassDropdown.begin(g);
            menu.render(g, this.font, mouseX, mouseY);
            GlassDropdown.end(g);
        }
        if (preview != null && !masked) {
            LayerDraft.Kind hovered = preview.hoveredKind(mouseX, mouseY);
            if (hovered != null) {
                hoverBannerTooltip = layerName(hovered);
            }
        }
        if (!embedded) {
            renderTour(g, mouseX, mouseY);
        }
        if (hoverBannerTooltip != null && this.minecraft.screen != null) {
            this.minecraft.screen.setTooltipForNextRenderPass(hoverBannerTooltip);
        }
    }

    // Menu state
    private boolean menuOpen() {
        return menu != null;
    }

    // Input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!embedded && tourClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (menu != null) {
            EditorMenu open = menu;
            if (button == 0 && open.click(mouseX, mouseY) || !open.contains(mouseX, mouseY)) {
                menu = null;
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (menuOpen() || (!embedded && tourCovers(mouseX, mouseY))) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!embedded && tourBlocksTyping()) {
            return false;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!embedded && tourKey(keyCode)) {
            return true;
        }
        if (menuOpen()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                menu = null;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancel();
            return true;
        }
        if (hasControlDown() && (keyCode == GLFW.GLFW_KEY_Z || keyCode == GLFW.GLFW_KEY_Y)) {
            stepHistory(keyCode == GLFW.GLFW_KEY_Y || hasShiftDown());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Filenames and outlines
    private static String displayFilename(String ref) {
        if (ref.startsWith("file:") || ref.startsWith("remote:")) {
            return ref.substring(ref.indexOf(':') + 1);
        }
        int slash = ref.lastIndexOf('/');
        return slash >= 0 ? ref.substring(slash + 1) : ref;
    }

    private static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        LayerWidgets.outline(g, x1, y1, x2, y2, color);
    }

    private abstract class ImageGallery<E extends ContainerObjectSelectionList.Entry<E>>
            extends ContainerObjectSelectionList<E> {
        private final ListGlide glide = new ListGlide();

        ImageGallery(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            return glide.wheel(this, scrollY);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            glide.beginScroll(this);
            boolean handled = super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            glide.endScroll(this);
            return handled;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            glide.beforeRender(this);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }

        // Entries
        private int count;

        abstract E row(List<String> refs);

        void setRefs(List<String> refs) {
            clearEntries();
            count = refs.size();
            for (List<String> group : BannerGrid.chunk(refs, galleryColumns)) {
                addEntry(row(group));
            }
        }

        int size() {
            return count;
        }

        @Override
        public int getRowWidth() {
            return BannerGrid.rowWidth(galleryColumns);
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
        }
    }

    // Banner image gallery
    private class BannerGallery extends ImageGallery<BannerGallery.Row> {
        BannerGallery(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
        }

        @Override
        Row row(List<String> refs) {
            return new Row(refs);
        }

        // Cell geometry for the tour
        MenuTour.Rect topRow() {
            return new MenuTour.Rect(getX(), getY(), getWidth(), Math.min(getHeight(), this.itemHeight));
        }

        MenuTour.Rect cell(int index) {
            if (index < 0 || index >= size()) {
                return null;
            }
            int top = getRowTop(index / galleryColumns);
            int by = top + (this.itemHeight - 4 - BannerTextures.HEIGHT) / 2;
            int bx = BannerGrid.cellX(getRowLeft(), getRowWidth(), galleryColumns, index % galleryColumns);
            return new MenuTour.Rect(bx, by, BannerTextures.WIDTH, BannerTextures.HEIGHT);
        }

        private class Row extends ContainerObjectSelectionList.Entry<Row> {
            private final List<String> refs;

            Row(List<String> refs) {
                this.refs = refs;
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return RowChildren.none();
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return RowChildren.none();
            }

            @Override
            public boolean mouseClicked(double mx, double my, int button) {
                if (button != 0) {
                    return false;
                }
                int cell = BannerGrid.cellAt(mx, BannerGallery.this.getRowLeft(), getRowWidth(), galleryColumns);
                if (cell < 0 || cell >= refs.size()) {
                    return false;
                }
                String ref = refs.get(cell);
                ResourceLocation texture = BannerTextures.resolve(ref);
                if (texture == null) {
                    return false;
                }
                draft.bannerTexture = texture;
                draft.bannerRef = ref;
                draft.syncAnimation();
                rebuildWidgets();
                return true;
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                    int mouseX, int mouseY, boolean hovered, float partialTick) {
                int by = top + (rowHeight - BannerTextures.HEIGHT) / 2;
                for (int i = 0; i < refs.size(); i++) {
                    String ref = refs.get(i);
                    int bx = BannerGrid.cellX(left, rowWidth, galleryColumns, i);
                    boolean bannerHovered = BannerAnimation.isHovering(bx, by, BannerTextures.WIDTH,
                            BannerTextures.HEIGHT, mouseX, mouseY);
                    if (ref.equals(draft.bannerRef)) {
                        outline(g, bx - 1, by - 1, bx + BannerTextures.WIDTH + 1, by + BannerTextures.HEIGHT + 1, 0xFFFFFFFF);
                    } else if (bannerHovered) {
                        outline(g, bx - 1, by - 1, bx + BannerTextures.WIDTH + 1, by + BannerTextures.HEIGHT + 1, 0x80FFFFFF);
                    }
                    ResourceLocation texture = BannerTextures.preview(ref);
                    if (texture != null) {
                        int frame = BannerAnimation.get(texture)
                                .map(info -> BannerAnimation.currentFrame(texture, info, bannerHovered)).orElse(0);
                        g.blit(texture, bx, by, 0.0F, frame * BannerTextures.HEIGHT, BannerTextures.WIDTH,
                                BannerTextures.HEIGHT, BannerTextures.WIDTH, BannerAnimation.sheetHeight(texture));
                    }
                    if (bannerHovered) {
                        hoverBannerTooltip = Component.literal(displayFilename(ref));
                    }
                }
            }
        }
    }

    // Box image gallery
    private class BoxGallery extends ImageGallery<BoxGallery.Row> {
        BoxGallery(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
        }

        @Override
        Row row(List<String> refs) {
            return new Row(refs);
        }

        private class Row extends ContainerObjectSelectionList.Entry<Row> {
            private final List<String> refs;

            Row(List<String> refs) {
                this.refs = refs;
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return RowChildren.none();
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return RowChildren.none();
            }

            @Override
            public boolean mouseClicked(double mx, double my, int button) {
                if (button != 0) {
                    return false;
                }
                int cell = BannerGrid.cellAt(mx, BoxGallery.this.getRowLeft(), getRowWidth(), galleryColumns);
                if (cell < 0 || cell >= refs.size()) {
                    return false;
                }
                String ref = refs.get(cell);
                ResourceLocation texture = BoxTextures.resolve(ref);
                if (texture == null) {
                    return false;
                }
                draft.boxTexture = texture;
                draft.boxRef = ref;
                rebuildWidgets();
                return true;
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                    int mouseX, int mouseY, boolean hovered, float partialTick) {
                int previewW = BannerTextures.WIDTH;
                int previewH = BoxTextures.HEIGHT;
                int by = top + (rowHeight - previewH) / 2;
                for (int i = 0; i < refs.size(); i++) {
                    String ref = refs.get(i);
                    int bx = BannerGrid.cellX(left, rowWidth, galleryColumns, i);
                    boolean cellHovered = mouseX >= bx && mouseX < bx + previewW && mouseY >= by && mouseY < by + previewH;
                    if (ref.equals(draft.boxRef)) {
                        outline(g, bx - 1, by - 1, bx + previewW + 1, by + previewH + 1, 0xFFFFFFFF);
                    } else if (cellHovered) {
                        outline(g, bx - 1, by - 1, bx + previewW + 1, by + previewH + 1, 0x80FFFFFF);
                    }
                    ResourceLocation texture = BoxTextures.preview(ref);
                    OptionalInt nativeW = texture != null ? BoxTextures.nativeWidth(texture) : OptionalInt.empty();
                    if (texture != null && nativeW.isPresent()) {
                        BoxTextures.blit3Slice(g, texture, bx, by, previewW, previewH, nativeW.getAsInt(), BoxTextures.HEIGHT);
                    }
                }
            }
        }
    }
}
