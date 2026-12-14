package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.IntSupplier;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.nativesections.OverrideDiff;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

public class ColorPickerScreen extends ColorEditorScreen {
    // Modes
    private enum Mode { COLOR, IMAGE }

    // Edit targets
    private enum EditTarget { BANNER, BOX, TEXT, HIGHLIGHT }

    // Text targets
    private enum TextTarget { PRIMARY, SECONDARY, OUTLINE, SHADOW }

    // Section identity
    private final ResourceLocation id;
    private final Component sectionName;

    // Editor state
    private Mode mode;
    private EditTarget target = EditTarget.BANNER;
    private TextTarget textEditTarget = TextTarget.PRIMARY;

    // Banner color
    private final Hsva bannerHsva;
    private final Hsva bannerHsva2;
    private boolean bannerGradientEnabled;
    private ColorSpec.Direction bannerDirection = ColorSpec.NEW_GRADIENT_DIRECTION;
    private ColorSpec.Style bannerStyle = ColorSpec.NEW_GRADIENT_STYLE;
    // Text and box color
    private final Hsva boxHsva;
    private final Hsva textHsva;
    private final Hsva textHsva2;
    private boolean textGradientEnabled;
    private Hsva text2Hsva;
    private final Hsva text2Hsva2;
    private boolean text2GradientEnabled;
    private boolean twoTone;
    private float twoToneSplit;
    // Outline and shadow
    private final Hsva outlineHsva;
    private final Hsva outlineHsva2;
    private boolean outlineGradientEnabled;
    private boolean outlineEnabled;
    private boolean editingStop2;
    private boolean shadowEnabled;
    private boolean shadowUnlinked;
    private final Hsva shadowHsva;
    private float scrollCutoff;
    // Loaded originals
    private Loaded bannerLoaded;
    private Loaded textLoaded;
    private Loaded secondaryLoaded;
    private Loaded outlineLoaded;

    private record Loaded(ColorSpec original, ColorSpec asBuilt) {
        ColorSpec keep(ColorSpec built) {
            return original != null && original.isLayered() && built.equals(asBuilt) ? original : built;
        }

        Loaded flattened() {
            return new Loaded(null, asBuilt);
        }
    }

    // Mode flags
    private final boolean isMainTab;
    private final boolean highlightOnly;
    private boolean hasHighlight;
    private final Hsva highlightHsva;

    // Banner image
    private ResourceLocation selectedTexture;
    private String selectedRef;
    private boolean bannerAnimated;
    private int bannerFrameTicks = 2;

    // Box image
    private Mode boxMode;
    private ResourceLocation selectedBoxTexture;
    private String selectedBoxRef;
    private float boxDarken;
    private float boxOpacity;
    private boolean tintedBox;
    private final Set<String> pendingBannerDeletes = new LinkedHashSet<>();
    private final Set<String> pendingBoxDeletes = new LinkedHashSet<>();

    // Layout state
    private int previewY;
    private int panelTop;
    // Layout constants
    private static final int PICKER_MAX_W = 300;
    private static final int PICKER_INSET = 24;
    private static final int CONTRAST_PAD = 5;
    private static final int EMBED_PAD = 10;
    private int contentX;
    private int contentW;
    private int controlW = PICKER_MAX_W;
    private int galleryColumns = 1;
    private int contrastY;
    private int contrastH;
    private static final int ROW_H = 20;
    private static final int FULL_ROW_GAP = 6;
    private static final int FULL_SQUARE_H = 100;
    private static final int FULL_BAR_H = 16;
    private static final int REFERENCE_CONTENT_HEIGHT = 236;
    private static final float MIN_LAYOUT_SCALE = 0.5f;
    // Scaled layout
    private int rowGap = FULL_ROW_GAP;
    private int squareHeight = FULL_SQUARE_H;
    private int barHeight = FULL_BAR_H;
    // Hover and lists
    private Component hoverBannerTooltip;
    private GalleryList galleryList;
    private BoxGalleryList boxGalleryList;

    // Gradient textures
    private final GradientTexture svSquareTexture = new GradientTexture("sv_square");
    private final GradientTexture hueBarTexture = new GradientTexture("hue_bar");

    // Embedding and dev tools
    private DevTray devTray;
    private boolean embedded;
    private int embedX;
    private int embedY;
    private int embedW;
    private int embedH;
    private Runnable onEmbeddedDone;

    // Embedding
    public void embedInto(int x, int y, int width, int height, Runnable onDone) {
        this.embedded = true;
        this.embedX = x;
        this.embedY = y;
        this.embedW = width;
        this.embedH = height;
        this.onEmbeddedDone = onDone;
    }

    public boolean isEmbedded() {
        return embedded;
    }

    public void releaseEmbedded() {
        svSquareTexture.release();
        hueBarTexture.release();
    }

    // Area bounds
    private int areaTop() {
        return embedded ? embedY : 0;
    }

    private int areaBottom() {
        return embedded ? embedY + embedH : this.height;
    }

    private int areaCenterX() {
        return embedded ? embedX + embedW / 2 : this.width / 2;
    }

    // Construction
    public ColorPickerScreen(ResourceLocation id, Component sectionName, boolean isMainTab) {
        this(id, sectionName, isMainTab, false);
    }

    public ColorPickerScreen(ResourceLocation id, Component sectionName, boolean isMainTab,
            boolean highlightOnly) {
        super(Component.translatable("creativeretabbed.colors.pick"));
        this.id = id;
        this.sectionName = sectionName;

        // Load stored values
        ColorSpec bannerSpec = Config.bannerColorFor(id);
        this.bannerHsva = Hsva.fromArgb(bannerSpec.color1());
        this.bannerGradientEnabled = bannerSpec.isGradient();
        this.bannerHsva2 = Hsva.fromArgb(bannerSpec.isGradient() ? bannerSpec.color2() : bannerSpec.color1());
        this.bannerDirection = bannerSpec.directionOrNewDefault();
        this.bannerStyle = bannerSpec.styleOrNewDefault();

        this.boxHsva = Hsva.fromArgb(Config.boxColorFor(id));

        ColorSpec textSpec = Config.textColorFor(id);
        this.textHsva = Hsva.fromArgb(textSpec.color1());
        this.textGradientEnabled = textSpec.isGradient();
        this.textHsva2 = Hsva.fromArgb(textSpec.isGradient() ? textSpec.color2() : textSpec.color1());

        ColorSpec secondary = Config.textSecondaryColorFor(id);
        this.twoTone = secondary != null;
        ColorSpec secondarySpec = secondary != null ? secondary : ColorSpec.solid(0xFFCEA05A);
        this.text2Hsva = Hsva.fromArgb(secondarySpec.color1());
        this.text2GradientEnabled = secondarySpec.isGradient();
        this.text2Hsva2 = Hsva.fromArgb(secondarySpec.isGradient() ? secondarySpec.color2() : secondarySpec.color1());
        this.twoToneSplit = Config.twoToneSplitFor(id);

        ColorSpec outline = Config.textOutlineColorFor(id);
        this.outlineEnabled = outline != null;
        ColorSpec outlineSpec = outline != null ? outline : Config.defaultTextOutlineSpec();
        this.outlineHsva = Hsva.fromArgb(outlineSpec.color1());
        this.outlineGradientEnabled = outlineSpec.isGradient();
        this.outlineHsva2 = Hsva.fromArgb(outlineSpec.isGradient() ? outlineSpec.color2() : outlineSpec.color1());

        this.shadowEnabled = Config.titleTextShadow(id);
        Integer shadowColor = Config.textShadowColorFor(id);
        this.shadowUnlinked = shadowColor != null;
        this.shadowHsva = Hsva.fromArgb(shadowColor != null ? shadowColor : Config.DEFAULT_TEXT_SHADOW_COLOR.get());
        this.scrollCutoff = Config.scrollCutoffFor(id);
        this.bannerLoaded = new Loaded(bannerSpec,
                buildSpec(bannerHsva, bannerGradientEnabled, bannerHsva2, bannerDirection, bannerStyle));
        this.textLoaded = new Loaded(textSpec, buildSpec(textHsva, textGradientEnabled, textHsva2,
                ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
        this.secondaryLoaded = new Loaded(secondary, buildSpec(text2Hsva, text2GradientEnabled, text2Hsva2,
                ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
        this.outlineLoaded = new Loaded(outline, buildSpec(outlineHsva, outlineGradientEnabled, outlineHsva2,
                ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));

        // Banner image and box state
        this.selectedRef = Config.bannerRefFor(id);
        if (selectedRef != null) {
            this.selectedTexture = BannerTextures.resolve(selectedRef);
            this.mode = Mode.IMAGE;
            syncAnimationFields();
        } else {
            this.mode = Mode.COLOR;
        }

        this.selectedBoxRef = Config.boxTextureRefFor(id);
        if (selectedBoxRef != null) {
            this.selectedBoxTexture = BoxTextures.resolve(selectedBoxRef);
            this.boxMode = Mode.IMAGE;
        } else {
            this.boxMode = Mode.COLOR;
        }
        this.boxDarken = Config.boxDarkenFor(id);
        this.boxOpacity = Config.boxOpacityFor(id);
        this.tintedBox = Config.tintedTextBoxFor(id);

        // Highlight state
        this.isMainTab = isMainTab;
        this.highlightOnly = highlightOnly || NativeRegistry.isHostWithoutOwnSection(id);
        if (highlightOnly) {
            this.target = EditTarget.HIGHLIGHT;
        }
        Integer highlightOverride = Config.highlightColorFor(id);
        this.hasHighlight = highlightOverride != null;
        this.highlightHsva = Hsva.fromArgb(highlightOverride != null ? highlightOverride : 0xFF4A90D9);
    }

    // Animation fields
    private void syncAnimationFields() {
        var animation = selectedTexture == null ? null : BannerAnimation.get(selectedTexture).orElse(null);
        bannerAnimated = animation != null && animation.cycles();
        bannerFrameTicks = bannerAnimated ? animation.frameTicks() : 2;
    }

    // Widgets
    @Override
    protected void init() {
        computeRegions();
        devTray = null;
        int doneY = areaBottom() - MenuLayout.ROW_H - 4;
        this.panelTop = areaTop() + MenuLayout.ROW_1;
        this.contrastH = 0;

        // Highlight-only layout
        if (highlightOnly) {
            initHighlightPanel();
            int helpW = MenuLayout.ROW_H;
            int pair = MenuLayout.split(contentW - helpW - MenuLayout.GAP, 2);
            ToolIconButton help = new ToolIconButton(contentX, doneY, helpW, ToolGlyph.HELP,
                    Component.translatable("creativeretabbed.colors.simulatedUneditable"), b -> {});
            help.setTooltip(Tooltip.create(
                    Component.translatable("creativeretabbed.colors.simulatedUneditable")));
            addRenderableWidget(help);
            addRenderableWidget(new GlassButton(contentX + helpW + MenuLayout.GAP, doneY, pair, MenuLayout.ROW_H,
                    Component.translatable("creativeretabbed.colors.cancel"), b -> onClose()));
            addRenderableWidget(new GlassButton(contentX + contentW - pair, doneY, pair, MenuLayout.ROW_H,
                    Component.translatable("creativeretabbed.colors.ok"), b -> confirm())
                    .style(GlassButton.Style.ACCENT));
            return;
        }

        // Editor layout
        boolean previewTop = Config.bannerEditorPreviewTop();
        this.previewY = previewTop ? areaTop() + MenuLayout.DESC_Y : areaBottom() - 52;
        this.panelTop = areaTop() + (previewTop
                ? MenuLayout.DESC_Y + BannerTextures.HEIGHT + 8
                : MenuLayout.DESC_Y);
        int buttonsY = doneY - MenuLayout.GAP;
        int contentBottom = previewTop ? buttonsY : Math.min(buttonsY, this.previewY - 8);
        computeLayoutScale(contentBottom - this.panelTop);

        switch (target) {
            case BANNER -> initBannerPanel();
            case BOX -> initBoxPanel();
            case TEXT -> initTextPanel();
            case HIGHLIGHT -> initHighlightPanel();
        }

        // Dev tools tray
        if (DevMode.showsTools()) {
            devTray = new DevTray("editor")
                    .add(Component.translatable("creativeretabbed.banner.screenshot"),
                            () -> captureScreenshot(false), this::hasBanner)
                    .add(Component.translatable("creativeretabbed.banner.screenshot.text"),
                            () -> captureScreenshot(true), this::hasBanner)
                    .add(Component.translatable("creativeretabbed.banner.screenshot.openFolder"),
                            BannerScreenshot::openFolder)
                    .add(Component.translatable("creativeretabbed.banner.style.copy"), this::copyStyle)
                    .add(Component.translatable("creativeretabbed.banner.style.paste"),
                            this::pasteStyle, () -> clipboard != null);
            devTray.layout(this.font, contentX + contentW, areaTop() + MenuLayout.TITLE_Y - 3);
        }

        // Bottom buttons
        int parts = isMainTab ? 3 : 2;
        int each = MenuLayout.split(contentW, parts);
        int slot = 0;
        if (isMainTab) {
            boolean editingHighlight = target == EditTarget.HIGHLIGHT;
            addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), doneY,
                    each, MenuLayout.ROW_H,
                    Component.translatable(editingHighlight
                            ? "creativeretabbed.colors.target.banner"
                            : "creativeretabbed.colors.target.highlight"),
                    b -> {
                        target = editingHighlight ? EditTarget.BANNER : EditTarget.HIGHLIGHT;
                        editingStop2 = false;
                        rebuildWidgets();
                    }));
        }
        addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), doneY,
                each, MenuLayout.ROW_H,
                Component.translatable("creativeretabbed.colors.cancel"), b -> onClose()));
        addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot), doneY,
                each, MenuLayout.ROW_H,
                Component.translatable("creativeretabbed.colors.ok"), b -> confirm())
                .style(GlassButton.Style.ACCENT));
    }

    // Panel builders
    private void initHighlightPanel() {
        int x = columnX();
        addRenderableWidget(new GlassToggle(x, panelTop,
                Component.translatable("creativeretabbed.colors.highlight.enabled"), hasHighlight,
                checked -> {
                    hasHighlight = checked;
                    rebuildWidgets();
                }));
        if (hasHighlight) {
            addColorControls(x, panelTop + 30, highlightHsva);
        }
    }

    // Layout helpers
    private void computeRegions() {
        contentW = embedded ? Math.max(120, embedW - EMBED_PAD * 2) : MenuLayout.panelWidth(this.width);
        contentX = embedded ? embedX + EMBED_PAD : MenuLayout.panelX(this.width);
        controlW = Math.max(120, Math.min(PICKER_MAX_W, contentW - PICKER_INSET * 2));
        galleryColumns = BannerGrid.columnsFor(contentW);
    }

    private int columnX() {
        return contentX + Math.max(0, (contentW - controlW) / 2);
    }

    private int previewX() {
        return contentX + Math.max(0, (contentW - BannerTextures.WIDTH) / 2);
    }

    private int listRegionW() {
        return contentW;
    }

    private void computeLayoutScale(int available) {
        float scale = available >= REFERENCE_CONTENT_HEIGHT
                ? 1.0f
                : Math.max(MIN_LAYOUT_SCALE, available / (float) REFERENCE_CONTENT_HEIGHT);
        rowGap = Math.max(2, Math.round(FULL_ROW_GAP * scale));
        squareHeight = Math.max(50, Math.round(FULL_SQUARE_H * scale));
        barHeight = Math.max(8, Math.round(FULL_BAR_H * scale));
    }

    // Row helpers
    private record GradientSwitch(boolean enabled, Runnable toggle) {}

    private int initTopRow(int y, Component toggleLabel, Runnable onToggle, Runnable onToggleBackward,
            GradientSwitch gradient, Runnable onReset) {
        int parts = 1 + (toggleLabel != null ? 1 : 0) + (gradient != null ? 1 : 0);
        int each = MenuLayout.split(contentW, parts);
        int slot = 0;
        if (toggleLabel != null) {
            addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), y,
                    each, ROW_H, toggleLabel, onToggle, onToggleBackward));
        }
        if (gradient != null) {
            addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), y,
                    each, ROW_H, gradientToggleLabel(gradient.enabled()),
                    () -> { gradient.toggle().run(); rebuildWidgets(); },
                    () -> { gradient.toggle().run(); rebuildWidgets(); }));
        }
        GlassButton reset = new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot), y, each, ROW_H,
                Component.translatable(parts == 1
                        ? "creativeretabbed.colors.reset"
                        : "creativeretabbed.colors.resetShort"), b -> onReset.run());
        if (parts > 1) {
            reset.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.colors.reset")));
        }
        addRenderableWidget(reset);
        return y + ROW_H + Math.max(rowGap, MenuLayout.GAP + CONTRAST_PAD);
    }

    // Banner panel
    private void initBannerPanel() {
        if (mode == Mode.COLOR) {
            int x = columnX();
            int contentY = initTopRow(panelTop, modeLabel(mode), this::toggleBannerMode, this::toggleBannerMode,
                    new GradientSwitch(bannerGradientEnabled, () -> bannerGradientEnabled = !bannerGradientEnabled),
                    this::resetBanner);
            addGradientControls(x, contentY, bannerGradientEnabled, bannerHsva, bannerHsva2,
                    new BannerGradientExtras(bannerDirection, d -> bannerDirection = d, bannerStyle, s -> bannerStyle = s));
        } else {
            // Image mode controls
            boolean isUpload = selectedRef != null && selectedRef.startsWith("file:");
            int parts = 4;
            int each = MenuLayout.split(contentW, parts);
            int slot = 0;
            addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                    each, ROW_H, modeLabel(mode), this::toggleBannerMode, this::toggleBannerMode));
            addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                    each, ROW_H, Component.translatable("creativeretabbed.banner.upload"), b -> upload()));
            GlassButton deleteButton = new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                    each, ROW_H, Component.translatable("creativeretabbed.banner.delete"),
                    b -> confirmDelete()).style(GlassButton.Style.DANGER);
            deleteButton.active = isUpload;
            if (!isUpload) {
                deleteButton.setTooltip(Tooltip.create(
                        Component.translatable("creativeretabbed.banner.delete.onlyUploads")));
            }
            addRenderableWidget(deleteButton);
            GlassButton resetBannerButton = new GlassButton(
                    MenuLayout.splitX(contentX, contentW, parts, slot), panelTop, each, ROW_H,
                    Component.translatable("creativeretabbed.colors.resetShort"), b -> resetBanner());
            resetBannerButton.setTooltip(Tooltip.create(
                    Component.translatable("creativeretabbed.colors.reset")));
            addRenderableWidget(resetBannerButton);

            // Animation and pool options
            boolean canAnimate = selectedTexture != null && BannerAnimation.isAnimatable(selectedTexture);
            List<String> pool = BannerEditor.poolFor(id);
            boolean hasPool = !pool.isEmpty();
            int optionsY = panelTop + ROW_H + MenuLayout.GAP;
            int optionX = contentX;

            GlassToggle animated = new GlassToggle(optionX, optionsY,
                    Component.translatable("creativeretabbed.banner.animated"), canAnimate && bannerAnimated,
                    checked -> {
                        bannerAnimated = checked;
                        rebuildWidgets();
                    });
            animated.active = canAnimate;
            if (!canAnimate) {
                animated.setTooltip(Tooltip.create(
                        Component.translatable("creativeretabbed.banner.animated.singleFrame")));
            }
            addRenderableWidget(animated);
            optionX += animated.getWidth() + MenuLayout.GAP * 2;
            if (canAnimate) {
                if (bannerAnimated) {
                    addRenderableWidget(new ChannelSlider(optionX, optionsY, 96, ROW_H,
                            Component.translatable("creativeretabbed.banner.speed"),
                            (bannerFrameTicks - 1) / 9.0,
                            v -> bannerFrameTicks = 1 + (int) Math.round(v * 9),
                            v -> (1 + (int) Math.round(v * 9)) + "t"));
                    optionX += 96 + MenuLayout.GAP * 2;
                }
            }
            if (hasPool) {
                GlassToggle showAll = new GlassToggle(optionX, optionsY,
                        Component.translatable("creativeretabbed.banner.showAll"), Config.showAllBanners(),
                        checked -> {
                            Config.setShowAllBanners(checked);
                            rebuildWidgets();
                        });
                if (showAll.getX() + showAll.getWidth() > contentX + contentW) {
                    showAll.setX(contentX + contentW - showAll.getWidth());
                }
                addRenderableWidget(showAll);
            }

            int listTop = optionsY + ROW_H + MenuLayout.GAP;
            int listBottom = Config.bannerEditorPreviewTop()
                    ? areaBottom() - MenuLayout.ROW_H - 4 - MenuLayout.GAP
                    : previewY - 8;
            double restoreScroll = galleryList != null ? galleryList.getScrollAmount() : 0;
            galleryList = new GalleryList(this.minecraft, listRegionW(), listBottom - listTop, listTop,
                    BannerTextures.HEIGHT + 6);
            galleryList.setX(contentX);
            boolean restrict = hasPool && !Config.showAllBanners()
                    && !(DevMode.isUnlocked() && Config.devAllBannerPools());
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
            galleryList.setRefs(drawable);
            addRenderableWidget(galleryList);
            galleryList.setScrollAmount(restoreScroll);
        }
    }

    // Mode toggles
    private void toggleBannerMode() {
        mode = (mode == Mode.COLOR) ? Mode.IMAGE : Mode.COLOR;
        rebuildWidgets();
    }

    private void toggleBoxMode() {
        boxMode = (boxMode == Mode.COLOR) ? Mode.IMAGE : Mode.COLOR;
        rebuildWidgets();
    }

    // Box panel
    private void initBoxPanel() {
        if (boxMode != Mode.COLOR) {
            initBoxImagePanel();
            return;
        }
        int x = columnX();
        int contentY = initTopRow(panelTop, modeLabel(boxMode), this::toggleBoxMode, this::toggleBoxMode, null,
                this::resetBox);

        int y = addColorControls(x, contentY, boxHsva);
        addTintedBoxCheckbox(x, y + 4);
        addRenderableWidget(new ChannelSlider(x + 96, y + 3, controlW - 96, 20,
                Component.translatable("creativeretabbed.colors.alpha"),
                boxHsva.a, v -> boxHsva.a = (float) v));
    }

    private void initBoxImagePanel() {
        boolean isUpload = selectedBoxRef != null && selectedBoxRef.startsWith("file:");
        int parts = isUpload ? 4 : 3;
        int each = MenuLayout.split(contentW, parts);
        int slot = 0;
        addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                each, ROW_H, modeLabel(boxMode), this::toggleBoxMode, this::toggleBoxMode));
        addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                each, ROW_H, Component.translatable("creativeretabbed.banner.upload"), b -> uploadBox()));
        if (isUpload) {
            addRenderableWidget(new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot++), panelTop,
                    each, ROW_H, Component.translatable("creativeretabbed.banner.delete"),
                    b -> confirmDeleteBox()).style(GlassButton.Style.DANGER));
        }
        GlassButton resetBoxButton = new GlassButton(MenuLayout.splitX(contentX, contentW, parts, slot), panelTop,
                each, ROW_H, Component.translatable("creativeretabbed.colors.resetShort"), b -> resetBox());
        resetBoxButton.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.colors.reset")));
        addRenderableWidget(resetBoxButton);

        int optionsY = panelTop + ROW_H + MenuLayout.GAP;
        addTintedBoxCheckbox(contentX, optionsY + 1);
        int checkboxW = 54;
        int sliderW = (contentW - checkboxW - MenuLayout.GAP) / 2;
        addRenderableWidget(new ChannelSlider(contentX + checkboxW, optionsY, sliderW, ROW_H,
                Component.translatable("creativeretabbed.colors.boxDarken"),
                boxDarken, v -> boxDarken = (float) v));
        addRenderableWidget(new ChannelSlider(contentX + contentW - sliderW, optionsY, sliderW, ROW_H,
                Component.translatable("creativeretabbed.colors.boxOpacity"),
                boxOpacity, v -> boxOpacity = (float) v));

        int listTop = optionsY + ROW_H + MenuLayout.GAP;
        int listBottom = Config.bannerEditorPreviewTop()
                ? areaBottom() - MenuLayout.ROW_H - 4 - MenuLayout.GAP
                : previewY - 8;
        double restoreScroll = boxGalleryList != null ? boxGalleryList.getScrollAmount() : 0;
        boxGalleryList = new BoxGalleryList(this.minecraft, listRegionW(), listBottom - listTop, listTop,
                BoxTextures.HEIGHT + 10);
        boxGalleryList.setX(contentX);
        List<String> boxRefs = new ArrayList<>(BoxTextures.gallery());
        boxRefs.removeAll(pendingBoxDeletes);
        boxGalleryList.setRefs(boxRefs);
        addRenderableWidget(boxGalleryList);
        boxGalleryList.setScrollAmount(restoreScroll);
    }

    private void addTintedBoxCheckbox(int x, int y) {
        addRenderableWidget(new GlassToggle(x, y,
                Component.translatable("creativeretabbed.colors.tintedBox"), tintedBox,
                checked -> tintedBox = checked));
    }

    // Text panel
    private void initTextPanel() {
        int x = columnX();
        // Target toggle row
        GradientSwitch gradient = switch (textEditTarget) {
            case PRIMARY -> new GradientSwitch(textGradientEnabled, () -> textGradientEnabled = !textGradientEnabled);
            case SECONDARY -> new GradientSwitch(text2GradientEnabled, () -> text2GradientEnabled = !text2GradientEnabled);
            case OUTLINE -> new GradientSwitch(outlineGradientEnabled, () -> outlineGradientEnabled = !outlineGradientEnabled);
            case SHADOW -> null;
        };
        int contentY = initTopRow(panelTop, textTargetLabel(), this::cycleTextTarget, this::cycleTextTargetBackward,
                gradient, this::resetActiveTextTarget);

        switch (textEditTarget) {
            case PRIMARY -> {
                int y = addGradientControls(x, contentY, textGradientEnabled, textHsva, textHsva2, null);
                addRenderableWidget(new ChannelSlider(x, y + 4, controlW, 20,
                        Component.translatable("creativeretabbed.colors.scrollCutoff"),
                        scrollCutoff, v -> scrollCutoff = (float) v));
            }
            case SECONDARY -> {
                int y = addGradientControls(x, contentY, text2GradientEnabled, text2Hsva, text2Hsva2, null);
                addRenderableWidget(new GlassToggle(x, y + 4,
                        Component.translatable("creativeretabbed.colors.twoTone"), twoTone,
                        checked -> twoTone = checked));
                addRenderableWidget(new ChannelSlider(x + 96, y + 3, controlW - 96, 20,
                        Component.translatable("creativeretabbed.colors.twoToneSplit"),
                        twoToneSplit, v -> twoToneSplit = (float) v));
            }
            case OUTLINE -> {
                int y = addGradientControls(x, contentY, outlineGradientEnabled, outlineHsva, outlineHsva2, null);
                addRenderableWidget(new GlassToggle(x, y + 4,
                        Component.translatable("creativeretabbed.colors.outline"), outlineEnabled,
                        checked -> outlineEnabled = checked));
            }
            case SHADOW -> {
                addRenderableWidget(new GlassToggle(x, contentY,
                        Component.translatable("creativeretabbed.colors.shadow"), shadowEnabled,
                        checked -> shadowEnabled = checked));
                addRenderableWidget(new GlassToggle(x, contentY + 24,
                        Component.translatable("creativeretabbed.colors.shadowUnlinked"), shadowUnlinked,
                        checked -> {
                            shadowUnlinked = checked;
                            rebuildWidgets();
                        }));
                if (shadowUnlinked) {
                    addColorControls(x, contentY + 50, shadowHsva);
                }
            }
        }
    }

    // Text target cycling
    private void cycleTextTarget() {
        textEditTarget = switch (textEditTarget) {
            case PRIMARY -> TextTarget.SECONDARY;
            case SECONDARY -> TextTarget.OUTLINE;
            case OUTLINE -> TextTarget.SHADOW;
            case SHADOW -> TextTarget.PRIMARY;
        };
        editingStop2 = false;
        rebuildWidgets();
    }

    private void cycleTextTargetBackward() {
        textEditTarget = switch (textEditTarget) {
            case PRIMARY -> TextTarget.SHADOW;
            case SECONDARY -> TextTarget.PRIMARY;
            case OUTLINE -> TextTarget.SECONDARY;
            case SHADOW -> TextTarget.OUTLINE;
        };
        editingStop2 = false;
        rebuildWidgets();
    }

    // Resetting
    private void resetActiveTextTarget() {
        switch (textEditTarget) {
            case PRIMARY -> {
                textLoaded = textLoaded.flattened();
                resetGradientTarget(Config.textColorBaseline(id), textHsva, textHsva2, v -> textGradientEnabled = v);
                scrollCutoff = Config.DEFAULT_SCROLL_CUTOFF.get().floatValue();
            }
            case SECONDARY -> {
                secondaryLoaded = secondaryLoaded.flattened();
                ColorSpec secondary = Config.textSecondaryColorBaseline(id);
                resetGradientTarget(secondary != null ? secondary : Config.defaultTextSecondarySpec(), text2Hsva,
                        text2Hsva2, v -> text2GradientEnabled = v);
                twoToneSplit = Config.twoToneSplitBaseline(id);
            }
            case OUTLINE -> {
                outlineLoaded = outlineLoaded.flattened();
                resetGradientTarget(Config.defaultTextOutlineSpec(), outlineHsva, outlineHsva2,
                        v -> outlineGradientEnabled = v);
            }
            case SHADOW -> {
                shadowEnabled = Config.titleTextShadowBaseline(id);
                Integer shadow = Config.textShadowColorBaseline(id);
                shadowUnlinked = shadow != null;
                resetHsva(shadowHsva, shadow != null ? shadow : Config.DEFAULT_TEXT_SHADOW_COLOR.get());
            }
        }
        editingStop2 = false;
        rebuildWidgets();
    }

    // Reset helpers
    private static void resetGradientTarget(ColorSpec def, Hsva stop1, Hsva stop2, Consumer<Boolean> setGradientEnabled) {
        resetHsva(stop1, def.color1());
        resetHsva(stop2, def.isGradient() ? def.color2() : def.color1());
        setGradientEnabled.accept(def.isGradient());
    }

    private static void resetHsva(Hsva target, int argb) {
        Hsva def = Hsva.fromArgb(argb);
        target.h = def.h;
        target.s = def.s;
        target.v = def.v;
    }

    // Label builders
    private Component textTargetLabel() {
        String key = switch (textEditTarget) {
            case PRIMARY -> "creativeretabbed.colors.text.primary";
            case SECONDARY -> "creativeretabbed.colors.text.secondary";
            case OUTLINE -> "creativeretabbed.colors.text.outline";
            case SHADOW -> "creativeretabbed.colors.text.shadow";
        };
        return Component.translatable("creativeretabbed.colors.text.editing").copy().append(": ").append(Component.translatable(key));
    }

    // Gradient controls
    private record BannerGradientExtras(ColorSpec.Direction direction, Consumer<ColorSpec.Direction> setDirection,
            ColorSpec.Style style, Consumer<ColorSpec.Style> setStyle) {}

    private int addGradientControls(int x, int y, boolean gradientEnabled,
            Hsva stop1, Hsva stop2, BannerGradientExtras extras) {
        if (!gradientEnabled) {
            return addColorControls(x, y, stop1);
        }

        int parts = extras != null ? 3 : 1;
        int each = MenuLayout.split(contentW, parts);
        int slot = 0;
        addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), y,
                each, ROW_H, stopLabel(),
                () -> { editingStop2 = !editingStop2; rebuildWidgets(); },
                () -> { editingStop2 = !editingStop2; rebuildWidgets(); }));
        if (extras != null) {
            ColorSpec.Direction direction = extras.direction();
            addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot++), y,
                    each, ROW_H, directionLabel(direction),
                    () -> { extras.setDirection().accept(nextDirection(direction)); rebuildWidgets(); },
                    () -> { extras.setDirection().accept(prevDirection(direction)); rebuildWidgets(); }));
            ColorSpec.Style style = extras.style();
            addRenderableWidget(new CycleActionButton(MenuLayout.splitX(contentX, contentW, parts, slot), y,
                    each, ROW_H, styleLabel(style),
                    () -> { extras.setStyle().accept(nextStyle(style)); rebuildWidgets(); },
                    () -> { extras.setStyle().accept(prevStyle(style)); rebuildWidgets(); }));
        }
        y += ROW_H + rowGap;

        return addColorControls(x, y, editingStop2 ? stop2 : stop1);
    }

    // Cycling values
    private static ColorSpec.Direction nextDirection(ColorSpec.Direction dir) {
        return switch (dir) {
            case VERTICAL -> ColorSpec.Direction.HORIZONTAL;
            case HORIZONTAL -> ColorSpec.Direction.DIAGONAL_UP;
            case DIAGONAL_UP -> ColorSpec.Direction.DIAGONAL_DOWN;
            case DIAGONAL_DOWN -> ColorSpec.Direction.VERTICAL;
        };
    }

    private static ColorSpec.Direction prevDirection(ColorSpec.Direction dir) {
        return switch (dir) {
            case VERTICAL -> ColorSpec.Direction.DIAGONAL_DOWN;
            case HORIZONTAL -> ColorSpec.Direction.VERTICAL;
            case DIAGONAL_UP -> ColorSpec.Direction.HORIZONTAL;
            case DIAGONAL_DOWN -> ColorSpec.Direction.DIAGONAL_UP;
        };
    }

    private static ColorSpec.Style nextStyle(ColorSpec.Style style) {
        return switch (style) {
            case SMOOTH -> ColorSpec.Style.DITHER_2X2;
            case DITHER_2X2 -> ColorSpec.Style.DITHER_4X4;
            case DITHER_4X4 -> ColorSpec.Style.DITHER_TRICOLOR;
            case DITHER_TRICOLOR -> ColorSpec.Style.DITHER_QUADCOLOR;
            case DITHER_QUADCOLOR -> ColorSpec.Style.SMOOTH;
        };
    }

    private static ColorSpec.Style prevStyle(ColorSpec.Style style) {
        return switch (style) {
            case SMOOTH -> ColorSpec.Style.DITHER_QUADCOLOR;
            case DITHER_2X2 -> ColorSpec.Style.SMOOTH;
            case DITHER_4X4 -> ColorSpec.Style.DITHER_2X2;
            case DITHER_TRICOLOR -> ColorSpec.Style.DITHER_4X4;
            case DITHER_QUADCOLOR -> ColorSpec.Style.DITHER_TRICOLOR;
        };
    }

    // Label builders
    private Component gradientToggleLabel(boolean enabled) {
        String key = enabled ? "creativeretabbed.colors.gradient.gradient" : "creativeretabbed.colors.gradient.solid";
        return Component.translatable("creativeretabbed.colors.gradient.mode").copy().append(": ").append(Component.translatable(key));
    }

    private Component stopLabel() {
        String key = editingStop2 ? "creativeretabbed.colors.gradient.stop2" : "creativeretabbed.colors.gradient.stop1";
        return Component.translatable("creativeretabbed.colors.gradient.editing").copy().append(": ").append(Component.translatable(key));
    }

    private Component directionLabel(ColorSpec.Direction dir) {
        String key = switch (dir) {
            case VERTICAL -> "creativeretabbed.colors.gradient.direction.vertical";
            case HORIZONTAL -> "creativeretabbed.colors.gradient.direction.horizontal";
            case DIAGONAL_UP -> "creativeretabbed.colors.gradient.direction.diagonalUp";
            case DIAGONAL_DOWN -> "creativeretabbed.colors.gradient.direction.diagonalDown";
        };
        return Component.translatable("creativeretabbed.colors.gradient.direction").copy().append(": ").append(Component.translatable(key));
    }

    private Component styleLabel(ColorSpec.Style style) {
        String key = switch (style) {
            case SMOOTH -> "creativeretabbed.colors.gradient.style.smooth";
            case DITHER_2X2 -> "creativeretabbed.colors.gradient.style.dither2x2";
            case DITHER_4X4 -> "creativeretabbed.colors.gradient.style.dither4x4";
            case DITHER_TRICOLOR -> "creativeretabbed.colors.gradient.style.dithertricolor";
            case DITHER_QUADCOLOR -> "creativeretabbed.colors.gradient.style.ditherquadcolor";
        };
        return Component.translatable("creativeretabbed.colors.gradient.style").copy().append(": ").append(Component.translatable(key));
    }

    // Color controls
    private int addColorControls(int x, int y, Hsva target) {
        int width = controlW;

        int barY = y + squareHeight + rowGap;
        int hexY = barY + barHeight + rowGap;
        contrastY = y;
        contrastH = hexY + 20 - y;

        EditBox hexBox = new EditBox(this.font, x, hexY, width - 50, 20, Component.empty());
        hexBox.setMaxLength(7);
        hexBox.setValue(hex6(target));

        boolean[] refreshing = {false};
        hexBox.setResponder(text -> {
            if (!refreshing[0]) {
                applyHex(text, target, null);
            }
        });
        Runnable refreshHexText = () -> {
            refreshing[0] = true;
            hexBox.setValue(hex6(target));
            refreshing[0] = false;
        };

        IntSupplier cellSize = Config::gradientCellSize;
        addRenderableWidget(new SvSquare(x, y, width, squareHeight, target, refreshHexText, cellSize, svSquareTexture));
        addRenderableWidget(new HueBar(x, barY, width, barHeight, target, refreshHexText, cellSize, hueBarTexture));
        addRenderableWidget(hexBox);
        addRenderableWidget(new GlassButton(x + width - 44, hexY, 44, 20,
                Component.translatable("creativeretabbed.colors.copy"),
                b -> this.minecraft.keyboardHandler.setClipboard(hexBox.getValue())));

        return hexY + 20;
    }

    // Hex input
    private static String hex6(Hsva hsva) {
        return String.format(Locale.ROOT, "#%06X", ColorUtil.hsvToRgb(hsva.h, hsva.s, hsva.v));
    }

    private static void applyHex(String raw, Hsva target, Runnable afterChange) {
        String s = raw.startsWith("#") ? raw.substring(1) : raw;
        Integer argb = s.length() == 6 ? ColorUtil.parseHex(s) : null;
        if (argb == null) {
            return;
        }
        float[] hsv = ColorUtil.rgbToHsv(argb);
        target.h = hsv[0];
        target.s = hsv[1];
        target.v = hsv[2];
        if (afterChange != null) {
            afterChange.run();
        }
    }

    // Reset
    private void resetBanner() {
        bannerLoaded = bannerLoaded.flattened();
        ColorSpec def = Config.bannerColorBaseline(id);
        Hsva stop1 = Hsva.fromArgb(def.color1());
        bannerHsva.h = stop1.h;
        bannerHsva.s = stop1.s;
        bannerHsva.v = stop1.v;
        bannerHsva.a = stop1.a;
        resetHsva(bannerHsva2, def.isGradient() ? def.color2() : def.color1());
        bannerGradientEnabled = def.isGradient();
        bannerDirection = def.directionOrNewDefault();
        bannerStyle = def.styleOrNewDefault();
        editingStop2 = false;
        String baselineRef = Config.bannerRefBaseline(id);
        ResourceLocation baselineTexture = baselineRef == null ? null : BannerTextures.resolve(baselineRef);
        mode = baselineTexture != null ? Mode.IMAGE : Mode.COLOR;
        selectedRef = baselineTexture != null ? baselineRef : null;
        selectedTexture = baselineTexture;
        syncAnimationFields();
        rebuildWidgets();
    }

    private void resetBox() {
        Hsva def = Hsva.fromArgb(Config.boxColorBaseline(id));
        boxHsva.h = def.h;
        boxHsva.s = def.s;
        boxHsva.v = def.v;
        boxHsva.a = def.a;
        boxMode = Mode.COLOR;
        selectedBoxRef = null;
        selectedBoxTexture = null;
        boxDarken = Config.boxDarkenBaseline(id);
        boxOpacity = Config.boxOpacityBaseline(id);
        tintedBox = Config.tintedTextBoxBaseline(id);
        rebuildWidgets();
    }

    // Mode labels
    private Component modeLabel(Mode m) {
        String key = m == Mode.COLOR
                ? "creativeretabbed.banner.mode.color"
                : "creativeretabbed.banner.mode.image";
        return Component.translatable("creativeretabbed.banner.mode").copy().append(": ").append(Component.translatable(key));
    }

    // Uploads, deletes and title
    private void uploadBox() {
        Optional<Path> chosen = BoxTextures.chooseFile();
        if (chosen.isEmpty()) {
            return;
        }
        try {
            String ref = importedImages.importBox(chosen.get());
            this.selectedBoxRef = ref;
            this.selectedBoxTexture = BoxTextures.resolve(ref);
            rebuildWidgets();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to import box texture image", e);
        }
    }

    private void confirmDeleteBox() {
        String ref = this.selectedBoxRef;
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                pendingBoxDeletes.add(ref);
                this.selectedBoxRef = null;
                this.selectedBoxTexture = null;
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.box.delete.title"),
                Component.translatable("creativeretabbed.box.delete.message", ref)));
    }

    private Component currentTitle() {
        String key = switch (target) {
            case BANNER -> "creativeretabbed.colors.target.banner";
            case BOX -> "creativeretabbed.colors.target.box";
            case TEXT -> "creativeretabbed.colors.target.text";
            case HIGHLIGHT -> "creativeretabbed.colors.target.highlight";
        };
        return this.title.copy().append(": ").append(Component.translatable(key));
    }

    private void upload() {
        Optional<Path> chosen = BannerTextures.chooseFile();
        if (chosen.isEmpty()) {
            return;
        }
        try {
            String ref = importedImages.importBanner(chosen.get());
            this.selectedRef = ref;
            this.selectedTexture = BannerTextures.resolve(ref);
            syncAnimationFields();
            rebuildWidgets();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to import banner image", e);
        }
    }

    private void confirmDelete() {
        String ref = this.selectedRef;
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                pendingBannerDeletes.add(ref);
                this.selectedRef = null;
                this.selectedTexture = null;
                syncAnimationFields();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.banner.delete.title"),
                Component.translatable("creativeretabbed.banner.delete.message", ref)));
    }

    // Spec building
    private static ColorSpec buildSpec(Hsva stop1, boolean gradientEnabled, Hsva stop2, ColorSpec.Direction direction,
            ColorSpec.Style style) {
        if (!gradientEnabled) {
            return ColorSpec.solid(stop1.toArgb());
        }
        return new ColorSpec(stop1.toArgb(), stop2.toArgb(), direction, style);
    }

    // Saving and applying
    private void confirm() {
        Config.batch(() -> {
            writeSettings();
            importedImages.saveBannerPool(id, pendingBannerDeletes);
        });
        importedImages.keep();
        deletePending();
        onClose();
    }

    private void deletePending() {
        for (String ref : pendingBannerDeletes) {
            ResourceLocation texture = BannerTextures.resolve(ref);
            BannerTextures.deleteFile(ref);
            if (texture != null) {
                Config.clearAnimatedBanner(texture);
                BannerAnimation.invalidate(texture);
            }
            Config.removeExtraPoolEntriesForRef(ref);
        }
        for (String ref : pendingBoxDeletes) {
            BoxTextures.deleteFile(ref);
        }
        pendingBannerDeletes.clear();
        pendingBoxDeletes.clear();
    }

    private void writeSettings() {
        if (highlightOnly) {
            if (hasHighlight) {
                Config.setHighlightColor(id, highlightHsva.toArgb());
            } else {
                Config.clearHighlightColor(id);
            }
            return;
        }

        // Banner
        if (mode == Mode.COLOR) {
            ColorSpec bannerSpec = bannerLoaded.keep(
                    buildSpec(bannerHsva, bannerGradientEnabled, bannerHsva2, bannerDirection, bannerStyle));
            Config.clearSectionBanner(id);
            if (OverrideDiff.sameSpec(bannerSpec, Config.bannerColorBaseline(id))) {
                Config.clearSectionColor(id);
            } else {
                Config.setSectionColor(id, bannerSpec);
            }
            LiveColors.apply(id, bannerSpec);
        } else if (selectedRef == null) {
            Config.clearSectionBanner(id);
        } else if (selectedTexture != null) {
            if (selectedRef.equals(Config.bannerRefBaseline(id))) {
                Config.revealBannerBaseline(id);
            } else {
                Config.setSectionBanner(id, selectedRef);
            }
            LiveColors.applyTexture(id, selectedTexture);
            if (BannerAnimation.isAnimatable(selectedTexture)) {
                var current = BannerAnimation.get(selectedTexture).orElseThrow();
                if (current.cycles() != bannerAnimated || (bannerAnimated && current.frameTicks() != bannerFrameTicks)) {
                    Config.setAnimatedBanner(selectedTexture, bannerAnimated ? bannerFrameTicks : 0);
                    BannerAnimation.invalidate(selectedTexture);
                }
            }
        }

        // Text
        ColorSpec textSpec = textLoaded.keep(buildSpec(textHsva, textGradientEnabled, textHsva2,
                ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
        if (OverrideDiff.sameSpec(textSpec, Config.textColorBaseline(id))) {
            Config.clearTextColor(id);
        } else {
            Config.setTextColor(id, textSpec);
        }
        LiveColors.applyTextColor(id, textSpec);
        Config.setScrollCutoff(id, scrollCutoff);

        // Box
        if (boxMode == Mode.COLOR) {
            Config.clearSectionBoxTexture(id);
            if (boxHsva.toArgb() == Config.boxColorBaseline(id)) {
                Config.clearBoxColor(id);
            } else {
                Config.setBoxColor(id, boxHsva.toArgb());
            }
        } else if (selectedBoxRef == null) {
            Config.clearSectionBoxTexture(id);
        } else if (selectedBoxTexture != null) {
            Config.setSectionBoxTexture(id, selectedBoxRef);
        }
        if (tintedBox != Config.tintedTextBoxBaseline(id)) {
            Config.setTintedTextBoxFor(id, tintedBox);
        } else {
            Config.clearTintedTextBoxFor(id);
        }
        if (OverrideDiff.sameFloat(boxDarken, Config.boxDarkenBaseline(id))) {
            Config.clearBoxDarken(id);
        } else {
            Config.setBoxDarken(id, boxDarken);
        }
        if (OverrideDiff.sameFloat(boxOpacity, Config.boxOpacityBaseline(id))) {
            Config.clearBoxOpacity(id);
        } else {
            Config.setBoxOpacity(id, boxOpacity);
        }

        // Two-tone and outline
        if (twoTone) {
            ColorSpec secondarySpec = secondaryLoaded.keep(buildSpec(text2Hsva, text2GradientEnabled, text2Hsva2,
                    ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
            if (OverrideDiff.sameSpec(secondarySpec, Config.textSecondaryColorBaseline(id))) {
                Config.clearTextSecondaryColor(id);
            } else {
                Config.setTextSecondaryColor(id, secondarySpec);
            }
            if (OverrideDiff.sameFloat(twoToneSplit, Config.twoToneSplitBaseline(id))) {
                Config.clearTwoToneSplit(id);
            } else {
                Config.setTwoToneSplit(id, twoToneSplit);
            }
        } else {
            Config.hideTextSecondaryColor(id);
            Config.clearTwoToneSplit(id);
        }

        if (outlineEnabled) {
            ColorSpec outlineSpec = outlineLoaded.keep(buildSpec(outlineHsva, outlineGradientEnabled,
                    outlineHsva2, ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
            Config.setTextOutlineColor(id, outlineSpec);
        } else {
            Config.clearTextOutlineColor(id);
        }
        // Shadow and highlight
        if (shadowEnabled == Config.titleTextShadowBaseline(id)) {
            Config.clearTitleTextShadow(id);
        } else {
            Config.setTitleTextShadow(id, shadowEnabled);
        }
        Integer shadowBaseline = Config.textShadowColorBaseline(id);
        if (shadowUnlinked && (shadowBaseline == null || shadowHsva.toArgb() != shadowBaseline)) {
            Config.setTextShadowColor(id, shadowHsva.toArgb());
        } else if (!shadowUnlinked) {
            Config.useAutoTextShadow(id);
        } else {
            Config.clearTextShadowColor(id);
        }

        if (isMainTab) {
            if (hasHighlight) {
                Config.setHighlightColor(id, highlightHsva.toArgb());
            } else {
                Config.clearHighlightColor(id);
            }
        }
    }

    // Input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (devTray != null && devTray.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (!highlightOnly && button == 0) {
            EditTarget hit = hitTest((int) mouseX, (int) mouseY);
            if (hit != null && !Config.editorHintSeen()) {

                Config.setEditorHintSeen(true);
            }
            if (hit != null && hit != target) {
                target = hit;
                editingStop2 = false;
                rebuildWidgets();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (devTray != null && devTray.covers(mouseX, mouseY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private SectionBanner.TitlePosition titlePosition() {
        return SectionBanner.titlePosition(mode == Mode.IMAGE ? selectedTexture : null);
    }

    // Hit testing
    private EditTarget hitTest(int mx, int my) {
        int bx = previewX();
        int by = previewY;
        boolean hasBanner = mode == Mode.COLOR || selectedTexture != null;
        if (hasBanner) {
            var position = titlePosition();
            int textX = bx + position.x();
            int textY = by + position.y();
            int w = Math.min(font.width(sectionName), position.width(scrollCutoff));
            if (within(mx, my, textX, textY, textX + w, textY + 9)) {
                return EditTarget.TEXT;
            }
            if (within(mx, my, textX - 4, textY - 3, textX + w + 3, textY + 9 + 2)) {
                return EditTarget.BOX;
            }
        }
        if (within(mx, my, bx, by, bx + BannerTextures.WIDTH, by + CrtSection.CONTENT_H)) {
            return EditTarget.BANNER;
        }
        return null;
    }

    private static boolean within(int x, int y, int x1, int y1, int x2, int y2) {
        return x >= x1 && x < x2 && y >= y1 && y < y2;
    }

    // Helpers
    private static String displayFilename(String ref) {
        if (ref.startsWith("file:") || ref.startsWith("remote:")) {
            return ref.substring(ref.indexOf(':') + 1);
        }
        int slash = ref.lastIndexOf('/');
        return slash >= 0 ? ref.substring(slash + 1) : ref;
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int realMouseX, int realMouseY, float partialTick) {
        boolean overTray = devTray != null && devTray.covers(realMouseX, realMouseY);
        int mouseX = overTray ? -1 : realMouseX;
        int mouseY = overTray ? -1 : realMouseY;
        hoverBannerTooltip = null;
        super.render(g, mouseX, mouseY, partialTick);
        renderBody(g, mouseX, mouseY);
        if (devTray != null) {
            devTray.render(g, this.font, realMouseX, realMouseY);
        }
    }

    // Body rendering
    private void renderBody(GuiGraphics g, int mouseX, int mouseY) {
        Component titleLine = currentTitle();
        g.drawString(this.font, titleLine, areaCenterX() - this.font.width(titleLine) / 2,
                areaTop() + MenuLayout.TITLE_Y, GlassSkin.titleTextColor(), GlassSkin.shadow());

        if (hoverBannerTooltip != null) {
            g.renderTooltip(this.font, hoverBannerTooltip, mouseX, mouseY);
        }

        if (highlightOnly) {
            return;
        }

        int bx = previewX();
        int by = previewY;
        g.fill(bx - 2, by - 2, bx + BannerTextures.WIDTH + 2, by + CrtSection.CONTENT_H + 2, 0xD0202020);

        boolean hasBanner = hasBanner();
        drawBannerContent(g, bx, by, mouseX, mouseY, false);

        // Outline the editable parts
        EditTarget hovered = hitTest(mouseX, mouseY);

        boolean pulsing = !Config.editorHintSeen();

        if (hasBanner) {
            var position = titlePosition();
            int textX = bx + position.x();
            int textY = by + position.y();
            int w = Math.min(font.width(sectionName), position.width(scrollCutoff));
            if (pulsing) {
                outline(g, textX - 4, textY - 3, textX + w + 3, textY + 9 + 2, pulseColor(0.12f));
                outline(g, textX, textY, textX + w, textY + 9, pulseColor(0.24f));
            }
            if (hovered == EditTarget.TEXT) {
                outline(g, textX, textY, textX + w, textY + 9);
            } else if (hovered == EditTarget.BOX) {
                outline(g, textX - 4, textY - 3, textX + w + 3, textY + 9 + 2);
            }
        }
        if (pulsing) {
            outline(g, bx - 2, by - 2, bx + BannerTextures.WIDTH + 2, by + CrtSection.CONTENT_H + 2, pulseColor(0f));
        }
        if (hovered == EditTarget.BANNER) {
            outline(g, bx - 2, by - 2, bx + BannerTextures.WIDTH + 2, by + CrtSection.CONTENT_H + 2);
        }
    }

    // Pulse
    private static final long PULSE_MS = 1700;

    private static int pulseColor(float phaseOffset) {
        float phase = (System.currentTimeMillis() % PULSE_MS) / (float) PULSE_MS + phaseOffset;
        float wave = (Mth.sin(phase * Mth.TWO_PI) + 1f) / 2f;
        int a = 0x30 + Math.round((0xB0 - 0x30) * wave);
        return (a << 24) | 0x00FFFFFF;
    }

    // Background
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!embedded) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
        if (contrastH <= 0) {
            return;
        }
        GlassSkin.panel(g, contentX, contrastY - CONTRAST_PAD, contentW, contrastH + CONTRAST_PAD * 2);
    }

    // Drawing helpers
    private static void outline(GuiGraphics g, int x1, int y1, int x2, int y2) {
        outline(g, x1, y1, x2, y2, 0xFFFFFFFF);
    }

    private static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
        g.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
    }

    private static void drawMarker(GuiGraphics g, int cx, int cy) {
        outline(g, cx - 5, cy - 5, cx + 5, cy + 5, 0xFF000000);
        outline(g, cx - 4, cy - 4, cx + 4, cy + 4, 0xFFFFFFFF);
    }

    // Closing
    @Override
    public void onClose() {
        importedImages.discard();
        svSquareTexture.release();
        hueBarTexture.release();
        if (embedded) {
            onEmbeddedDone.run();
            return;
        }
        ScreenNav.back();
    }

    // Banner check and screenshots
    private boolean hasBanner() {
        return mode == Mode.COLOR || selectedTexture != null;
    }

    public void quickScreenshot(boolean textOnly) {
        if (hasBanner()) {
            captureScreenshot(textOnly);
        }
    }

    private void captureScreenshot(boolean textOnly) {
        String label = sectionName.getString();
        if (textOnly) {
            var position = titlePosition();
            int textX = position.x();
            int textY = position.y();
            int w = font.width(SectionBanner.clampedTitle(font, sectionName, position.width(scrollCutoff)));
            BannerScreenshot.captureText(BannerTextures.WIDTH, CrtSection.CONTENT_H, label,
                    new BannerScreenshot.Crop(textX - 4, textY - 3, textX + w + 3, textY + 9 + 2),
                    g -> drawBannerContent(g, 0, 0, -1, -1, true));
        } else {
            BannerScreenshot.capture(BannerTextures.WIDTH, CrtSection.CONTENT_H, label,
                    g -> drawBannerContent(g, 0, 0, -1, -1, true));
        }
    }

    // Banner content
    private void drawBannerContent(GuiGraphics g, int bx, int by, int mouseX, int mouseY, boolean staticFrame) {
        int renderHeight = CrtSection.CONTENT_H;
        if (mode == Mode.COLOR) {
            ColorSpec bannerSpec = bannerLoaded.keep(
                    buildSpec(bannerHsva, bannerGradientEnabled, bannerHsva2, bannerDirection, bannerStyle));
            BannerFill.draw(g, bx, by, bx + BannerTextures.WIDTH, by + renderHeight, bannerSpec);
        } else if (selectedTexture != null) {
            float v = 0.0F;
            int texHeight = BannerTextures.HEIGHT;
            var anim = BannerAnimation.preview(selectedTexture, bannerAnimated, bannerFrameTicks);
            if (anim.isPresent()) {
                boolean hovered = !staticFrame
                        && BannerAnimation.isHovering(bx, by, BannerTextures.WIDTH, CrtSection.CONTENT_H, mouseX, mouseY);
                int frame = staticFrame ? 0 : BannerAnimation.currentFrame(selectedTexture, anim.get(), hovered);
                v = frame * BannerTextures.HEIGHT;
                texHeight = anim.get().frameCount() * BannerTextures.HEIGHT;
            }

            g.blit(selectedTexture, bx, by, BannerTextures.WIDTH, renderHeight, 0.0F, v,
                    BannerTextures.WIDTH, renderHeight, BannerTextures.WIDTH, texHeight);
        } else {
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.banner.none"),
                    bx + BannerTextures.WIDTH / 2, by + (renderHeight - 8) / 2, 0xFF888888);
        }

        // Section name overlay
        if (hasBanner()) {
            var position = titlePosition();
            int textX = bx + position.x();
            int textY = by + position.y();
            int viewAvailable = position.width(scrollCutoff);
            int viewMaxX = textX + viewAvailable;
            Component shown = staticFrame ? SectionBanner.clampedTitle(font, sectionName, viewAvailable) : sectionName;
            if (tintedBox) {
                int w = Math.min(font.width(shown), viewAvailable);
                ResourceLocation boxTex = boxMode == Mode.IMAGE ? selectedBoxTexture : null;
                BoxTextures.draw(g, boxTex, textX - 4, textY - 3, textX + w + 3, textY + 9 + 2, boxHsva.toArgb(),
                        boxDarken, boxOpacity);
            }
            boolean vanillaShadow = shadowEnabled && !shadowUnlinked;
            int manualShadowArgb = shadowEnabled && shadowUnlinked ? shadowHsva.toArgb() : 0;
            ColorSpec textSpec = textLoaded.keep(buildSpec(textHsva, textGradientEnabled, textHsva2,
                    ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH));
            ColorSpec secondarySpec = twoTone
                    ? secondaryLoaded.keep(buildSpec(text2Hsva, text2GradientEnabled, text2Hsva2,
                            ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH))
                    : null;
            ColorSpec outlineSpec = outlineEnabled
                    ? outlineLoaded.keep(buildSpec(outlineHsva, outlineGradientEnabled, outlineHsva2,
                            ColorSpec.Direction.HORIZONTAL, ColorSpec.Style.SMOOTH))
                    : null;
            int[] offset = Config.textShadowOffset(id);
            ColorSpec manual = (manualShadowArgb >>> 24) == 0 ? null : ColorSpec.solid(manualShadowArgb);
            TwoToneText.draw(g, font, shown, textX, textY, viewMaxX, new TwoToneText.Look(textSpec,
                    secondarySpec, twoToneSplit, vanillaShadow, manual, offset[0], offset[1], outlineSpec,
                    Config.textOutlineSquare(id)));

            if (!staticFrame && target == EditTarget.TEXT && textEditTarget == TextTarget.PRIMARY) {
                g.fill(viewMaxX, by, viewMaxX + 1, by + renderHeight, 0xFFFFFF55);
            }
        }
    }

    // Color holder
    private static final class Hsva {
        float h;
        float s;
        float v;
        float a = 1f;

        int toArgb() {
            return (Math.round(a * 255) << 24) | ColorUtil.hsvToRgb(h, s, v);
        }

        static Hsva fromArgb(int argb) {
            Hsva hsva = new Hsva();
            hsva.set(argb);
            return hsva;
        }

        void set(int argb) {
            float[] hsv = ColorUtil.rgbToHsv(argb);
            h = hsv[0];
            s = hsv[1];
            v = hsv[2];
            a = ((argb >>> 24) & 0xFF) / 255f;
        }
    }

    // Style clipboard
    private record StyleClip(
            Mode mode, int banner, int banner2, boolean bannerGradient, ColorSpec.Direction bannerDirection,
            ColorSpec.Style bannerStyle, String bannerRef, boolean bannerAnimated, int bannerFrameTicks,
            Mode boxMode, int box, String boxRef, float boxDarken, float boxOpacity, boolean tintedBox,
            int text, int text2, boolean textGradient,
            boolean twoTone, int secondary, int secondary2, boolean secondaryGradient, float twoToneSplit,
            boolean outlineEnabled, int outline, int outline2, boolean outlineGradient,
            boolean shadowEnabled, boolean shadowUnlinked, int shadow) {}

    private static StyleClip clipboard;

    // Public style API
    public static boolean hasCopiedStyle() {
        return LayerDraft.hasClip();
    }

    public static boolean styleEditable(ResourceLocation id) {
        return !NativeRegistry.isHostWithoutOwnSection(id);
    }

    public static void copyStyleFrom(ResourceLocation id) {
        LayerDraft.copyFrom(id);
        Feedback.info(Component.translatable("creativeretabbed.banner.style.copied"));
    }

    public static void pasteStyleOnto(ResourceLocation id) {
        if (!LayerDraft.hasClip() || !styleEditable(id)) {
            return;
        }
        Config.batch(() -> LayerDraft.pasteOnto(id));
        Feedback.applied(Component.translatable("creativeretabbed.banner.style.pasted"));
    }

    // Style copy and paste
    private void copyStyle() {
        captureStyle();
        Feedback.info(Component.translatable("creativeretabbed.banner.style.copied"));
        rebuildWidgets();
    }

    private void captureStyle() {
        clipboard = new StyleClip(
                mode, bannerHsva.toArgb(), bannerHsva2.toArgb(), bannerGradientEnabled, bannerDirection,
                bannerStyle, selectedRef, bannerAnimated, bannerFrameTicks,
                boxMode, boxHsva.toArgb(), selectedBoxRef, boxDarken, boxOpacity, tintedBox,
                textHsva.toArgb(), textHsva2.toArgb(), textGradientEnabled,
                twoTone, text2Hsva.toArgb(), text2Hsva2.toArgb(), text2GradientEnabled, twoToneSplit,
                outlineEnabled, outlineHsva.toArgb(), outlineHsva2.toArgb(), outlineGradientEnabled,
                shadowEnabled, shadowUnlinked, shadowHsva.toArgb());
    }

    private void pasteStyle() {
        StyleClip c = clipboard;
        if (c == null) {
            return;
        }
        applyClip(c);
        editingStop2 = false;
        Feedback.applied(Component.translatable("creativeretabbed.banner.style.pasted"));
        rebuildWidgets();
    }

    private void applyClip(StyleClip c) {
        // Restore banner fields
        bannerHsva.set(c.banner());
        bannerHsva2.set(c.banner2());
        bannerGradientEnabled = c.bannerGradient();
        bannerDirection = c.bannerDirection();
        bannerStyle = c.bannerStyle();
        ResourceLocation texture = c.bannerRef() != null && !pendingBannerDeletes.contains(c.bannerRef())
                ? BannerTextures.resolve(c.bannerRef()) : null;
        if (c.mode() == Mode.IMAGE && texture != null) {
            mode = Mode.IMAGE;
            selectedRef = c.bannerRef();
            selectedTexture = texture;
            bannerAnimated = c.bannerAnimated() && BannerAnimation.isAnimatable(texture);
            bannerFrameTicks = c.bannerFrameTicks();
        } else {
            mode = Mode.COLOR;
            selectedRef = null;
            selectedTexture = null;
            syncAnimationFields();
        }

        // Restore box fields
        boxHsva.set(c.box());
        ResourceLocation boxTexture = c.boxRef() != null && !pendingBoxDeletes.contains(c.boxRef())
                ? BoxTextures.resolve(c.boxRef()) : null;
        if (c.boxMode() == Mode.IMAGE && boxTexture != null) {
            boxMode = Mode.IMAGE;
            selectedBoxRef = c.boxRef();
            selectedBoxTexture = boxTexture;
        } else {
            boxMode = Mode.COLOR;
            selectedBoxRef = null;
            selectedBoxTexture = null;
        }
        boxDarken = c.boxDarken();
        boxOpacity = c.boxOpacity();
        tintedBox = c.tintedBox();

        // Restore text fields
        textHsva.set(c.text());
        textHsva2.set(c.text2());
        textGradientEnabled = c.textGradient();
        twoTone = c.twoTone();
        text2Hsva.set(c.secondary());
        text2Hsva2.set(c.secondary2());
        text2GradientEnabled = c.secondaryGradient();
        twoToneSplit = c.twoToneSplit();
        outlineEnabled = c.outlineEnabled();
        outlineHsva.set(c.outline());
        outlineHsva2.set(c.outline2());
        outlineGradientEnabled = c.outlineGradient();
        shadowEnabled = c.shadowEnabled();
        shadowUnlinked = c.shadowUnlinked();
        shadowHsva.set(c.shadow());
    }

    // Slider widget
    private static class ChannelSlider extends AbstractSliderButton {
        private final Component label;
        private final DoubleConsumer onChange;
        private final DoubleFunction<String> formatter;

        ChannelSlider(int x, int y, int w, int h, Component label, double initial, DoubleConsumer onChange) {
            this(x, y, w, h, label, initial, onChange, null);
        }

        ChannelSlider(int x, int y, int w, int h, Component label, double initial, DoubleConsumer onChange,
                DoubleFunction<String> formatter) {
            super(x, y, w, h, Component.empty(), initial);
            this.label = label;
            this.onChange = onChange;
            this.formatter = formatter;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            String suffix = formatter != null ? formatter.apply(this.value) : Math.round(this.value * 100) + "%";
            setMessage(label.copy().append(": " + suffix));
        }

        @Override
        protected void applyValue() {
            onChange.accept(this.value);
        }
    }

    // Cell color source
    @FunctionalInterface
    private interface CellColor {
        int argb(float fracX, float fracY);
    }

    // Cached gradient texture
    private static final class GradientTexture {
        private final ResourceLocation id;
        private DynamicTexture texture;
        private float keyA = Float.NaN;
        private int keyCell = -1;

        GradientTexture(String name) {
            this.id = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "gradient_cache/" + name);
        }

        ResourceLocation ensure(int w, int h, float keyA, int cellSize, CellColor colorAt) {
            boolean sizeMatches = texture != null
                    && texture.getPixels() != null
                    && texture.getPixels().getWidth() == w
                    && texture.getPixels().getHeight() == h;
            if (sizeMatches && this.keyA == keyA && this.keyCell == cellSize) {
                return id;
            }
            NativeImage image = sizeMatches ? texture.getPixels() : new NativeImage(w, h, false);
            for (int cy = 0; cy < h; cy += cellSize) {
                int ch = Math.min(cellSize, h - cy);
                float fracY = (cy + ch / 2f) / h;
                for (int cx = 0; cx < w; cx += cellSize) {
                    int cw = Math.min(cellSize, w - cx);
                    float fracX = (cx + cw / 2f) / w;
                    int abgr = FastColor.ABGR32.fromArgb32(0xFF000000 | colorAt.argb(fracX, fracY));
                    for (int py = cy; py < cy + ch; py++) {
                        for (int px = cx; px < cx + cw; px++) {
                            image.setPixelRGBA(px, py, abgr);
                        }
                    }
                }
            }
            if (!sizeMatches) {
                if (texture != null) {
                    Minecraft.getInstance().getTextureManager().release(id);
                    texture.close();
                }
                texture = new DynamicTexture(image);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            } else {
                texture.upload();
            }
            this.keyA = keyA;
            this.keyCell = cellSize;
            return id;
        }

        void release() {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
                keyA = Float.NaN;
                keyCell = -1;
            }
        }
    }

    // Saturation and value square
    private static class SvSquare extends AbstractWidget {
        private final Hsva target;
        private final Runnable afterChange;
        private final IntSupplier cellSize;
        private final GradientTexture gradient;

        SvSquare(int x, int y, int w, int h, Hsva target, Runnable afterChange, IntSupplier cellSize, GradientTexture gradient) {
            super(x, y, w, h, Component.empty());
            this.target = target;
            this.afterChange = afterChange;
            this.cellSize = cellSize;
            this.gradient = gradient;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            update(mouseX, mouseY);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            update(mouseX, mouseY);
        }

        private void update(double mouseX, double mouseY) {
            target.s = Mth.clamp((float) ((mouseX - getX()) / getWidth()), 0f, 1f);
            target.v = Mth.clamp((float) (1 - (mouseY - getY()) / getHeight()), 0f, 1f);
            afterChange.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x0 = getX();
            int y0 = getY();
            int w = getWidth();
            int h = getHeight();
            ResourceLocation tex = gradient.ensure(w, h, target.h, cellSize.getAsInt(),
                    (fracX, fracY) -> ColorUtil.hsvToRgb(target.h, fracX, 1f - fracY));
            g.blit(tex, x0, y0, 0.0F, 0.0F, w, h, w, h);

            int mx = x0 + Math.round(target.s * w);
            int my = y0 + Math.round((1 - target.v) * h);
            drawMarker(g, mx, my);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}
    }

    // Hue bar
    private static class HueBar extends ChannelSlider {
        private final Hsva target;
        private final IntSupplier cellSize;
        private final GradientTexture gradient;

        HueBar(int x, int y, int w, int h, Hsva target, Runnable afterChange, IntSupplier cellSize, GradientTexture gradient) {
            super(x, y, w, h, Component.translatable("creativeretabbed.colors.hue"), target.h,
                    v -> {
                        target.h = (float) v;
                        afterChange.run();
                    });
            this.target = target;
            this.cellSize = cellSize;
            this.gradient = gradient;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x0 = getX();
            int y0 = getY();
            int w = getWidth();
            int h = getHeight();
            ResourceLocation tex = gradient.ensure(w, h, 0f, cellSize.getAsInt(),
                    (fracX, fracY) -> ColorUtil.hsvToRgb(fracX, 1f, 1f));
            g.blit(tex, x0, y0, 0.0F, 0.0F, w, h, w, h);

            int mx = x0 + 4 + Math.round(target.h * (w - 8));
            drawMarker(g, mx, y0 + h / 2);
        }
    }

    // Banner gallery list
    private class GalleryList extends ContainerObjectSelectionList<GalleryList.Row> {
        // State
        private final ListGlide glide = new ListGlide();

        // Construction
        GalleryList(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
        }

        // Scrolling
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            glide.beginScroll(this);
            boolean handled = super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            glide.endScroll(this);
            return handled;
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

        void setRefs(List<String> refs) {
            clearEntries();
            for (List<String> group : BannerGrid.chunk(refs, galleryColumns)) {
                addEntry(new Row(group));
            }
        }

        @Override
        public int getRowWidth() {
            return BannerGrid.rowWidth(galleryColumns);
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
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
                int cell = BannerGrid.cellAt(mx, GalleryList.this.getRowLeft(), getRowWidth(), galleryColumns);
                if (cell < 0 || cell >= refs.size()) {
                    return false;
                }
                String ref = refs.get(cell);
                ResourceLocation texture = BannerTextures.resolve(ref);
                if (texture == null) {
                    return false;
                }
                selectedTexture = texture;
                selectedRef = ref;
                syncAnimationFields();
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
                    if (ref.equals(selectedRef)) {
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
                        ColorPickerScreen.this.hoverBannerTooltip = Component.literal(displayFilename(ref));
                    }
                }
            }
        }
    }

    // Box gallery list
    private class BoxGalleryList extends ContainerObjectSelectionList<BoxGalleryList.Row> {
        // State
        private final ListGlide glide = new ListGlide();

        // Construction
        BoxGalleryList(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
        }

        // Scrolling
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            glide.beginScroll(this);
            boolean handled = super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            glide.endScroll(this);
            return handled;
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

        void setRefs(List<String> refs) {
            clearEntries();
            for (List<String> group : BannerGrid.chunk(refs, galleryColumns)) {
                addEntry(new Row(group));
            }
        }

        @Override
        public int getRowWidth() {
            return BannerGrid.rowWidth(galleryColumns);
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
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
                int cell = BannerGrid.cellAt(mx, BoxGalleryList.this.getRowLeft(), getRowWidth(), galleryColumns);
                if (cell < 0 || cell >= refs.size()) {
                    return false;
                }
                String ref = refs.get(cell);
                ResourceLocation texture = BoxTextures.resolve(ref);
                if (texture == null) {
                    return false;
                }
                selectedBoxTexture = texture;
                selectedBoxRef = ref;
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
                    boolean cellHovered = mouseX >= bx && mouseX < bx + previewW
                            && mouseY >= by && mouseY < by + previewH;
                    if (ref.equals(selectedBoxRef)) {
                        outline(g, bx - 1, by - 1, bx + previewW + 1, by + previewH + 1, 0xFFFFFFFF);
                    } else if (cellHovered) {
                        outline(g, bx - 1, by - 1, bx + previewW + 1, by + previewH + 1, 0x80FFFFFF);
                    }
                    ResourceLocation texture = BoxTextures.preview(ref);
                    OptionalInt nativeW = texture != null ? BoxTextures.nativeWidth(texture) : OptionalInt.empty();
                    if (texture != null && nativeW.isPresent()) {
                        BoxTextures.blit3Slice(g, texture, bx, by, previewW, previewH, nativeW.getAsInt(),
                                BoxTextures.HEIGHT);
                    }
                }
            }
        }
    }
}

