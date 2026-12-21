package com.sockywocky.creativeretabbed.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.HubHosts;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.PackDefaults;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;

public class SectionColorsScreen extends Screen implements SwooshPanels {

    // Layout constants
    private static final int OUTER = 6;
    private static final int PANEL_GAP = 6;
    private static final int SEARCH_H = 18;
    private static final int SEARCH_MAX_W = 260;
    private static final int TRAY_SIZE = 12;
    private static final int LIST_PAD = 8;
    private static final int INFO_PAD = 8;

    private static final int SIDE_GUTTER = 26;

    // Tidy row metrics
    private static final int TIDY_OUTER = MenuLayout.SPACE_WIDE;
    private static final int TIDY_ROW_END = MenuLayout.SPACE_WIDE * 2;
    private static final int TIDY_ROW_PITCH = 26;
    private static final int TIDY_SELECT_INSET = MenuLayout.SPACE;
    private static final int TIDY_BUTTON_H = 18;
    private static final int TIDY_BUTTON_GAP = MenuLayout.SPACE;
    private static final int TIDY_GROUP_DROP = MenuLayout.SPACE;
    private static final int TIDY_NAME_ROOM = 150;
    private static final long ROW_HINT_DELAY_MS = 800;

    // Header color
    private static final float HEADER_TONE = 0.28f;

    // Hint tip text
    private static final String[] TIP_KEYS = {
            "creativeretabbed.colors.tip.select",
            "creativeretabbed.colors.tip.restyle",
            "creativeretabbed.colors.tip.reorder",
            "creativeretabbed.colors.tip.rename",
            "creativeretabbed.colors.tip.delete",
    };
    private static final int TIP_BASE = 0xFF8A9AA8;
    private static final long TIP_FADE_MS = 450;
    private static final long TIP_HOLD_MS = 3200;
    private static final long TIP_STEP_MS = TIP_FADE_MS * 2 + TIP_HOLD_MS;

    // Banner popup size
    private static final int POPUP_PAD = 4;
    private static final int POPUP_W = BannerTextures.WIDTH + POPUP_PAD * 2;
    private static final int POPUP_H = BannerTextures.HEIGHT + POPUP_PAD * 2;

    // Click and classic layout
    private static final long DOUBLE_CLICK_MS = 300;
    private static final int CLASSIC_LIST_PADDING = 16;
    private static final int CLASSIC_PANEL_W = 400;
    private static final int CLASSIC_ROW_1 = 64;
    private static final int CLASSIC_BUTTON_H = 18;
    private static final int CLASSIC_GAP = 4;

    // Empty state text
    private static final String UNDERTALE_LINE = "But Nobody Came.";
    private static final String KONAMI_LINE = "DONT put in the konami code";
    private static final String[] EMPTY_STATE_LINES = {
            "no tabs?",
            "You scared everything away :(",
            UNDERTALE_LINE,
            "cheeseburger",
            "nothing to see here...",
            KONAMI_LINE,
            "Add sections via \"Add Section...\" or \"Reset All\"",
    };

    // Konami easter egg
    private static final int[] KONAMI_SEQUENCE = {
            GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_DOWN,
            GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
    };
    private static final long KONAMI_CLOSE_DELAY_MS = 800;

    // State
    private final Screen parent;
    private final ModContainer container;

    private final String emptyStateText = EMPTY_STATE_LINES[new Random().nextInt(EMPTY_STATE_LINES.length)];

    private ColorList list;
    private boolean orderDirty;
    private boolean recomposeOnLeave;
    private boolean hostsMoved;
    private List<ResourceLocation> staleSections = List.of();

    // Loading and priming
    private static final long PRIME_BUDGET_NANOS = 10_000_000L;
    private boolean priming;
    private boolean primeWorkDone;
    private long primeStart;
    private List<SectionCatalog.Entry> pendingOrder;
    private boolean noSections;

    // List, undo, easter egg and rename state
    private int listAreaTop;
    private int listAreaBottom;
    private final Deque<Runnable> undoHistory = new ArrayDeque<>();
    private long presetRevision = Presets.appliedRevision();
    private int konamiProgress;
    private long konamiTriggeredMillis;
    private ResourceLocation renamingId;
    private EditBox renameBox;
    private ToolIconButton renameConfirm;
    private ToolIconButton renameCancel;
    private Component hoverPreviewTooltip;

    // Remembered view state
    private static double lastScroll;
    private static ResourceLocation lastSelectedId;
    private static String lastSearch = "";
    private boolean classic;
    private boolean tidy;
    // Classic title and layout
    private final long openedAt = System.currentTimeMillis();
    private final FormerName classicFormerName = new FormerName();
    private Component classicTitle;
    private int classicTitleVersion = -1;
    private int listRowWidth = 320;
    private int listCenterX;
    // Search and music
    private EditBox searchBox;
    private MusicPane musicPane;
    private boolean musicOpen;
    private String musicQuery = "";
    private ToolIconButton musicButton;
    private String searchQuery = "";
    private ResourceLocation selectedId;
    private SectionCatalog.Entry selectedEntry;
    private List<SectionCatalog.Entry> allEntries = List.of();
    // Row hint state
    private ResourceLocation hintRowId;
    private long hintSince;

    // Hint tip state
    private int tipIndex;
    private long tipStart = System.currentTimeMillis();
    private int tipLeft;
    private int tipRight;
    // Panels and sidebar
    private GlassSidebar sidebar;
    private final InfoPane infoPane = new InfoPane(this);
    private final PanelSlide slide = new PanelSlide();
    private InfoPane.Kind infoPage;
    private Screen pane;
    private ColorEditorScreen editor;
    private boolean borrowed;
    private boolean returnFromEditor;
    private boolean leaving;
    private DevTray devTray;
    // Panel bounds
    private int sidebarX;
    private int sidebarW;
    private int contentX;
    private int contentW;
    private int panelTop;
    private int panelBottom;
    private int searchX;
    private int searchY;
    private int searchW;
    private int headerRight;
    // Arrows and tour
    private final GlassArrow leftArrow = new GlassArrow();
    private final GlassArrow rightArrow = new GlassArrow();
    private final GlassArrow backArrow = new GlassArrow();
    private final MenuTour tour;
    private final MenuPopup popup = new MenuPopup(() -> menuSettled() && !ScreenSwoosh.busy());
    // Sidebar rows
    private GlassSidebar.Row presetsRow;
    private GlassSidebar.Row addSectionRow;
    private Button classicPresets;
    private Button classicAddSection;
    // Frame and popup state
    private long frameNanos;
    private SectionCatalog.Entry popupEntry;
    private ResourceLocation lastClickId;
    private long lastClickMillis;
    private ResourceLocation focusTab;

    // Construction
    public SectionColorsScreen(Screen parent, ModContainer container) {
        super(Component.translatable("creativeretabbed.colors.title"));
        this.parent = parent;
        this.container = container;
        this.selectedId = lastSelectedId;
        this.searchQuery = lastSearch;
        this.tour = new MenuTour(Config.Tour.MENU, this::tourReady)
                .add(MenuTour.page("menu.welcome", MenuTour.Kind.ASK))
                .add(MenuTour.page("menu.list", MenuTour.Kind.PLAIN)
                        .pic(MenuTour.Pic.LIST, this::tourListSample)
                        .target(this::listRect)
                        .anchor(() -> list == null ? null : list.rowRect(2)))
                .add(MenuTour.page("menu.clicks", MenuTour.Kind.PLAIN)
                        .pic(MenuTour.Pic.CLICKS, this::tourListSample)
                        .target(this::listRect)
                        .anchor(() -> list == null ? null : list.rowRect(2))
                        .when(() -> !classic))
                .add(MenuTour.page("menu.shortcuts", MenuTour.Kind.PLAIN)
                        .target(this::shortcutsRect)
                        .anchor(this::presetsRect))
                .add(MenuTour.page("menu.addSection", MenuTour.Kind.PLAIN)
                        .target(this::addSectionRect))
                .add(MenuTour.page("menu.settings", MenuTour.Kind.PLAIN)
                        .above()
                        .target(() -> arrowRect(false)))
                .add(MenuTour.page("menu.studio", MenuTour.Kind.LAST)
                        .above()
                        .target(() -> arrowRect(true)));
    }

    // Focusing a tab
    public SectionColorsScreen focusTab(ResourceLocation tabId) {
        this.focusTab = tabId;
        this.searchQuery = "";
        return this;
    }

    SectionColorsScreen editOnly(ResourceLocation tabId, ResourceLocation sectionId, Component title) {
        this.borrowed = true;
        this.returnFromEditor = true;
        this.selectedId = tabId;
        this.searchQuery = "";
        this.editor = ColorEditorScreen.open(sectionId, title, false);
        return this;
    }

    private void applyFocusTab() {
        ResourceLocation hub = HubHosts.resolve(focusTab);
        ResourceLocation found = null;
        for (SectionCatalog.Entry entry : allEntries) {
            if (!entry.parent()) {
                continue;
            }
            if (entry.id().equals(focusTab)) {
                found = focusTab;
                break;
            }
            if (found == null && entry.id().equals(hub)) {
                found = hub;
            }
        }
        focusTab = null;
        if (found == null) {
            return;
        }
        list.jumpToSection(found);
        selectedId = found;
        lastSelectedId = found;
        selectedEntry = null;
    }

    // Tour anchors
    private boolean tourReady() {
        return menuSettled() && !popup.holdsTour();
    }

    private boolean menuSettled() {
        return !priming && list != null && pane == null && editor == null && infoPage == null
                && !musicShowing() && renamingId == null;
    }

    private MenuTour.Rect listRect() {
        return list == null ? null
                : new MenuTour.Rect(list.getX(), listAreaTop, list.getWidth(), listAreaBottom - listAreaTop);
    }

    private MenuTour.Rect presetsRect() {
        if (classic) {
            return MenuTour.Rect.of(classicPresets);
        }
        return sidebar == null || presetsRow == null ? null : MenuTour.Rect.of(sidebar.rowBounds(presetsRow));
    }

    private MenuTour.Rect addSectionRect() {
        if (classic) {
            return MenuTour.Rect.of(classicAddSection);
        }
        return sidebar == null || addSectionRow == null ? null : MenuTour.Rect.of(sidebar.rowBounds(addSectionRow));
    }

    private MenuTour.Rect shortcutsRect() {
        return classic ? MenuTour.Rect.of(classicPresets)
                : new MenuTour.Rect(sidebarX, panelTop, sidebarW, panelBottom - panelTop);
    }

    private MenuTour.Rect arrowRect(boolean right) {
        return new MenuTour.Rect(right ? GlassArrow.rightX(this.width) : GlassArrow.leftX(),
                GlassArrow.top(this.height), GlassArrow.W, GlassArrow.H);
    }

    // Layout and widgets
    @Override
    protected void init() {
        if (presetRevision != Presets.appliedRevision()) {
            undoHistory.clear();
            presetRevision = Presets.appliedRevision();
        }
        if (ClientRegistries.needsPriming() && !priming) {
            priming = true;
            primeWorkDone = false;
            primeStart = System.currentTimeMillis();
        }

        searchBox = null;
        devTray = null;
        classic = Config.classicOrganizerLayout();
        tidy = !classic && !Config.classicSectionListStyle();
        if (classic) {
            infoPage = null;
            pane = null;
        }
        musicButton = null;
        if (classic || pane != null || editor != null || infoPage != null
                || !MusicNotificationSupport.showButton()) {
            musicOpen = false;
        }

        if (pane != null) {
            layoutPanels();
            buildSidebar();
            ((EmbeddedPane) pane).embedInto(contentX, panelTop, contentW, panelBottom - panelTop, this::closePane);
            ((EmbeddedPane) pane).onEmbeddedChanged(this::sectionsChanged);
            pane.init(this.minecraft, this.width, this.height);
            return;
        }

        if (editor != null) {
            if (classic) {
                editor = null;
            } else {
                layoutPanels();
                if (!borrowed) {
                    buildSidebar();
                }
                editor.embedInto(contentX, panelTop, contentW, panelBottom - panelTop, this::closeEditor);
                editor.init(this.minecraft, this.width, this.height);
                return;
            }
        }

        double restoreScroll = list != null ? list.getScrollAmount() : lastScroll;

        int listTop;
        int listBottom;

        // Classic header buttons
        if (classic) {
            int panelW = Math.min(CLASSIC_PANEL_W, this.width - 60);
            int panelX = (this.width - panelW) / 2;
            int quarter = (panelW - CLASSIC_GAP * 3) / 4;
            listRowWidth = panelW - CLASSIC_LIST_PADDING * 2;
            listCenterX = this.width / 2;

            classicAddSection = addRenderableWidget(Button.builder(
                            Component.translatable("creativeretabbed.colors.addSection"),
                            b -> {
                                MenuTour.used(MenuTour.Spot.ADD_SECTION);
                                ScreenNav.push(this, () -> new AddSectionScreen());
                            })
                    .bounds(panelX, CLASSIC_ROW_1, quarter, CLASSIC_BUTTON_H).build());
            classicPresets = addRenderableWidget(Button.builder(
                            Component.translatable("creativeretabbed.colors.presets"),
                            b -> ScreenSwoosh.drill(() -> new PresetsScreen(this)))
                    .bounds(panelX + quarter + CLASSIC_GAP, CLASSIC_ROW_1, quarter, CLASSIC_BUTTON_H).build());
            addRenderableWidget(Button.builder(Component.translatable("creativeretabbed.colors.resetOrder"),
                            b -> resetOrder())
                    .bounds(panelX + (quarter + CLASSIC_GAP) * 2, CLASSIC_ROW_1, quarter, CLASSIC_BUTTON_H).build());
            addRenderableWidget(Button.builder(Component.translatable("creativeretabbed.colors.resetAll"),
                            b -> confirmResetAll())
                    .bounds(panelX + panelW - quarter, CLASSIC_ROW_1, quarter, CLASSIC_BUTTON_H).build());
            listTop = CLASSIC_ROW_1 + CLASSIC_BUTTON_H + 4;
            if (PackDefaults.isActive()) {
                addRenderableWidget(Button.builder(
                                Component.translatable("creativeretabbed.colors.resetPack"),
                                b -> confirmResetToPack())
                        .bounds(panelX, listTop, panelW, CLASSIC_BUTTON_H)
                        .tooltip(Tooltip.create(Component.translatable("creativeretabbed.colors.resetPack.tooltip")))
                        .build());
                listTop += CLASSIC_BUTTON_H + 4;
            }
            staleSections = Config.staleSectionIds();
            Button purge = addRenderableWidget(Button.builder(
                            Component.translatable("creativeretabbed.colors.stale", staleSections.size()),
                            b -> confirmPurgeStale())
                    .bounds(panelX, listTop, panelW, CLASSIC_BUTTON_H)
                    .tooltip(Tooltip.create(Component.translatable(staleSections.isEmpty()
                            ? "creativeretabbed.colors.stale.none"
                            : "creativeretabbed.colors.stale.tooltip")))
                    .build());
            purge.active = !staleSections.isEmpty();
            listTop += CLASSIC_BUTTON_H + 4;
            if (DevMode.showsTools()) {
                addRenderableWidget(Button.builder(Component.translatable("creativeretabbed.colors.assignBanners"),
                                b -> ScreenNav.push(this, BannerAssignmentScreen::new))
                        .bounds(panelX, listTop, panelW, CLASSIC_BUTTON_H).build());
                listTop += CLASSIC_BUTTON_H + 4;
            }
            buildSearchBox(panelX, listTop, panelW, CLASSIC_BUTTON_H);
            listTop += CLASSIC_BUTTON_H + 4;
            listBottom = this.height - CLASSIC_BUTTON_H * 2 - 14;
        } else {
            // Panel layout
            layoutPanels();

            listTop = panelTop + (tidy ? GlassSidebar.TIDY_HEADER_H + 2 : SEARCH_H + 12);
            listBottom = panelBottom - 4;

            if (infoPage == null) {
                // Search box, music button and dev tray
                if (musicPane == null) {
                    musicPane = new MusicPane(this, this.font, false, false);
                }
                boolean music = MusicNotificationSupport.showButton();
                searchX = contentX + listPad();
                searchY = panelTop + (tidy ? 8 : 6);
                headerRight = contentX + contentW - (tidy ? TIDY_ROW_END : LIST_PAD);
                int discX = headerRight - SEARCH_H;
                if (tidy) {
                    int searchRight = headerRight
                            - (music ? SEARCH_H + MenuLayout.SPACE_WIDE : 0)
                            - (DevMode.showsTools() ? TRAY_SIZE + MenuLayout.SPACE_WIDE : 0);
                    searchW = Math.max(60, searchRight - searchX);
                } else {
                    searchW = Math.max(60, Math.min(SEARCH_MAX_W,
                            contentW - LIST_PAD * 3 - 60 - (music ? SEARCH_H : 0)));
                }
                buildSearchBox(searchX, searchY, searchW, SEARCH_H);
                if (music) {
                    musicButton = addRenderableWidget(MusicPane.discButton(discX, searchY, SEARCH_H,
                            this::musicShowing, b -> toggleMusic()));
                }
                if (DevMode.showsTools()) {
                    devTray = new DevTray("organizer")
                            .add(Component.translatable("creativeretabbed.banner.screenshot"),
                                    () -> screenshotSelected(false),
                                    () -> selectedEntry != null)
                            .add(Component.translatable("creativeretabbed.banner.screenshot.text"),
                                    () -> screenshotSelected(true),
                                    () -> selectedEntry != null)
                            .add(Component.translatable("creativeretabbed.banner.style.copy"),
                                    () -> ColorPickerScreen.copyStyleFrom(selectedEntry.id()),
                                    () -> selectedEntry != null)
                            .add(Component.translatable("creativeretabbed.banner.style.paste"),
                                    () -> ColorPickerScreen.pasteStyleOnto(selectedEntry.id()),
                                    () -> selectedEntry != null
                                            && ColorPickerScreen.hasCopiedStyle()
                                            && ColorPickerScreen.styleEditable(selectedEntry.id()))
                            .add(Component.translatable("creativeretabbed.devmode.previewWelcome"),
                                    popup::openWelcome);
                    devTray.layout(this.font, musicButton != null ? musicButton.getX() - 4 : headerRight,
                            searchY + (SEARCH_H - TRAY_SIZE) / 2, TRAY_SIZE);
                }
            } else {
                // Info page contents
                int infoTop = panelTop + MenuLayout.HEADER_TEXT - 7;
                infoPane.setBounds(contentX, infoTop, contentW, panelBottom - INFO_PAD - infoTop);
                infoPane.titleInset(backArrowX() - contentX + GlassArrow.W + 8);
                infoPane.build(infoPage, this.font);
            }

            buildSidebar();
        }

        listAreaTop = listTop;
        listAreaBottom = listBottom;

        if (classic) {
            int listW = Math.min(this.width, listRowWidth + CLASSIC_LIST_PADDING * 2);
            list = new ColorList(this.minecraft, listW, listBottom - listTop, listTop, 24);
            list.setX((this.width - listW) / 2);
        } else {
            int listW = contentW - 2;
            list = new ColorList(this.minecraft, listW, listBottom - listTop, listTop,
                    tidy ? TIDY_ROW_PITCH : 24);
            list.setX(contentX + 1);
        }

        allEntries = new ArrayList<>(SectionCatalog.colorables());
        noSections = allEntries.isEmpty();
        list.setEntries(filterEntries(allEntries, searchQuery));
        if (infoPage == null && !musicShowing()) {
            addRenderableWidget(list);
        }
        if (!classic && infoPage == null && musicPane != null) {
            musicPane.setBounds(contentX, listTop, contentW, listBottom - listTop, LIST_PAD);
        }
        list.setScrollAmount(restoreScroll);

        selectedEntry = null;
        if (selectedId != null) {
            for (SectionCatalog.Entry entry : allEntries) {
                if (entry.id().equals(selectedId)) {
                    selectedEntry = entry;
                    break;
                }
            }
            if (selectedEntry == null) {
                selectedId = null;
                lastSelectedId = null;
            }
        }
        if (focusTab != null && !priming) {
            applyFocusTab();
        }

        // Classic footer buttons
        if (classic) {
            int panelW = Math.min(CLASSIC_PANEL_W, this.width - 60);
            int panelX = (this.width - panelW) / 2;
            int styleX = panelX + (CLASSIC_BUTTON_H + CLASSIC_GAP) * 2;
            int footerY = this.height - CLASSIC_BUTTON_H * 2 - 8;
            addRenderableWidget(new ToolIconButton(panelX, footerY, CLASSIC_BUTTON_H, ToolGlyph.HEART,
                    Component.translatable("creativeretabbed.colors.credits"),
                    b -> ScreenNav.push(this, () -> new CreditsScreen()))
                    .tint(GlassSidebar.HEART_TINT).badge(BannerNotices::total)
                    .tooltip(Component.translatable("creativeretabbed.colors.credits")));
            addRenderableWidget(new ToolIconButton(panelX + CLASSIC_BUTTON_H + CLASSIC_GAP, footerY,
                    CLASSIC_BUTTON_H, ToolGlyph.BUG, Component.translatable("creativeretabbed.colors.bugReport"),
                    b -> ScreenNav.push(this, () -> new BugReportScreen()))
                    .tooltip(Component.translatable("creativeretabbed.colors.bugReport")));
            addRenderableWidget(Button.builder(Component.translatable("creativeretabbed.colors.style"),
                            b -> ScreenNav.push(this, () -> new AccentColorScreen()))
                    .bounds(styleX, footerY, panelX + panelW - styleX, CLASSIC_BUTTON_H).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(panelX, this.height - CLASSIC_BUTTON_H - 4, panelW, CLASSIC_BUTTON_H).build());
        }

    }

    // Search box
    private void buildSearchBox(int x, int y, int w, int h) {
        searchBox = new EditBox(this.font, x, y, w, h, Component.translatable("creativeretabbed.colors.search.hint"));
        searchBox.setHint(Component.translatable(musicShowing()
                ? "creativeretabbed.music.search" : "creativeretabbed.colors.search.hint"));
        searchBox.setMaxLength(64);
        searchBox.setValue(musicShowing() ? musicQuery : searchQuery);
        searchBox.setResponder(s -> {
            if (musicShowing()) {
                musicQuery = s;
                musicPane.setFilter(s);
                return;
            }
            if (s.equals(searchQuery)) {
                return;
            }
            searchQuery = s;
            lastSearch = s;
            refreshListEntries(0);
        });
        if (classic) {
            addRenderableWidget(searchBox);
        } else {
            searchBox.setBordered(false);
            addWidget(searchBox);
        }
    }

    // Panel layout
    private int listPad() {
        return tidy ? GlassSidebar.TIDY_PAD : LIST_PAD;
    }

    private void layoutPanels() {
        int outer = tidy ? TIDY_OUTER : OUTER;
        int gap = tidy ? TIDY_OUTER : PANEL_GAP;
        sidebarW = GlassSidebar.widthFor(this.width);
        boolean sidebarRight = Config.colorsSidebarSide() == Config.SidebarSide.RIGHT;
        panelTop = outer;
        panelBottom = this.height - outer;
        contentW = this.width - sidebarW - gap - SIDE_GUTTER * 2;
        sidebarX = sidebarRight ? this.width - SIDE_GUTTER - sidebarW : SIDE_GUTTER;
        contentX = sidebarRight ? SIDE_GUTTER : SIDE_GUTTER + sidebarW + gap;
        listRowWidth = tidy ? contentW - listPad() - TIDY_ROW_END : contentW - LIST_PAD * 2 - 2;
        if (borrowed) {
            contentX = (this.width - contentW) / 2;
        }
        listCenterX = contentX + contentW / 2;
    }

    // Music pane
    private boolean musicShowing() {
        return !classic && musicOpen && musicPane != null && pane == null && editor == null && infoPage == null;
    }

    private void toggleMusic() {
        if (musicPane == null) {
            return;
        }
        musicOpen = !musicOpen;
        musicQuery = "";
        musicPane.setFilter("");
        if (musicOpen) {
            if (list != null) {
                lastScroll = list.getScrollAmount();
            }
            musicPane.open();
        }
        rebuildWidgets();
    }

    // Pane navigation
    private int contentNav() {
        if (editor != null) {
            return 6;
        }
        if (infoPage == InfoPane.Kind.BUGS) {
            return 5;
        }
        if (infoPage == InfoPane.Kind.CREDITS) {
            return 4;
        }
        if (pane instanceof AccentColorScreen) {
            return 3;
        }
        if (pane instanceof PresetsScreen) {
            return 2;
        }
        if (pane instanceof AddSectionScreen) {
            return 1;
        }
        return 0;
    }

    private void navTo(int target) {
        slide.play(contentNav(), target);
    }

    private void openEmbedded(Supplier<ColorEditorScreen> next) {
        if (classic) {
            ScreenSwoosh.drill(next::get);
            return;
        }
        if (editor != null) {
            editor.leaveEmbedded();
            editor = null;
        }
        returnFromEditor = false;
        lastScroll = list != null ? list.getScrollAmount() : lastScroll;
        navTo(6);
        infoPage = null;
        editor = next.get();
        rebuildWidgets();
    }

    private void closeEditor() {
        if (returnFromEditor) {
            returnToCaller();
            return;
        }
        navTo(0);
        editor = null;
        rebuildWidgets();
    }

    // Section lookups
    private List<SectionCatalog.Entry> mainSections() {
        List<SectionCatalog.Entry> source = allEntries.isEmpty() ? SectionCatalog.colorables() : allEntries;
        List<SectionCatalog.Entry> out = new ArrayList<>();
        for (SectionCatalog.Entry entry : source) {
            if (entry.parent()) {
                out.add(entry);
            }
        }
        return out;
    }

    private ResourceLocation sidebarHub() {
        if (classic || editor != null || musicShowing() || list == null || !searchQuery.trim().isEmpty()) {
            return selectedId;
        }
        return list.hubInView();
    }

    private void jumpToSection(ResourceLocation id) {
        returnFromEditor = false;
        boolean wasMusic = musicOpen;
        musicOpen = false;
        if (wasMusic || infoPage != null || pane != null || editor != null) {
            infoPage = null;
            pane = null;
            if (editor != null) {
                editor.leaveEmbedded();
                editor = null;
            }
            rebuildWidgets();
        }
        clearSearch();
        if (list == null) {
            return;
        }
        list.jumpToSection(id);
        selectedId = id;
        lastSelectedId = id;
        selectedEntry = null;
        for (SectionCatalog.Entry entry : allEntries) {
            if (entry.id().equals(id) && !entry.parent()) {
                selectedEntry = entry;
                break;
            }
        }
    }

    // Opening and closing panes
    private void openPane(Screen next) {
        navTo(next instanceof AddSectionScreen ? 1 : next instanceof PresetsScreen ? 2 : 3);
        if (editor != null) {
            editor.leaveEmbedded();
            editor = null;
        }
        infoPage = null;
        pane = next;
        rebuildWidgets();
    }

    private void sectionsChanged() {
        undoHistory.clear();
        allEntries = new ArrayList<>(SectionCatalog.colorables());
        noSections = allEntries.isEmpty();
        buildSidebar();
    }

    // Pane state helpers
    private boolean devTrayLive() {
        return devTray != null && !classic && !priming && pane == null && editor == null && infoPage == null
                && !musicShowing();
    }

    private boolean paneOpen() {
        return !classic && (pane != null || editor != null || infoPage != null);
    }

    private int backArrowX() {
        return contentX + 4;
    }

    private int backArrowY() {
        return panelTop + 4;
    }

    private void renderBackArrow(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = backArrowX();
        int y = backArrowY();
        boolean hovered = GlassArrow.containsBack(mouseX, mouseY, x, y);
        backArrow.render(g, x, y, false, hovered, delta);
        if (hovered) {
            hoverPreviewTooltip = Component.translatable("gui.back");
        }
    }

    private void closeOpenPane() {
        if (pane != null) {
            pane.onClose();
            return;
        }
        if (editor != null) {
            editor.onClose();
            return;
        }
        closeInfo();
    }

    private void closePane() {
        if (pane == null) {
            return;
        }
        navTo(0);
        pane = null;
        rebuildWidgets();
    }

    private void openInfo(InfoPane.Kind kind) {
        if (infoPage == kind) {
            return;
        }
        navTo(kind == InfoPane.Kind.BUGS ? 5 : 4);
        pane = null;
        if (editor != null) {
            editor.leaveEmbedded();
            editor = null;
        }
        infoPage = kind;
        infoPane.resetScroll();
        rebuildWidgets();
    }

    private void closeInfo() {
        if (infoPage == null) {
            return;
        }
        navTo(0);
        infoPage = null;
        rebuildWidgets();
    }

    // Sidebar contents
    private void buildSidebar() {
        if (sidebar == null) {
            sidebar = new GlassSidebar(container, this::onClose)
                    .title(Component.translatable("creativeretabbed.colors.sidebar.title"))
                    .theme("creative")
                    .shine(true)
                    .formerName()
                    .onUpdate(popup::openUpdate)
                    .onFolder(() -> Util.getPlatform().openPath(FMLPaths.CONFIGDIR.get()),
                            Component.translatable("creativeretabbed.settings.openFolder"));
        }

        sidebar.tidy(tidy);

        List<GlassSidebar.Row> jump = sidebar.jumpRows();
        jump.clear();
        boolean otherHeading = false;
        for (SectionCatalog.Entry entry : mainSections()) {
            ResourceLocation target = entry.id();
            if (!otherHeading && entry.group() == SectionCatalog.HostGroup.OTHER) {
                otherHeading = true;
                jump.add(GlassSidebar.Row.heading(
                        Component.translatable("creativeretabbed.colors.sidebar.otherMods")));
            }
            jump.add(GlassSidebar.Row.of(entry.name(), () -> jumpToSection(target))
                    .active(() -> infoPage == null && pane == null && target.equals(sidebarHub())));
        }

        List<GlassSidebar.Row> rows = sidebar.rows();
        rows.clear();
        addSectionRow = GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.addSection"),
                        () -> {
                            MenuTour.used(MenuTour.Spot.ADD_SECTION, false);
                            openPane(new AddSectionScreen());
                        })
                .active(() -> pane instanceof AddSectionScreen);
        rows.add(addSectionRow);
        presetsRow = GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.presets"),
                        () -> openPane(new PresetsScreen(this)))
                .active(() -> pane instanceof PresetsScreen);
        rows.add(presetsRow);
        rows.add(GlassSidebar.Row.gap());
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.resetOrder"),
                this::resetOrder).tone(GlassSidebar.Tone.DANGER));
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.resetAll"),
                this::confirmResetAll).tone(GlassSidebar.Tone.DANGER));
        if (PackDefaults.isActive()) {
            rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.resetPack"),
                            this::confirmResetToPack).tone(GlassSidebar.Tone.DANGER)
                    .tooltip(Component.translatable("creativeretabbed.colors.resetPack.tooltip")));
        }
        staleSections = Config.staleSectionIds();
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.stale",
                                staleSections.size()), this::confirmPurgeStale)
                .tone(GlassSidebar.Tone.DANGER)
                .tooltip(Component.translatable("creativeretabbed.colors.stale.tooltip"))
                .enabled(() -> !staleSections.isEmpty(), Component.translatable("creativeretabbed.colors.stale.none")));
        rows.add(GlassSidebar.Row.gap());

        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.style"),
                        () -> openPane(new AccentColorScreen()))
                .active(() -> pane instanceof AccentColorScreen));
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.credits"),
                        () -> openInfo(InfoPane.Kind.CREDITS))
                .active(() -> infoPage == InfoPane.Kind.CREDITS).bannerNotices());
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.bugReport"),
                        () -> openInfo(InfoPane.Kind.BUGS))
                .active(() -> infoPage == InfoPane.Kind.BUGS));

        if (DevMode.showsTools()) {
            rows.add(GlassSidebar.Row.of(
                            Component.translatable("creativeretabbed.colors.sidebar.assignBanners"),
                            () -> ScreenNav.push(this, BannerAssignmentScreen::new))
                    .trailing(() -> Component.translatable("creativeretabbed.colors.sidebar.dev")));
            rows.add(GlassSidebar.Row.of(
                            Component.translatable("creativeretabbed.colors.sidebar.replayHints"),
                            this::replayHints)
                    .tooltip(Component.translatable("creativeretabbed.colors.sidebar.replayHints.tooltip"))
                    .trailing(() -> Component.translatable("creativeretabbed.colors.sidebar.dev")));
        }
        sidebar.setBounds(sidebarX, panelTop, sidebarW, panelBottom - panelTop);
    }

    // Entry filtering
    private void refreshListEntries(double scroll) {
        if (list == null) {
            return;
        }
        list.setEntries(filterEntries(allEntries, searchQuery));
        list.setScrollAmount(scroll);
    }

    private static boolean keeps(SectionCatalog.Entry entry, String q) {
        return q.isEmpty() || matchesQuery(entry, q);
    }

    private static List<SectionCatalog.Entry> filterEntries(List<SectionCatalog.Entry> source, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return source;
        }
        List<SectionCatalog.Entry> out = new ArrayList<>();
        int i = 0;
        while (i < source.size()) {
            SectionCatalog.Entry entry = source.get(i);
            if (!entry.parent()) {
                if (keeps(entry, q)) {
                    out.add(entry);
                }
                i++;
                continue;
            }
            int end = i + 1;
            while (end < source.size() && !source.get(end).parent()) {
                end++;
            }
            boolean hubMatch = keeps(entry, q);
            List<SectionCatalog.Entry> kids = new ArrayList<>();
            for (int k = i + 1; k < end; k++) {
                if (hubMatch || keeps(source.get(k), q)) {
                    kids.add(source.get(k));
                }
            }
            if (hubMatch || !kids.isEmpty()) {
                out.add(entry);
                out.addAll(kids);
            }
            i = end;
        }
        return out;
    }

    private static boolean matchesQuery(SectionCatalog.Entry entry, String q) {
        return entry.name().getString().toLowerCase(Locale.ROOT).contains(q);
    }


    // Opening editors
    private void openTabRename(SectionCatalog.Entry entry) {
        if (!BannerEditor.isRealTab(entry.id())) {
            Feedback.error(Component.translatable("creativeretabbed.colors.tabName.notEditable", entry.name()));
            return;
        }
        ScreenNav.push(this, () -> new RenameTabScreen(entry.id()));
    }

    private void openEditor(SectionCatalog.Entry entry) {
        MenuTour.used(MenuTour.Spot.EDIT_BANNER, classic);
        if (classic) {
            BannerEditor.open(this, entry.id(), entry.name(), entry.parent());
            return;
        }
        openEmbedded(() -> ColorEditorScreen.open(entry.id(), entry.name(), entry.parent()));
    }

    private void openHighlightEditor(ResourceLocation tabId, Component title) {
        if (classic) {
            BannerEditor.openHighlight(this, tabId, title);
            return;
        }
        openEmbedded(() -> new ColorPickerScreen(tabId, title, true, true));
    }

    private void clearSearch() {
        if (searchBox != null && !searchQuery.isEmpty()) {
            searchBox.setValue("");
        }
    }

    // Ticking and lifecycle
    @Override
    public void tick() {
        if (hostsMoved) {
            hostsMoved = false;
            rebuildWidgets();
        }
        if (pane != null) {
            pane.tick();
            return;
        }
        super.tick();
    }

    @Override
    public void removed() {
        MenuTour.leave(Config.Tour.MENU);
        tour.close();
        if (leaving) {
            leaving = false;
            leaveEditor();
        } else if (editor != null) {
            editor.releaseEmbedded();
        }
        if (list != null) {
            lastScroll = list.getScrollAmount();
        }
        lastSelectedId = selectedId;
        lastSearch = searchQuery;
        if (recomposeOnLeave) {
            recomposeOnLeave = false;
            refreshLiveTabLayout();
        }
        super.removed();
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (!classic && !priming) {
            GlassSkin.panel(g, contentX, panelTop, contentW, panelBottom - panelTop);
        }
    }

    @Override
    public void render(GuiGraphics g, int realMouseX, int realMouseY, float partialTick) {
        boolean overTray = (devTrayLive() && devTray.covers(realMouseX, realMouseY))
                || popup.isOpen() || tour.covers(realMouseX, realMouseY)
                || (editor != null && editor.tourCovers(realMouseX, realMouseY))
                || (pane instanceof EmbeddedPane p && p.tourCovers(realMouseX, realMouseY));
        int mouseX = overTray ? -1 : realMouseX;
        int mouseY = overTray ? -1 : realMouseY;

        if (priming) {
            renderBackground(g, mouseX, mouseY, partialTick);
            g.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFFFF);
            long elapsed = System.currentTimeMillis() - primeStart;
            LoadingSpinner.renderCentered(g, 0, listAreaTop, this.width, listAreaBottom - listAreaTop, elapsed);
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.loading"),
                    this.width / 2, listAreaTop + (listAreaBottom - listAreaTop) / 2 + LoadingSpinner.labelOffset(),
                    MenuSkin.tint(0xFF8A9AA8));
            if (!primeWorkDone) {
                primeWorkDone = ClientRegistries.advancePrime(PRIME_BUDGET_NANOS);
            }
            if (primeWorkDone) {
                priming = false;
                rebuildWidgets();
            }
            return;
        }

        long now = System.nanoTime();
        float delta = frameNanos == 0L ? 0f : Math.min(0.25f, (now - frameNanos) / 1_000_000_000f);
        frameNanos = now;

        hoverPreviewTooltip = null;
        popupEntry = null;
        boolean music = MusicNotificationSupport.showButton();
        if (musicButton != null) {
            musicButton.visible = music;
        }
        if (musicOpen && !music) {
            toggleMusic();
        }

        super.render(g, mouseX, mouseY, partialTick);

        if (pane != null || editor != null) {
            if (!borrowed) {
                sidebar.layout();
                sidebar.render(g, this.font, mouseX, mouseY);
            }
            slide.begin(g);
            if (pane != null) {
                pane.render(g, mouseX, mouseY, partialTick);
            } else {
                editor.render(g, mouseX, mouseY, partialTick);
            }
            slide.end(g);
            if (!borrowed) {
                renderArrows(g, mouseX, mouseY, delta);
            }
            renderBackArrow(g, mouseX, mouseY, delta);
            if (editor != null) {
                ScreenSwoosh.pinned(g, () -> editor.renderTour(g, realMouseX, realMouseY));
            } else if (pane instanceof EmbeddedPane p) {
                ScreenSwoosh.pinned(g, () -> p.renderTour(g, realMouseX, realMouseY));
            }
            renderPrompts(g, realMouseX, realMouseY);
            Component paneHover = hoverPreviewTooltip != null || borrowed ? hoverPreviewTooltip : sidebar.hoverTip();
            if (paneHover != null) {
                ScreenSwoosh.tooltip(g, this.font, paneHover, mouseX, mouseY);
            }
            return;
        }

        if (classic) {
            if (classicTitle == null || classicTitleVersion != TitleThemes.version()) {
                classicTitleVersion = TitleThemes.version();
                classicTitle = TitleThemes.apply("creative",
                        Component.literal(container.getModInfo().getDisplayName()));
            }
            FormattedCharSequence titleText = classicTitle.getVisualOrderText();
            int nameW = this.font.width(titleText);
            int nameX = this.width / 2 - nameW / 2;
            g.drawString(this.font, titleText, nameX, 16, 0xFFE4E4E4, true);
            TitleShine.glint(g, this.font, titleText, nameX, 16, 0xFFE4E4E4,
                    System.currentTimeMillis() - openedAt);
            classicFormerName.update(GlassSidebar.inside(mouseX, mouseY, nameX - 2, 14,
                    nameW + 4, 12 + classicFormerName.extraHeight()));
            classicFormerName.draw(g, this.font, nameX, 27, nameX + nameW, true, true);
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.colors.hint"),
                    this.width / 2, 38, 0xFFAAAAAA);
        } else if (infoPage != null) {
            sidebar.layout();
            sidebar.render(g, this.font, mouseX, mouseY);
            slide.begin(g);
            infoPane.render(g, this.font, mouseX, mouseY);
            slide.end(g);
            hoverPreviewTooltip = infoPane.hoverTip();
        } else {
            renderContentChrome(g, mouseX, mouseY);
            sidebar.layout();
            sidebar.render(g, this.font, mouseX, mouseY);
            if (musicShowing()) {
                musicPane.render(g, mouseX, mouseY, partialTick);
                if (musicPane.hoverTip() != null) {
                    hoverPreviewTooltip = musicPane.hoverTip();
                }
            }
        }

        if (infoPage != null) {
            renderArrows(g, mouseX, mouseY, delta);
            renderBackArrow(g, mouseX, mouseY, delta);
            renderPrompts(g, realMouseX, realMouseY);
            Component paneTip = hoverPreviewTooltip != null ? hoverPreviewTooltip : sidebar.hoverTip();
            if (paneTip != null) {
                ScreenSwoosh.tooltip(g, this.font, paneTip, mouseX, mouseY);
            }
            return;
        }

        if (noSections && !musicShowing()) {
            renderEmptyState(g);
        } else if (!musicShowing() && list.children().isEmpty()) {
            int y = listAreaTop + (listAreaBottom - listAreaTop) / 2 - 4;
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.colors.search.none"),
                    listCenterX, y, 0xFFAAAAAA);
        }

        renderArrows(g, mouseX, mouseY, delta);
        if (devTrayLive()) {
            devTray.render(g, this.font, realMouseX, realMouseY);
        }
        renderPrompts(g, realMouseX, realMouseY);

        if (popupEntry != null) {
            renderBannerPopup(g, mouseX, mouseY);
            return;
        }
        Component tip = hoverPreviewTooltip;
        if (tip == null && !classic && sidebar != null) {
            tip = sidebar.hoverTip();
        }
        if (tip != null) {
            ScreenSwoosh.tooltip(g, this.font, tip, mouseX, mouseY);
        }
    }

    private void renderPrompts(GuiGraphics g, int mouseX, int mouseY) {
        ScreenSwoosh.pinned(g, () -> {
            tour.render(g, this.font, this.width, this.height, mouseX, mouseY);
            popup.render(g, this.font, this.width, this.height, mouseX, mouseY);
        });
    }

    // Content chrome and hint tip
    private void renderContentChrome(GuiGraphics g, int mouseX, int mouseY) {
        if (searchBox != null) {
            GlassSkin.textField(g, searchX, searchY, searchW, SEARCH_H, searchBox.isFocused());
            GlassSidebar.magnifier(g, searchX + 6, searchY + 6, GlassSkin.bodyTextColor());
            searchBox.setX(searchX + 18);
            searchBox.setY(searchY + (SEARCH_H - 8) / 2);
            searchBox.setWidth(searchW - 24);
            searchBox.render(g, mouseX, mouseY, 0f);
        }

        int textY = searchY + (SEARCH_H - 8) / 2;
        if (!noSections && !musicShowing() && !tidy) {
            renderTip(g, mouseX, mouseY, textY);
        } else {
            tipLeft = 0;
            tipRight = 0;
        }
    }

    private void renderTip(GuiGraphics g, int mouseX, int mouseY, int textY) {
        int left = searchX + searchW + 8;
        boolean toolsRight = devTray != null || (musicButton != null && musicButton.visible);
        int right = (devTray != null ? devTray.left()
                : toolsRight ? musicButton.getX() : headerRight) - (!tidy ? 6 : toolsRight ? 10 : 0);
        if (right - left < 40) {
            tipLeft = 0;
            tipRight = 0;
            return;
        }

        long now = System.currentTimeMillis();
        float fade = 1f;
        if (Config.animOn(Config.ANIM_CONTROL_TIPS)) {
            while (now - tipStart >= TIP_STEP_MS) {
                tipStart += TIP_STEP_MS;
                tipIndex = (tipIndex + 1) % TIP_KEYS.length;
            }
            long phase = now - tipStart;
            if (phase < TIP_FADE_MS) {
                fade = phase / (float) TIP_FADE_MS;
            } else if (phase > TIP_FADE_MS + TIP_HOLD_MS) {
                fade = (TIP_STEP_MS - phase) / (float) TIP_FADE_MS;
            }
        } else {
            tipStart = now;
        }

        Component tip = Component.translatable(TIP_KEYS[tipIndex]);
        int width = this.font.width(tip);
        if (width > right - left) {
            tipLeft = 0;
            tipRight = 0;
            return;
        }
        int centerX = tidy ? right - width / 2 : (left + right) / 2;
        tipLeft = centerX - width / 2 - 4;
        tipRight = centerX + width / 2 + 4;

        boolean hovered = overTip(mouseX, mouseY);
        int alpha = Math.round((hovered ? 0xFF : 0xC0) * Mth.clamp(fade, 0f, 1f));
        if (alpha < 8) {
            return;
        }
        int color = MenuSkin.mixColor(MenuSkin.tint(TIP_BASE), GlassSkin.accent(), hovered ? 0.85f : 0.55f);
        g.drawCenteredString(this.font, tip, centerX, textY, (alpha << 24) | (color & 0x00FFFFFF));
    }

    static void drawTourTip(GuiGraphics g, Font font, int left, int right, int y) {
        Component tip = Component.translatable(TIP_KEYS[0]);
        if (font.width(tip) > right - left) {
            return;
        }
        int color = MenuSkin.mixColor(MenuSkin.tint(TIP_BASE), GlassSkin.accent(), 0.55f);
        g.drawCenteredString(font, tip, (left + right) / 2, y, (0xC0 << 24) | (color & 0x00FFFFFF));
    }

    private boolean overTip(double mouseX, double mouseY) {
        return tipRight > tipLeft && mouseX >= tipLeft && mouseX < tipRight
                && mouseY >= searchY && mouseY < searchY + SEARCH_H;
    }

    private void nextTip() {
        tipIndex = (tipIndex + 1) % TIP_KEYS.length;
        tipStart = System.currentTimeMillis();
    }

    // Panels held during menu switches
    @Override
    public List<SwooshPanels.Panel> swooshPanels() {
        if (classic || priming) {
            return List.of();
        }
        if (borrowed) {
            return List.of(new Panel(contentX, panelTop, contentW, panelBottom - panelTop));
        }
        return List.of(new Panel(sidebarX, panelTop, sidebarW, panelBottom - panelTop),
                new Panel(contentX, panelTop, contentW, panelBottom - panelTop));
    }

    // Side arrows
    private void renderArrows(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int y = GlassArrow.top(this.height);
        int leftX = GlassArrow.leftX();
        int rightX = GlassArrow.rightX(this.width);

        boolean leftHovered = GlassArrow.containsEdge(mouseX, mouseY, false, this.width, this.height);
        boolean rightHovered = GlassArrow.containsEdge(mouseX, mouseY, true, this.width, this.height);

        leftArrow.renderEdge(g, leftX, y, false, leftHovered, delta, MenuTour.hintPulse(MenuTour.Spot.SETTINGS_ARROW));
        rightArrow.renderEdge(g, rightX, y, true, rightHovered, delta, MenuTour.hintPulse(MenuTour.Spot.STUDIO_ARROW));
        ScreenSwoosh.inPanel(g, sidebarX, panelTop, sidebarW, panelBottom - panelTop, () ->
                MenuTour.pulseOutline(g, addSectionRect(), MenuTour.hintPulse(MenuTour.Spot.ADD_SECTION)));

        if (leftHovered) {
            hoverPreviewTooltip = Component.translatable("creativeretabbed.colors.allSettings");
        } else if (rightHovered) {
            hoverPreviewTooltip = Component.translatable("creativeretabbed.tabs.title");
        }
    }

    // Color value helpers
    private static ColorSpec opaqueSpec(ColorSpec spec) {
        return mapSpec(spec, argb -> 0xFF000000 | (argb & 0x00FFFFFF));
    }

    private static ColorSpec mulAlphaSpec(ColorSpec spec, float factor) {
        return mapSpec(spec, argb -> mulAlpha(argb, factor));
    }

    private static ColorSpec mapSpec(ColorSpec spec, IntUnaryOperator map) {
        Integer color2 = spec.color2() == null ? null : map.applyAsInt(spec.color2());
        GradientSpec ext = spec.ext();
        if (ext != null) {
            List<GradientSpec.Stop> stops = new ArrayList<>(ext.stops().size());
            for (GradientSpec.Stop stop : ext.stops()) {
                stops.add(new GradientSpec.Stop(stop.pos(), map.applyAsInt(stop.argb())));
            }
            ext = ext.withStops(stops);
        }
        return new ColorSpec(map.applyAsInt(spec.color1()), color2, spec.direction(), spec.style(), ext);
    }

    // Preview drawing
    private void drawPreviewBanner(GuiGraphics g, SectionCatalog.Entry entry, int topLeftX, int topLeftY) {
        SectionBanner.drawFor(g, font, topLeftX, topLeftY, entry.id(), entry.name(), false);
    }

    static void drawTourRow(GuiGraphics g, Font font, SectionCatalog.Entry entry, int contentLeft, int top,
            int rowHeight, int nameMaxX) {
        if (Config.organizerBannerRows() && nameMaxX - contentLeft >= SectionBanner.WIDTH + 2) {
            SectionBanner.drawFor(g, font, contentLeft, top + (rowHeight - SectionBanner.ROW_H) / 2, entry.id(),
                    entry.name(), false);
            return;
        }
        drawTourPreview(g, entry, contentLeft, top, rowHeight);
        int nameX = contentLeft + ColorList.PREVIEW_W + 8;
        TwoToneText.draw(g, font, entry.name(), nameX, top + (rowHeight - 8) / 2, nameMaxX, previewLook(entry.id()));
    }

    static void drawTourPreview(GuiGraphics g, SectionCatalog.Entry entry, int contentLeft, int top, int rowHeight) {
        if (entry == null) {
            return;
        }
        int previewW = ColorList.PREVIEW_W;
        int th = BannerTextures.HEIGHT;
        int ty = top + (rowHeight - th) / 2;
        g.fill(contentLeft - 1, ty - 1, contentLeft + previewW + 1, ty + th + 1, 0xFF000000);
        String bannerRef = Config.bannerRefFor(entry.id());
        ResourceLocation tex = bannerRef == null ? null : BannerTextures.resolve(bannerRef);
        if (tex != null) {
            BannerTextures.blitCropped(g, tex, contentLeft, ty, previewW, th, BannerAnimation.sheetHeight(tex));
        } else if (bannerRef == null) {
            BannerFill.draw(g, contentLeft, ty, contentLeft + previewW, ty + th,
                    opaqueSpec(Config.bannerColorFor(entry.id())));
        }
    }

    private Object tourListSample() {
        return list == null ? null : list.tourSample();
    }

    private static TwoToneText.Look previewLook(ResourceLocation id) {
        TwoToneText.Look base = SectionBanner.lookFor(id, Config.textColorFor(id));
        return new TwoToneText.Look(base.primary(), Config.textSecondaryColorFor(id), base.split(), base.vanillaShadow(),
                base.manualShadow(), base.shadowDx(), base.shadowDy(), base.outline(), base.outlineSquare());
    }

    // Banner popup
    private void renderBannerPopup(GuiGraphics g, int mouseX, int mouseY) {
        SectionCatalog.Entry entry = popupEntry;
        int px = mouseX + 12;
        int py = mouseY + 12;
        if (px + POPUP_W > this.width - 2) {
            px = Math.max(2, mouseX - 12 - POPUP_W);
        }
        if (py + POPUP_H > this.height - 2) {
            py = Math.max(2, this.height - 2 - POPUP_H);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        GlassDropdown.panel(g, px, py, POPUP_W, POPUP_H);

        int x = px + POPUP_PAD;
        int y = py + POPUP_PAD;
        SectionBanner.playing(() -> drawPreviewBanner(g, entry, x - 1, y - 1));
        g.pose().popPose();
    }

    // Empty state
    private void renderEmptyState(GuiGraphics g) {
        int centerX = tidy ? listCenterX : this.width / 2;
        int y = listAreaTop + (listAreaBottom - listAreaTop) / 2 - 4;
        if (konamiTriggeredMillis != 0) {
            if (System.currentTimeMillis() - konamiTriggeredMillis >= KONAMI_CLOSE_DELAY_MS) {
                ScreenSwoosh.pull(() -> parent);
                return;
            }
            g.drawCenteredString(this.font, Component.literal("told you not to"), centerX, y, 0xFFFF5555);
            return;
        }
        if (UNDERTALE_LINE.equals(emptyStateText)) {
            Component line = Component.literal(emptyStateText)
                    .setStyle(Style.EMPTY.withFont(ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "undertale")));
            float scale = 1.5f;
            int width = this.font.width(line);
            g.pose().pushPose();
            g.pose().scale(scale, scale, scale);
            g.drawString(this.font, line, Math.round(centerX / scale - width / 2f), Math.round(y / scale),
                    0xFFAAAAAA, false);
            g.pose().popPose();
            return;
        }
        g.drawCenteredString(this.font, Component.literal(emptyStateText), centerX, y, 0xFFAAAAAA);
    }

    // Input
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Loading state
        if (priming) {
            return keyCode == GLFW.GLFW_KEY_ESCAPE && super.keyPressed(keyCode, scanCode, modifiers);
        }

        // Popup and tour keys
        if (popup.keyPressed(keyCode) || tour.keyPressed(keyCode) || (editor != null && editor.tourKey(keyCode))
                || (pane instanceof EmbeddedPane p && p.tourKey(keyCode))) {
            return true;
        }

        // Embedded pane
        if (pane != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closePane();
                return true;
            }
            return pane.keyPressed(keyCode, scanCode, modifiers);
        }

        // Embedded editor
        if (editor != null) {
            return editor.keyPressed(keyCode, scanCode, modifiers);
        }

        // Info page
        if (infoPage != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closeInfo();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        // Rename box
        if (renamingId != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                confirmRename();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                cancelRename();
                return true;
            }
            if (renameBox.keyPressed(keyCode, scanCode, modifiers) || renameBox.canConsumeInput()) {
                return true;
            }
        }

        // Close the music list
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && musicShowing()) {
            toggleMusic();
            return true;
        }

        // Konami code progress
        if (noSections && KONAMI_LINE.equals(emptyStateText) && konamiTriggeredMillis == 0) {
            if (keyCode == KONAMI_SEQUENCE[konamiProgress]) {
                konamiProgress++;
                if (konamiProgress == KONAMI_SEQUENCE.length) {
                    konamiTriggeredMillis = System.currentTimeMillis();
                }
            } else {
                konamiProgress = keyCode == KONAMI_SEQUENCE[0] ? 1 : 0;
            }
        }

        // Undo
        if (keyCode == GLFW.GLFW_KEY_Z && Screen.hasControlDown()
                && (searchBox == null || !searchBox.isFocused())) {
            if (!undoHistory.isEmpty()) {
                undoHistory.pop().run();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (priming || popup.isOpen() || tour.blocksTyping() || (editor != null && editor.tourBlocksTyping())
                || (pane instanceof EmbeddedPane p && p.tourBlocksTyping())) {
            return false;
        }
        if (pane != null) {
            return pane.charTyped(codePoint, modifiers);
        }
        if (editor != null) {
            return editor.charTyped(codePoint, modifiers);
        }
        if (renameBox != null && renameBox.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (popup.mouseDragged(mouseY)
                || (!classic && sidebar != null && sidebar.mouseDragged(mouseY))) {
            return true;
        }
        if (pane != null) {
            return pane.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (editor != null) {
            return editor.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (infoPage != null) {
            return infoPane.mouseDragged(mouseY);
        }
        if (musicShowing() && musicPane.mouseDragged(mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (sidebar != null) {
            sidebar.mouseReleased();
        }
        popup.mouseReleased();
        infoPane.mouseReleased();
        if (musicPane != null) {
            musicPane.mouseReleased();
        }
        if (pane != null) {
            return pane.mouseReleased(mouseX, mouseY, button);
        }
        if (editor != null) {
            return editor.mouseReleased(mouseX, mouseY, button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (popup.mouseScrolled(scrollY)) {
            return true;
        }
        if ((devTrayLive() && devTray.covers(mouseX, mouseY)) || tour.covers(mouseX, mouseY)
                || (editor != null && editor.tourCovers(mouseX, mouseY))
                || (pane instanceof EmbeddedPane p && p.tourCovers(mouseX, mouseY))) {
            return true;
        }
        if (pane != null) {
            return (sidebar != null && sidebar.mouseScrolled(mouseX, mouseY, scrollY))
                    || pane.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (editor != null) {
            return editor.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
                    || (sidebar != null && sidebar.mouseScrolled(mouseX, mouseY, scrollY));
        }
        if (!classic && !priming && sidebar != null && sidebar.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (infoPage != null) {
            return infoPane.mouseScrolled(mouseX, mouseY, scrollY);
        }
        if (musicShowing() && musicPane.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Loading state
        if (priming) {
            return false;
        }

        // Popup, tour and dev tray clicks
        if (popup.mouseClicked(mouseX, mouseY, button) || tour.mouseClicked(mouseX, mouseY, button)
                || (editor != null && editor.tourClicked(mouseX, mouseY, button))
                || (pane instanceof EmbeddedPane p && p.tourClicked(mouseX, mouseY, button))) {
            return true;
        }
        if (devTrayLive() && devTray.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // Back and side arrows
        if (button == 0 && paneOpen()
                && GlassArrow.containsBack(mouseX, mouseY, backArrowX(), backArrowY())) {
            Feedback.click();
            closeOpenPane();
            return true;
        }
        if (button == 0 && !classic && !borrowed && sideArrowClicked(mouseX, mouseY)) {
            return true;
        }

        // Embedded pane
        if (pane != null) {
            if (button == 0 && sidebar != null && sidebar.mouseClicked(mouseX, mouseY)) {
                return true;
            }
            return pane.mouseClicked(mouseX, mouseY, button);
        }

        // Embedded editor
        if (editor != null) {
            if (editor.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            return button == 0 && sidebar != null && sidebar.mouseClicked(mouseX, mouseY);
        }

        // Rename box
        if (renamingId != null) {
            if (renameConfirm.mouseClicked(mouseX, mouseY, button)
                    || renameCancel.mouseClicked(mouseX, mouseY, button)
                    || renameBox.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            cancelRename();
        }
        if (button == 0 && classic && sideArrowClicked(mouseX, mouseY)) {
            return true;
        }

        // Title theme toggle
        if (button == 0 && classic && classicTitle != null && TitleThemes.hasLook("creative")) {
            int nameW = this.font.width(classicTitle);
            if (GlassSidebar.inside(mouseX, mouseY, this.width / 2 - nameW / 2 - 2, 14, nameW + 4, 12)) {
                Feedback.click();
                TitleThemes.toggle();
                return true;
            }
        }

        // Sidebar and hint tip
        if (!classic && button == 0 && sidebar != null && sidebar.mouseClicked(mouseX, mouseY)) {
            return true;
        }
        if (!classic && button == 0 && infoPage == null && pane == null && editor == null
                && overTip(mouseX, mouseY)) {
            nextTip();
            return true;
        }

        // Info page and music list
        if (infoPage != null) {
            return button == 0 && infoPane.mouseClicked(mouseX, mouseY);
        }
        if (musicShowing() && musicPane.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean sideArrowClicked(double mouseX, double mouseY) {
        if (GlassArrow.containsEdge(mouseX, mouseY, false, this.width, this.height)) {
            Feedback.click();
            MenuTour.used(MenuTour.Spot.SETTINGS_ARROW);
            ScreenSwoosh.pull(() -> {
                leaveEditor();
                return classic
                        ? new ClassicSettingsScreen(this, container)
                        : new AllSettingsScreen(this, container);
            }, !classic);
            return true;
        }
        if (GlassArrow.containsEdge(mouseX, mouseY, true, this.width, this.height)) {
            Feedback.click();
            MenuTour.used(MenuTour.Spot.STUDIO_ARROW);
            ScreenSwoosh.push(() -> {
                leaveEditor();
                return new TabStudioScreen(this);
            }, !classic);
            return true;
        }
        return false;
    }

    // Renaming
    private void startRename(SectionCatalog.Entry entry) {
        renamingId = entry.id();
        renameBox = new EditBox(this.font, 0, 0, 100, rowButtonH(), Component.empty());
        renameBox.setMaxLength(TabLayout.SECTION_NAME_LIMIT);
        String stored = TabLayout.ownerOfSectionId(entry.id()) == null
                ? Config.sectionNameOverride(entry.id()) : null;
        renameBox.setValue(stored != null ? stored : entry.name().getString());
        renameBox.setHighlightPos(0);
        renameBox.setFocused(true);
        renameBox.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.rename.hint")));
        Component ok = Component.translatable("creativeretabbed.colors.ok");
        renameConfirm = new ToolIconButton(0, 0, rowButtonH(), ToolGlyph.CHECK, ok, b -> confirmRename()).tooltip(ok);
        Component cancel = Component.translatable("creativeretabbed.colors.cancel");
        renameCancel = new ToolIconButton(0, 0, rowButtonH(), ToolGlyph.CROSS, cancel, b -> cancelRename()).tooltip(cancel);
    }

    private int rowButtonH() {
        return tidy ? TIDY_BUTTON_H : 20;
    }

    private int rowButtonGap() {
        return tidy ? TIDY_BUTTON_GAP : 2;
    }

    private Button rowButton(Component label, int width, Button.OnPress press) {
        if (classic) {
            return Button.builder(label, press).size(width, 20).build();
        }
        return GlassButton.of(label, press).size(width, rowButtonH()).build();
    }

    private void confirmRename() {
        if (renamingId == null) {
            return;
        }
        ResourceLocation id = renamingId;
        Component previous = allEntries.stream().filter(entry -> entry.id().equals(id))
                .map(SectionCatalog.Entry::name).findFirst().orElse(null);
        String override = Config.hasOwnSectionName(id) ? Config.sectionNameOverride(id) : null;
        String typed = renameBox.getValue();
        String name = typed.trim();
        boolean blankOnPurpose = name.isEmpty() && !typed.isEmpty();
        if (blankOnPurpose) {
            name = "";
        }
        Component title;
        if (TabLayout.ownerOfSectionId(id) != null) {
            if (name.isEmpty() && !blankOnPurpose) {
                cancelRename();
                return;
            }
            renameInOwningLayout(id, name);
            title = Component.literal(name);
        } else if (name.isEmpty() && !blankOnPurpose) {
            Config.clearSectionName(id);
            CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
            DeclaredLook declared = DeclaredLooks.of(id);
            Component nativeTitle = declared == null ? null : declared.title();
            title = tab != null ? ReTabbed.baseTitle(tab, id)
                    : nativeTitle != null ? nativeTitle : Component.literal(id.toString());
        } else {
            Config.setSectionName(id, name);
            title = Component.literal(name);
        }
        if (previous != null && (!previous.equals(title) || !Objects.equals(override,
                Config.hasOwnSectionName(id) ? Config.sectionNameOverride(id) : null))) {
            rememberUndo(() -> {
                if (TabLayout.ownerOfSectionId(id) != null) {
                    renameInOwningLayout(id, previous.getString());
                } else if (override == null) {
                    Config.clearSectionName(id);
                } else {
                    Config.setSectionName(id, override);
                }
                updateTitle(id, previous);
            });
        }
        updateTitle(id, title);
        cancelRename();
    }

    private void updateTitle(ResourceLocation id, Component title) {
        LiveColors.applyTitle(id, title);
        list.updateName(id, title);
        UnaryOperator<SectionCatalog.Entry> retitle = e -> e.id().equals(id) ? e.withName(title) : e;
        allEntries.replaceAll(retitle);
        if (id.equals(selectedId) && selectedEntry != null) {
            selectedEntry = retitle.apply(selectedEntry);
        }
    }

    private void renameInOwningLayout(ResourceLocation id, String name) {
        ResourceLocation owner = TabLayout.ownerOfSectionId(id);
        if (owner == null) {
            return;
        }
        TabLayout layout = TabLayoutStore.byId(owner);
        if (layout == null) {
            return;
        }
        TabLayout updated = layout.withSectionTitle(id, name);
        if (updated != layout) {
            TabLayoutStore.put(updated);
        }
    }

    private void cancelRename() {
        renamingId = null;
        renameBox = null;
        renameConfirm = null;
        renameCancel = null;
    }

    // Color helpers
    private static int mulAlpha(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * factor);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    // Order helpers
    private static boolean isOrderable(SectionCatalog.Entry entry) {
        return !entry.tabOwned() && !entry.parent();
    }

    private static ResourceLocation hubOf(ResourceLocation id) {
        return SectionRouting.currentParentOf(id);
    }

    private void rememberUndo(Runnable undo) {
        undoHistory.push(undo);
        if (undoHistory.size() > 64) {
            undoHistory.removeLast();
        }
    }

    // Saving order
    private void markOrderDirty() {
        rememberUndo(saveOrderChange());
    }

    private Runnable saveOrderChange() {
        List<SectionCatalog.Entry> previous = new ArrayList<>(allEntries);
        pendingOrder = list.currentEntries();
        orderDirty = true;
        saveOrder();
        return () -> {
            pendingOrder = previous;
            orderDirty = true;
            saveOrder();
            rebuildWidgets();
        };
    }

    private void resetOrder() {
        clearSearch();
        list.resetToAlphabetical();
    }

    private void saveOrder() {
        if (pendingOrder == null) {
            return;
        }
        List<ResourceLocation> ids = new ArrayList<>();
        Map<ResourceLocation, List<ResourceLocation>> byParent = new LinkedHashMap<>();
        for (SectionCatalog.Entry entry : pendingOrder) {
            if (isOrderable(entry)) {
                ids.add(entry.id());
                byParent.computeIfAbsent(hubOf(entry.id()), k -> new ArrayList<>()).add(entry.id());
            }
        }
        Config.setSectionOrder(ids);
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : byParent.entrySet()) {
            LiveColors.applyOrder(e.getKey(), e.getValue());
            reorderStoredLayout(e.getKey(), e.getValue());
        }
        TabLayoutStore.flush();
        if (HubHosts.settle()) {
            regroup();
        }
        allEntries = new ArrayList<>(SectionCatalog.colorables());
        recomposeOnLeave = true;
        orderDirty = false;
        pendingOrder = null;
        Feedback.applied(Component.translatable("creativeretabbed.colors.saved"));
    }

    private void afterGroupEdit(HubHosts.Snapshot before) {
        regroup();
        orderDirty = false;
        pendingOrder = null;
        rememberUndo(() -> {
            before.restore();
            regroup();
        });
    }

    // Regrouping
    private void regroup() {
        CreativeModeTab.ItemDisplayParameters params = ClientRegistries.displayParams();
        if (params != null && !ReTabbed.organize(params)) {
            ReTabbed.reapplyAbsorption(params);
        }
        hostsMoved = true;
    }

    private void reorderStoredLayout(ResourceLocation parent, List<ResourceLocation> order) {
        TabLayout layout = TabLayoutStore.byId(parent);
        if (layout == null || layout.isCustom() || layout.sectionCount() == 0) {
            return;
        }
        TabLayout reordered = layout.withSectionsOrdered(order);
        if (reordered != layout) {
            TabLayoutStore.putQuiet(reordered);
        }
    }

    private void refreshLiveTabLayout() {
        ReTabbed.refreshTabLayout(ClientRegistries.displayParams());
    }

    // Confirming a full reset
    private void confirmResetAll() {
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                if (editor != null) {
                    editor.discardEmbedded();
                    editor = null;
                }
                resetAllSettings();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.colors.resetAll.title"),
                Component.translatable("creativeretabbed.colors.resetAll.message")));
    }

    // Screenshots and hints
    public void quickScreenshot(boolean textOnly) {
        if (editor != null) {
            editor.quickScreenshot(textOnly);
        } else if (selectedEntry != null) {
            screenshotSelected(textOnly);
        }
    }

    private void screenshotSelected(boolean textOnly) {
        SectionCatalog.Entry entry = selectedEntry;
        if (entry == null) {
            return;
        }
        Consumer<GuiGraphics> draw = g -> SectionBanner.drawResolved(g, this.font, -1, -1, entry.id(), entry.name());
        String label = entry.name().getString();
        if (textOnly) {
            BannerScreenshot.captureText(SectionBanner.WIDTH, SectionBanner.HEIGHT, label,
                    SectionBanner.screenshotTextBox(this.font, -1, -1, entry.id(), entry.name()), draw);
        } else {
            BannerScreenshot.capture(SectionBanner.WIDTH, SectionBanner.HEIGHT, label, draw);
        }
    }

    private void replayHints() {
        CreativeHint.replay();
        Feedback.info(Component.translatable("creativeretabbed.colors.sidebar.replayHints.done"));
    }

    // Stale sections
    private void confirmPurgeStale() {
        List<ResourceLocation> stale = staleSections;
        if (stale.isEmpty()) {
            Feedback.error(Component.translatable("creativeretabbed.colors.stale.none"));
            return;
        }
        String sample = stale.stream().limit(6).map(ResourceLocation::toString)
                .collect(Collectors.joining("\n"));
        if (stale.size() > 6) {
            sample += "\n...";
        }
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                purgeStaleSections();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.colors.stale.title"),
                Component.translatable("creativeretabbed.colors.stale.message", stale.size(), sample)));
    }

    private void purgeStaleSections() {
        int removed = Config.purgeStaleSections();
        staleSections = List.of();
        if (removed > 0) {
            ReTabbed.reapplyAbsorption(ClientRegistries.displayParams());
            Feedback.applied(Component.translatable("creativeretabbed.colors.stale.done", removed));
        }
    }

    // Pack defaults
    private void confirmResetToPack() {
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                resetToPackDefaults();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.colors.resetPack.title"),
                Component.translatable("creativeretabbed.colors.resetPack.message")));
    }

    private void resetToPackDefaults() {
        undoHistory.clear();
        boolean changed = Config.resetToPackDefaults();
        ReTabbed.organize(ClientRegistries.displayParams());
        for (SectionCatalog.Entry entry : SectionCatalog.colorables()) {
            if (!PackDefaults.hasAnyFor(entry.id())) {
                continue;
            }
            LiveColors.apply(entry.id(), Config.bannerColorFor(entry.id()));
            LiveColors.applyTexture(entry.id(), SectionArt.textureFor(entry.id()));
            LiveColors.applyTextColor(entry.id(), Config.textColorFor(entry.id()));
            LiveColors.applyTitle(entry.id(), entry.name());
        }
        refreshLiveTabLayout();
        orderDirty = false;
        pendingOrder = null;
        rebuildWidgets();
        Feedback.applied(Component.translatable(changed
                ? "creativeretabbed.colors.resetPack.done"
                : "creativeretabbed.colors.resetPack.nothing"));
    }

    // Resetting everything
    private void resetAllSettings() {
        List<TabLayout> previous = TabLayoutStore.all();
        try {
            TabLayoutStore.replaceAll(List.of());
        } catch (java.io.IOException e) {
            ReTabbed.LOGGER.error("[CRT] failed to reset tab layouts", e);
            Feedback.error(Component.translatable("creativeretabbed.bannerStudio.saveFailed"));
            return;
        }
        previous.forEach(layout -> com.sockywocky.creativeretabbed.CustomTabRegistry.invalidateIcon(layout.id()));
        undoHistory.clear();
        Config.resetAllToDefault();
        BannerAnimation.invalidatePlayback();
        AbsorbedTabs.IDS.clear();
        ReTabbed.organize(ClientRegistries.displayParams());
        List<SectionCatalog.Entry> entries = SectionCatalog.colorables();
        for (SectionCatalog.Entry entry : entries) {
            if (entry.parent()) {
                continue;
            }
            LiveColors.apply(entry.id(), Config.bannerColorFor(entry.id()));
            LiveColors.applyTexture(entry.id(), SectionArt.textureFor(entry.id()));
            LiveColors.applyTextColor(entry.id(), Config.textColorFor(entry.id()));
            LiveColors.applyTitle(entry.id(), entry.name());
        }

        refreshLiveTabLayout();

        orderDirty = false;
        pendingOrder = null;
        rebuildWidgets();
        Feedback.applied(Component.translatable("creativeretabbed.colors.resetAll.done"));
    }

    // Closing
    @Override
    public void onClose() {
        if (borrowed) {
            returnToCaller();
            return;
        }
        leaveEditor();
        ScreenNav.clear();
        this.minecraft.setScreen(parent);
    }

    private void returnToCaller() {
        if (ScreenSwoosh.busy()) {
            return;
        }
        leaving = true;
        ScreenNav.back();
    }

    private void leaveEditor() {
        if (editor != null) {
            editor.leaveEmbedded();
            editor = null;
        }
        returnFromEditor = false;
    }

    // Draggable color list
    private class ColorList extends ContainerObjectSelectionList<ColorList.Row> {

        // Constants
        private static final double DRAG_SCROLL_PX = 5d;

        // Drag state
        private final int rowHeight;
        private Row dragRow;
        private int dragFromIndex;
        private int dragTargetIndex;
        private ResourceLocation dragTargetParent;
        private int dragGrabOffsetY;
        private boolean dragActive;
        private boolean renderingGhost;
        private double dragStartMouseY;

        // Scroll glide
        private final ListGlide glide = new ListGlide();

        private boolean hintSeen;

        // Last sidebar jump
        private ResourceLocation jumpedHub;
        private double jumpedScroll;

        // Layout constants
        private static final long SLIDE_MS = 130;
        private static final int GHOST_BG = 0xB0101016;
        private static final int GHOST_BORDER = 0x60FFFFFF;
        private static final int SUB_INDENT = 14;
        private static final int SUB_LINE_X = 6;
        private static final int SUB_LINE_FADE = 10;
        static final int PREVIEW_W = 48;
        private static final int SLIVER_LINE_OVERLAP = 3;
        private static final int PACK_TAG_COLOR = 0xFFB79CF0;

        private int subLineX() {
            return SectionColorsScreen.this.tidy ? 2 : SUB_LINE_X;
        }

        // Construction
        ColorList(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
            this.rowHeight = itemHeight;
        }

        // Tour samples
        MenuTour.Rect rowRect(int index) {
            if (index < 0 || index >= getItemCount()) {
                return null;
            }
            int top = getRowTop(index);
            if (top < getY() || top + rowHeight > getBottom()) {
                return null;
            }
            return new MenuTour.Rect(getRowLeft(), top, getRowWidth(), rowHeight - 4);
        }

        Row firstBanner() {
            for (Row row : children()) {
                if (!row.sliver) {
                    return row;
                }
            }
            return null;
        }

        TourPics.ListSample tourSample() {
            List<Row> all = children();
            int best = -1;
            List<SectionCatalog.Entry> bestRows = List.of();
            for (int i = 0; i < all.size() && bestRows.size() < 4; i++) {
                if (!all.get(i).sliver) {
                    continue;
                }
                List<SectionCatalog.Entry> rows = new ArrayList<>(4);
                for (int k = i + 1; k < all.size() && !all.get(k).sliver && rows.size() < 4; k++) {
                    rows.add(all.get(k).data);
                }
                if (best < 0 || rows.size() > bestRows.size()) {
                    best = i;
                    bestRows = rows;
                }
            }
            if (best < 0) {
                return null;
            }
            Row header = all.get(best);
            return new TourPics.ListSample(header.data.id(), header.tabTitle(), bestRows);
        }

        // Jumping to a section
        void jumpToSection(ResourceLocation id) {
            List<Row> all = children();
            int found = -1;
            for (int i = 0; i < all.size(); i++) {
                Row row = all.get(i);
                if (row.data.id().equals(id) && (row.sliver || found < 0)) {
                    found = i;
                    if (row.sliver) {
                        break;
                    }
                }
            }
            if (found >= 0) {
                glide.beginScroll(this);
                setScrollAmount(found * (double) rowHeight);
                glide.endScroll(this);
                jumpedHub = id;
                jumpedScroll = glide.target();
            }
        }

        ResourceLocation hubInView() {
            if (children().isEmpty()) {
                return null;
            }
            if (jumpedHub != null && Math.abs(glide.target() - jumpedScroll) < 0.5d) {
                return jumpedHub;
            }
            int max = getMaxScroll();
            if (max > 0 && getScrollAmount() >= max - 0.5d) {
                return parentIdAt(children().size() - 1);
            }
            int index = (int) ((getScrollAmount() + rowHeight / 2d) / rowHeight);
            return parentIdAt(Mth.clamp(index, 0, children().size() - 1));
        }

        // Rendering
        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            glide.beforeRender(this);
            if (dragRow != null && dragActive) {
                dragAutoScroll(mouseY);
                retarget(mouseY);
            }
            SectionColorsScreen.this.slide.begin(g);
            hintSeen = false;
            super.renderWidget(g, mouseX, mouseY, partialTick);
            if (!hintSeen) {
                hintRowId = null;
            }
            SectionColorsScreen.this.slide.end(g);

            if (dragRow != null && dragActive) {
                int left = getRowLeft();
                int w = getRowWidth();
                int gTop = ghostTop(mouseY);
                int entryH = rowHeight - 4;
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.fill(left - 3, gTop - 3, left + w + 3, gTop + entryH + 3, MenuSkin.tint(GHOST_BG));
                g.renderOutline(left - 3, gTop - 3, w + 6, entryH + 6, GHOST_BORDER);
                renderingGhost = true;
                dragRow.render(g, dragFromIndex, gTop, left, w, entryH, -1, -1, false, partialTick);
                renderingGhost = false;
                g.pose().popPose();
            }
        }

        // Entries
        void setEntries(List<SectionCatalog.Entry> entries) {
            dragRow = null;
            dragActive = false;
            jumpedHub = null;
            List<Row> rows = new ArrayList<>(entries.size());
            for (SectionCatalog.Entry entry : entries) {
                rows.add(new Row(entry, entry.parent()));
            }
            replaceEntries(rows);
        }

        @Override
        public int getRowWidth() {
            return SectionColorsScreen.this.listRowWidth;
        }

        @Override
        public int getRowLeft() {
            return SectionColorsScreen.this.tidy
                    ? SectionColorsScreen.this.contentX + listPad() : super.getRowLeft();
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
        }

        // Group and drop helpers
        private ResourceLocation parentIdAt(int index) {
            for (int i = Math.min(index, children().size() - 1); i >= 0; i--) {
                Row row = children().get(i);
                if (row.sliver) {
                    return row.data.id();
                }
            }
            return null;
        }

        private boolean startsGroup(int index) {
            List<Row> all = children();
            if (index >= all.size()) {
                return true;
            }
            return all.get(index).sliver;
        }

        private boolean isLastInGroup(int index) {
            return index + 1 >= children().size() || startsGroup(index + 1);
        }

        private int minInsertIndex(ResourceLocation parent) {
            List<Row> all = children();
            int start = 0;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).sliver && all.get(i).data.id().equals(parent)) {
                    start = i + 1;
                    break;
                }
            }
            int i = start;
            while (i < all.size() && !startsGroup(i)
                    && all.get(i).data.tabOwned()) {
                i++;
            }
            return i;
        }

        private void retarget(double mouseY) {
            List<Row> all = children();
            int slot = Math.round((ghostTop(mouseY) - getRowTop(0)) / (float) rowHeight);
            slot = Mth.clamp(slot, 0, all.size() - 1);
            int insertPos;
            if (startsGroup(slot) || slot > dragFromIndex) {
                insertPos = slot + 1;
            } else {
                insertPos = slot;
            }
            ResourceLocation landingParent = parentIdAt(insertPos - 1);
            boolean bound = dragRow != null && dragRow.data.id().equals(parentIdAt(dragFromIndex));
            if (bound && !Objects.equals(landingParent, parentIdAt(dragFromIndex))) {
                return;
            }
            dragTargetParent = landingParent;
            insertPos = Math.max(insertPos, minInsertIndex(dragTargetParent));
            if (dragActive && insertPos != dragTargetIndex) {
                Sfx.step();
            }
            dragTargetIndex = insertPos;
            updateSlideTargets();
        }

        private void updateSlideTargets() {
            List<Row> all = children();
            for (int i = 0; i < all.size(); i++) {
                int target = 0;
                if (dragTargetIndex > dragFromIndex && i > dragFromIndex && i < dragTargetIndex) {
                    target = -rowHeight;
                } else if (dragTargetIndex <= dragFromIndex && i >= dragTargetIndex && i < dragFromIndex) {
                    target = rowHeight;
                }
                all.get(i).slideTo(target);
            }
        }

        private int ghostTop(double mouseY) {
            return Mth.clamp((int) mouseY - dragGrabOffsetY, getY(), getY() + getHeight() - rowHeight);
        }

        private void dragAutoScroll(int mouseY) {
            int max = getMaxScroll();
            if (max <= 0) {
                return;
            }
            int band = Math.max(rowHeight, 12);
            int top = getY();
            int bottom = getY() + getHeight();
            double push;
            if (mouseY < top + band) {
                push = (mouseY - (top + band)) / (double) band;
            } else if (mouseY > bottom - band) {
                push = (mouseY - (bottom - band)) / (double) band;
            } else {
                return;
            }
            double from = glide.target();
            double to = Mth.clamp(from + Mth.clamp(push, -1d, 1d) * DRAG_SCROLL_PX, 0d, max);
            if (to == from) {
                return;
            }
            glide.beginScroll(this);
            setScrollAmount(to);
            glide.endScroll(this);
        }

        // Scroll and drag
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            boolean handled = glide.wheel(this, scrollY);
            if (dragRow != null) {
                retarget(mouseY);
            }
            return handled;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            glide.beginScroll(this);
            boolean handled = super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            glide.endScroll(this);
            return handled;
        }

        // Entry updates
        void updateName(ResourceLocation id, Component title) {
            for (Row row : children()) {
                if (row.data.id().equals(id)) {
                    row.data = row.data.withName(title);
                }
            }
        }

        List<SectionCatalog.Entry> currentEntries() {
            List<SectionCatalog.Entry> out = new ArrayList<>(children().size());
            for (Row row : children()) {
                if (!row.sliver) {
                    out.add(row.data);
                }
            }
            return out;
        }

        void resetToAlphabetical() {
            List<Row> all = children();
            int i = 0;
            while (i < all.size()) {
                int start = i + 1;
                int end = start;
                while (end < all.size() && !startsGroup(end)) {
                    end++;
                }
                List<Integer> sortableIndices = new ArrayList<>();
                for (int k = start; k < end; k++) {
                    if (isOrderable(all.get(k).data)) {
                        sortableIndices.add(k);
                    }
                }
                ResourceLocation header = i < all.size() && all.get(i).sliver ? all.get(i).data.id() : null;
                if (!sortableIndices.isEmpty() && (header == null || NativeRegistry.host(header) == null)) {
                    sortableIndices.remove(0);
                }
                List<Row> sortable = new ArrayList<>();
                for (int idx : sortableIndices) {
                    sortable.add(all.get(idx));
                }
                sortable.sort(resetOrder(header));
                for (int k = 0; k < sortableIndices.size(); k++) {
                    all.set(sortableIndices.get(k), sortable.get(k));
                }
                i = end;
            }
            SectionColorsScreen.this.markOrderDirty();
        }

        private Comparator<Row> resetOrder(ResourceLocation header) {
            Comparator<Row> byName = Comparator.comparing(r -> r.data.name().getString(), String.CASE_INSENSITIVE_ORDER);
            if (header == null || NativeRegistry.host(header) == null) {
                return byName;
            }
            return Comparator.<Row>comparingInt(r -> {
                NativeRegistry.NativeSection section = NativeRegistry.section(r.data.id());
                return section == null ? Integer.MAX_VALUE : section.priority();
            }).thenComparing(r -> NativeRegistry.section(r.data.id()) == null ? r.data.name().getString()
                    : r.data.id().toString(), String.CASE_INSENSITIVE_ORDER);
        }

        private class Row extends ContainerObjectSelectionList.Entry<Row> {

            // State
            private SectionCatalog.Entry data;
            private final boolean sliver;
            private final Button edit;
            private final Button tab;
            private float slideFrom;
            private int slideTarget;
            private long slideStart;
            private List<AbstractWidget> widgets;

            // Slide animation
            private float slideOffset() {
                float t = Mth.clamp((System.currentTimeMillis() - slideStart) / (float) SLIDE_MS, 0f, 1f);
                float inv = 1f - t;
                return Mth.lerp(1f - inv * inv * inv, slideFrom, slideTarget);
            }

            private void slideTo(int target) {
                if (target == slideTarget) {
                    return;
                }
                slideFrom = slideOffset();
                slideTarget = target;
                slideStart = System.currentTimeMillis();
            }

            private void settleFrom(float from) {
                slideFrom = from;
                slideTarget = 0;
                slideStart = System.currentTimeMillis();
            }

            // Construction
            Row(SectionCatalog.Entry entry) {
                this(entry, false);
            }

            Row(SectionCatalog.Entry entry, boolean sliver) {
                this.data = entry;
                this.sliver = sliver;
                Component editLabel = Component.translatable("creativeretabbed.colors.edit");
                if (sliver) {
                    this.edit = SectionColorsScreen.this.rowButton(editLabel, 44,
                            b -> SectionColorsScreen.this.openHighlightEditor(data.id(), tabTitle()));
                } else {
                    this.edit = SectionColorsScreen.this.rowButton(editLabel, 44,
                            b -> SectionColorsScreen.this.openEditor(data));
                }
                this.tab = sliver && !SectionColorsScreen.this.classic
                        && BannerEditor.isEditableInTabCreator(entry.id())
                                ? SectionColorsScreen.this.rowButton(
                                        Component.translatable("creativeretabbed.colors.panel.tabCreator"),
                                        SectionColorsScreen.this.tidy ? 44 : 34,
                                        b -> BannerEditor.openInTabCreator(SectionColorsScreen.this, data.id()))
                                : null;
            }

            // Labels
            private Component tabTitle() {
                Component override = TabLayoutStore.nameOverride(data.id());
                if (override != null) {
                    return override;
                }
                Component auto = ReTabbed.autoTabName(data.id());
                return auto != null ? auto : data.name();
            }

            // Sliver rendering
            private void renderSliver(GuiGraphics g, int left, int rowTop, int rowWidth, int rowHeight,
                    int mouseX, int mouseY, float alpha, boolean hovered) {
                boolean tidy = SectionColorsScreen.this.tidy;
                int top = tidy && !ColorList.this.renderingGhost ? rowTop + TIDY_GROUP_DROP : rowTop;
                Integer highlight = Config.highlightColorFor(data.id());
                int accent = highlight != null ? (0xFF000000 | (highlight & 0x00FFFFFF)) : GlassSkin.accent();

                int widgetY = top + (rowHeight - SectionColorsScreen.this.rowButtonH()) / 2;
                int actionX = left + rowWidth;
                if (edit != null) {
                    edit.setX(left + rowWidth - edit.getWidth());
                    edit.setY(widgetY);
                    actionX = edit.getX();
                }
                if (tab != null) {
                    tab.setX(actionX - SectionColorsScreen.this.rowButtonGap() - tab.getWidth());
                    tab.setY(widgetY);
                    actionX = tab.getX();
                }

                if (SectionColorsScreen.this.classic) {
                    int band = highlight != null ? (0x2A << 24) | (highlight & 0x00FFFFFF)
                            : MenuSkin.accent(0x2AFFFFFF);
                    int divider = highlight != null ? (0x60 << 24) | (highlight & 0x00FFFFFF)
                            : MenuSkin.accent(0x60FFFFFF);
                    g.fill(left, top, left + rowWidth, top + rowHeight, mulAlpha(band, alpha));
                    g.fill(left, top, left + rowWidth, top + 1, mulAlpha(divider, alpha));
                    int bandTextY = top + (rowHeight - 8) / 2;
                    int bandNameX = left + PREVIEW_W + 8;
                    g.drawString(font, boldFitting(tabTitle().getString(), actionX - 10 - bandNameX), bandNameX,
                            bandTextY, mulAlpha(0xFFFFFFFF, alpha), false);
                } else {
                    Component label = boldFitting(tabTitle().getString(), Math.max(0, actionX - 10 - left));
                    TwoToneText.draw(g, font, label, left, tidy ? top + (rowHeight - 8) / 2 : top + rowHeight - 14, mulAlpha(accent, alpha),
                            mulAlpha(MenuSkin.mixColor(accent, 0xFF000000, HEADER_TONE), alpha),
                            5f / 9f, GlassSkin.shadow());
                }

                if (!ColorList.this.renderingGhost) {
                    int lineColor = highlight != null ? (0x90 << 24) | (highlight & 0x00FFFFFF)
                            : GlassSkin.accent(0x90);
                    int lineX = left + ColorList.this.subLineX();
                    int lineTop = rowTop + rowHeight - SLIVER_LINE_OVERLAP;
                    int gapToNext = ColorList.this.rowHeight - rowHeight;
                    g.fill(lineX, lineTop, lineX + 2, rowTop + rowHeight + gapToNext, mulAlpha(lineColor, alpha));
                }

                if (tab != null && !ColorList.this.renderingGhost) {
                    tab.setAlpha(Math.max(alpha, 0.04f));
                    tab.render(g, mouseX, mouseY, 0f);
                }
                if (edit != null && !ColorList.this.renderingGhost) {
                    edit.setAlpha(Math.max(alpha, 0.04f));
                    edit.render(g, mouseX, mouseY, 0f);
                }
                if (Screen.hasShiftDown() && hovered && !ColorList.this.renderingGhost) {
                    g.fill(left, top, left + rowWidth, top + rowHeight, mulAlpha(0x80AA2E24, alpha));
                }
                if (tidy && hovered && mouseX < actionX - SectionColorsScreen.this.rowButtonGap()) {
                    hoverRowHint();
                }
            }

            private void hoverRowHint() {
                if (ColorList.this.renderingGhost || ColorList.this.dragActive || data.id().equals(renamingId)) {
                    return;
                }
                if (!data.id().equals(hintRowId)) {
                    hintRowId = data.id();
                    hintSince = System.currentTimeMillis();
                }
                ColorList.this.hintSeen = true;
                if (System.currentTimeMillis() - hintSince < ROW_HINT_DELAY_MS) {
                    return;
                }
                MutableComponent hint = Component.translatable("creativeretabbed.colors.tip.restyle");
                if (!sliver && isOrderable(data) && searchQuery.trim().isEmpty()) {
                    hint.append("\n").append(Component.translatable("creativeretabbed.colors.tip.reorder"));
                }
                hint.append("\n").append(Component.translatable("creativeretabbed.colors.tip.rename"));
                if (sliver || !data.tabOwned()) {
                    hint.append("\n").append(Component.translatable("creativeretabbed.colors.tip.delete"));
                }
                hoverPreviewTooltip = hint;
            }

            // Delete and disband
            private void deleteViaShift() {
                ResourceLocation id = data.id();
                boolean wasForceIncluded = Config.isForceIncluded(id);
                ResourceLocation priorRoute = TabManager.priorRouteOf(id);
                TabManager.deleteSectionConfig(id);
                ColorList.this.children().remove(this);
                SectionColorsScreen.this.allEntries.removeIf(e -> e.id().equals(id));
                if (id.equals(SectionColorsScreen.this.selectedId)) {
                    SectionColorsScreen.this.selectedId = null;
                    SectionColorsScreen.this.selectedEntry = null;
                    lastSelectedId = null;
                }
                rememberUndo(() -> {
                    TabManager.restoreSectionConfig(id, wasForceIncluded, priorRoute);
                    SectionColorsScreen.this.rebuildWidgets();
                });
            }

            // Hub helpers
            private String autoHubMod(ResourceLocation id) {
                AutoPlan.Hub hub = AutoCombines.current().hubAt(id.toString());
                return hub == null || Config.isBuiltinHub(id) ? null : hub.modId();
            }

            private boolean isHostRow() {
                return !sliver && data.id().equals(ColorList.this.parentIdAt(ColorList.this.children().indexOf(this)));
            }

            private boolean anyHubId(java.util.function.Predicate<ResourceLocation> test) {
                for (ResourceLocation id : HubHosts.hubIdsOf(data.id())) {
                    if (test.test(id)) {
                        return true;
                    }
                }
                return false;
            }

            // Disband dialogs
            private void confirmDisband() {
                Component name = tabTitle();
                Component message = anyHubId(Config::isBuiltinHub)
                        ? Component.translatable("creativeretabbed.colors.deleteMain.builtinMessage", name)
                        : anyHubId(id -> autoHubMod(id) != null)
                        ? Component.translatable("creativeretabbed.colors.deleteMain.autoMessage")
                        : Component.translatable("creativeretabbed.colors.deleteMain.message", name);
                minecraft.setScreen(new ConfirmScreen(confirmed -> {
                    if (confirmed) {
                        disband();
                    }
                    minecraft.setScreen(SectionColorsScreen.this);
                }, Component.translatable("creativeretabbed.colors.deleteMain.title"), message));
            }

            private void disband() {
                ResourceLocation host = data.id();
                List<ResourceLocation> hubIds = HubHosts.hubIdsOf(host);
                HubHosts.Snapshot before = HubHosts.snapshot(hubIds);
                for (ResourceLocation id : HubHosts.unwind(host)) {
                    String autoMod = autoHubMod(id);
                    if (autoMod != null) {
                        Config.setHubOn(autoMod, false);
                    }
                    Config.removeExtraMainSection(id);
                    if (Config.isBuiltinHub(id)) {
                        Config.addForceExclude(id);
                    }
                    Config.clearRoutesTo(id);
                }
                SectionColorsScreen.this.afterGroupEdit(before);
            }

            private void deleteHostRow() {
                ResourceLocation host = data.id();
                ResourceLocation next = HubHosts.nextHost(host);
                if (next == null) {
                    disband();
                    return;
                }
                List<ResourceLocation> touched = new ArrayList<>(HubHosts.hubIdsOf(host));
                touched.add(next);
                HubHosts.Snapshot before = HubHosts.snapshot(touched);
                Config.batch(() -> {
                    HubHosts.move(host, next);
                    Config.addForceExclude(host);
                    Config.clearRoute(host);
                    Config.removeForceInclude(host);
                });
                if (host.equals(SectionColorsScreen.this.selectedId)) {
                    SectionColorsScreen.this.selectedId = null;
                    SectionColorsScreen.this.selectedEntry = null;
                    lastSelectedId = null;
                }
                SectionColorsScreen.this.afterGroupEdit(before);
            }

            // Widget lists
            @Override
            public List<? extends GuiEventListener> children() {
                return widgets();
            }

            private List<AbstractWidget> widgets() {
                if (widgets == null) {
                    widgets = RowChildren.of(tab, edit);
                }
                return widgets;
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return widgets();
            }

            // Mouse handling
            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (sliver) {
                    if (button != 0) {
                        return false;
                    }
                    if (super.mouseClicked(mouseX, mouseY, button)) {
                        return true;
                    }
                    if (Screen.hasShiftDown()) {
                        confirmDisband();
                        return true;
                    }
                    if (Screen.hasControlDown()) {
                        SectionColorsScreen.this.openTabRename(data);
                        return true;
                    }
                    boolean again = data.id().equals(SectionColorsScreen.this.lastClickId)
                            && System.currentTimeMillis() - SectionColorsScreen.this.lastClickMillis < DOUBLE_CLICK_MS;
                    SectionColorsScreen.this.lastClickId = data.id();
                    SectionColorsScreen.this.lastClickMillis = System.currentTimeMillis();
                    if (again) {
                        SectionColorsScreen.this.openTabRename(data);
                    }
                    return true;
                }
                if (super.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
                if (button == 0 && !SectionColorsScreen.this.classic && !Screen.hasShiftDown() && !Screen.hasControlDown()) {
                    boolean sameRow = data.id().equals(SectionColorsScreen.this.lastClickId)
                            && System.currentTimeMillis() - SectionColorsScreen.this.lastClickMillis < DOUBLE_CLICK_MS;
                    SectionColorsScreen.this.lastClickId = data.id();
                    SectionColorsScreen.this.lastClickMillis = System.currentTimeMillis();
                    SectionColorsScreen.this.selectedId = data.id();
                    SectionColorsScreen.this.selectedEntry = data;
                    lastSelectedId = data.id();
                    if (sameRow) {
                        SectionColorsScreen.this.openEditor(data);
                        return true;
                    }
                }
                if (button == 0 && Screen.hasShiftDown() && isHostRow()) {
                    deleteHostRow();
                    return true;
                }
                if (button == 0 && Screen.hasShiftDown() && !data.tabOwned()) {
                    deleteViaShift();
                    return true;
                }
                if (button == 0 && Screen.hasControlDown()) {
                    SectionColorsScreen.this.startRename(data);
                    return true;
                }
                if (button == 0 && isOrderable(data)
                        && SectionColorsScreen.this.searchQuery.trim().isEmpty()) {
                    dragRow = this;
                    dragFromIndex = dragTargetIndex = ColorList.this.children().indexOf(this);
                    ColorList.this.dragTargetParent = ColorList.this.parentIdAt(dragFromIndex);
                    ColorList.this.dragGrabOffsetY = (int) (mouseY - ColorList.this.getRowTop(dragFromIndex));
                    ColorList.this.dragStartMouseY = mouseY;
                    ColorList.this.dragActive = false;
                    ColorList.this.updateSlideTargets();
                    return true;
                }
                return false;
            }

            @Override
            public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
                if (dragRow != this) {
                    return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
                }
                if (!ColorList.this.dragActive && Math.abs(mouseY - ColorList.this.dragStartMouseY) > 4) {
                    ColorList.this.dragActive = true;
                    Sfx.grab();
                }
                ColorList.this.retarget(mouseY);
                return true;
            }

            // Drop handling
            @Override
            public boolean mouseReleased(double mouseX, double mouseY, int button) {
                if (dragRow != this) {
                    return super.mouseReleased(mouseX, mouseY, button);
                }
                List<Row> all = ColorList.this.children();
                Map<Row, Float> shownTops = new LinkedHashMap<>();
                if (ColorList.this.dragActive) {
                    for (int i = 0; i < all.size(); i++) {
                        Row r = all.get(i);
                        shownTops.put(r, r == dragRow
                                ? (float) ColorList.this.ghostTop(mouseY)
                                : ColorList.this.getRowTop(i) + r.slideOffset());
                    }
                }
                int insertAt = dragTargetIndex > dragFromIndex ? dragTargetIndex - 1 : dragTargetIndex;
                if (ColorList.this.dragActive) {
                    Sfx.drop();
                }
                if (dragTargetIndex != dragFromIndex && insertAt != dragFromIndex) {
                    ResourceLocation originParent = ColorList.this.parentIdAt(dragFromIndex);
                    ResourceLocation targetParent = ColorList.this.dragTargetParent;

                    Row moved = ColorList.this.children().remove(dragFromIndex);
                    insertAt = Mth.clamp(insertAt, 0, ColorList.this.children().size());
                    ColorList.this.children().add(insertAt, moved);

                    if (targetParent != null && !targetParent.equals(originParent)) {
                        moveToHub(targetParent);
                    } else {
                        SectionColorsScreen.this.markOrderDirty();
                    }
                }
                if (ColorList.this.dragActive) {
                    for (int i = 0; i < all.size(); i++) {
                        Row r = all.get(i);
                        r.settleFrom(shownTops.get(r) - ColorList.this.getRowTop(i));
                    }
                }
                dragRow = null;
                ColorList.this.dragActive = false;
                return true;
            }

            // Moving to a hub
            private void moveToHub(ResourceLocation newParent) {
                ResourceLocation id = data.id();
                ReTabbed.adoptForeignHostOf(id);
                if (ReTabbed.adoptForeignTab(newParent)) {
                    ReTabbed.rebuildTab(ClientRegistries.displayParams(), newParent);
                }
                ResourceLocation priorRoute = Config.explicitRouteFor(id);
                ResourceLocation priorParent = LiveColors.findParent(id);
                ReTabbed.routeSection(id, newParent);
                LiveColors.moveToParent(id, newParent);
                SectionColorsScreen.this.recomposeOnLeave = true;
                Runnable orderUndo = saveOrderChange();
                rememberUndo(() -> {
                    if (priorRoute != null) {
                        Config.setRoute(id, priorRoute);
                    } else {
                        Config.clearRoute(id);
                    }
                    if (priorParent != null) {
                        LiveColors.moveToParent(id, priorParent);
                    }
                    SectionColorsScreen.this.recomposeOnLeave = true;
                    orderUndo.run();
                });
            }

            // Rendering
            @Override
            public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                    int mouseX, int mouseY, boolean hovered, float partialTick) {

                if (dragRow == this && ColorList.this.dragActive && !ColorList.this.renderingGhost) {
                    return;
                }
                if (!ColorList.this.renderingGhost) {
                    top += Math.round(slideOffset());
                }

                float alpha = 1f;

                if (alpha <= 0.03f) {
                    return;
                }

                if (sliver) {
                    renderSliver(g, left, top, rowWidth, rowHeight, mouseX, mouseY, alpha, hovered);
                    return;
                }

                if (!ColorList.this.renderingGhost && !SectionColorsScreen.this.classic
                        && data.id().equals(SectionColorsScreen.this.selectedId)) {
                    int selAccent = GlassSkin.accent();
                    int selLeft = SectionColorsScreen.this.tidy ? left - TIDY_SELECT_INSET : left;
                    g.fill(selLeft, top, left + rowWidth, top + rowHeight, MenuSkin.fade(selAccent, 0.14f));
                    g.fill(selLeft, top, selLeft + 2, top + rowHeight, selAccent);
                }

                if (!ColorList.this.renderingGhost) {
                    ResourceLocation groupParent = ColorList.this.parentIdAt(index);
                    Integer highlight = groupParent != null ? Config.highlightColorFor(groupParent) : null;
                    int lineColor = highlight != null ? (0x90 << 24) | (highlight & 0x00FFFFFF)
                            : GlassSkin.accent(0x90);
                    int lineX = left + ColorList.this.subLineX();
                    int lineBottom = top + rowHeight;
                    int gapToNext = ColorList.this.rowHeight - rowHeight;
                    if (ColorList.this.isLastInGroup(index)) {
                        int fadeLen = Math.min(SUB_LINE_FADE, rowHeight);
                        int fadeStart = lineBottom - fadeLen;
                        if (fadeStart > top) {
                            g.fill(lineX, top, lineX + 2, fadeStart, mulAlpha(lineColor, alpha));
                        }
                        g.fillGradient(lineX, fadeStart, lineX + 2, lineBottom,
                                mulAlpha(lineColor, alpha), mulAlpha(lineColor, 0f));
                    } else {
                        g.fill(lineX, top, lineX + 2, lineBottom + gapToNext, mulAlpha(lineColor, alpha));
                    }
                }

                int contentLeft = left + SUB_INDENT;

                int textY = top + (rowHeight - 8) / 2;

                int widgetY = top + (rowHeight - SectionColorsScreen.this.rowButtonH()) / 2;
                int actionX = left + rowWidth;
                if (edit != null) {
                    edit.setX(left + rowWidth - edit.getWidth());
                    edit.setY(widgetY);
                    actionX = edit.getX();
                }
                if (tab != null) {
                    tab.setX(actionX - SectionColorsScreen.this.rowButtonGap() - tab.getWidth());
                    tab.setY(widgetY);
                    actionX = tab.getX();
                }
                boolean packTagged = PackDefaults.hasAnyFor(data.id());
                String packTag = Component.translatable("creativeretabbed.colors.pack").getString();
                int packRoom = packTagged ? font.width(packTag) + 6 : 0;
                boolean bannerRow = Config.organizerBannerRows()
                        && actionX - 10 - packRoom - contentLeft >= SectionBanner.WIDTH + 2;

                if (bannerRow) {
                    if (data.id().equals(renamingId)) {
                        placeRenameWidgets(g, contentLeft + 4, actionX, widgetY, alpha, mouseX, mouseY, partialTick);
                    } else {
                        SectionColorsScreen.this.drawPreviewBanner(g, data, contentLeft,
                                top + (rowHeight - SectionBanner.ROW_H) / 2);
                        if (packTagged) {
                            g.drawString(font, packTag, actionX - 10 - font.width(packTag), textY,
                                    mulAlpha(PACK_TAG_COLOR, alpha));
                        }
                    }
                } else {
                    int previewW = SectionColorsScreen.this.tidy
                            ? Mth.clamp(rowWidth - SUB_INDENT - 44 - 10 - 8 - TIDY_NAME_ROOM,
                                    PREVIEW_W, BannerTextures.WIDTH)
                            : PREVIEW_W;
                    int th = BannerTextures.HEIGHT;
                    int ty = top + (rowHeight - th) / 2;
                    String previewTooltip;
                    int previewX1;
                    int previewY1;
                    int previewX2;
                    int previewY2;
                    String bannerRef = Config.bannerRefFor(data.id());
                    if (bannerRef != null) {
                        g.fill(contentLeft - 1, ty - 1, contentLeft + previewW + 1, ty + th + 1, mulAlpha(0xFF000000, alpha));
                        ResourceLocation tex = BannerTextures.resolve(bannerRef);
                        if (tex != null) {
                            boolean playing = !ColorList.this.renderingGhost && BannerAnimation.isHovering(
                                    contentLeft - 1, ty - 1, previewW + 2, th + 2, mouseX, mouseY);
                            int frame = BannerAnimation.get(tex)
                                    .map(info -> BannerAnimation.currentFrame(tex, info, playing)).orElse(0);
                            g.setColor(1f, 1f, 1f, alpha);
                            BannerTextures.blitCropped(g, tex, contentLeft, ty, previewW, th, frame,
                                    BannerAnimation.sheetHeight(tex));
                            g.setColor(1f, 1f, 1f, 1f);
                        }
                        previewTooltip = Component.translatable("creativeretabbed.banner.mode.image").getString();
                    } else {
                        ColorSpec bannerSpec = opaqueSpec(Config.bannerColorFor(data.id()));
                        g.fill(contentLeft - 1, ty - 1, contentLeft + previewW + 1, ty + th + 1, mulAlpha(0xFF000000, alpha));
                        BannerFill.draw(g, contentLeft, ty, contentLeft + previewW, ty + th, mulAlphaSpec(bannerSpec, alpha));
                        previewTooltip = Config.formatColorSpec(bannerSpec, true);
                    }
                    previewX1 = contentLeft - 1;
                    previewY1 = ty - 1;
                    previewX2 = contentLeft + previewW + 1;
                    previewY2 = ty + th + 1;

                    if (!ColorList.this.renderingGhost && mouseX >= previewX1 && mouseX < previewX2
                            && mouseY >= previewY1 && mouseY < previewY2) {
                        if (SectionColorsScreen.this.classic) {
                            SectionColorsScreen.this.hoverPreviewTooltip = Component.literal(previewTooltip);
                        } else if (previewW < BannerTextures.WIDTH) {
                            SectionColorsScreen.this.popupEntry = data;
                        }
                    }

                    int nameX = contentLeft + previewW + 8;

                    if (data.id().equals(renamingId)) {
                        placeRenameWidgets(g, nameX, actionX, widgetY, alpha, mouseX, mouseY, partialTick);
                    } else {
                        if (packTagged) {
                            g.drawString(font, packTag, actionX - 10 - font.width(packTag), textY,
                                    mulAlpha(PACK_TAG_COLOR, alpha));
                        }
                        int nameMaxWidth = actionX - 10 - nameX - packRoom;
                        Component name = truncatedName(data, nameMaxWidth);
                        TwoToneText.draw(g, font, name, nameX, textY, nameX + nameMaxWidth,
                                SectionColorsScreen.this.previewLook(data.id()));
                    }
                }

                if (tab != null) {
                    tab.setAlpha(Math.max(alpha, 0.04f));
                    tab.render(g, mouseX, mouseY, partialTick);
                }
                if (edit != null) {
                    edit.setAlpha(Math.max(alpha, 0.04f));
                    edit.render(g, mouseX, mouseY, partialTick);
                    float pulse = MenuTour.hintPulse(MenuTour.Spot.EDIT_BANNER);
                    if (pulse > 0f && !ColorList.this.renderingGhost && ColorList.this.firstBanner() == this) {
                        MenuTour.pulseOutline(g, MenuTour.Rect.of(edit), pulse);
                    }
                }

                if (Screen.hasShiftDown() && hovered && !data.tabOwned()) {
                    g.fill(left, top, left + rowWidth, top + rowHeight, mulAlpha(0x80AA2E24, alpha));
                }
                if (SectionColorsScreen.this.tidy && hovered && popupEntry != data
                        && mouseX >= contentLeft && mouseX < actionX - SectionColorsScreen.this.rowButtonGap()) {
                    hoverRowHint();
                }
            }

            // Rendering helpers
            private void placeRenameWidgets(GuiGraphics g, int nameX, int actionX, int widgetY, float alpha,
                    int mouseX, int mouseY, float partialTick) {
                float widgetAlpha = Math.max(alpha, 0.04f);
                int step = SectionColorsScreen.this.rowButtonH() + 2;
                renameCancel.setX(actionX - step);
                renameCancel.setY(widgetY);
                renameConfirm.setX(renameCancel.getX() - step);
                renameConfirm.setY(widgetY);
                renameBox.setX(nameX - 4);
                renameBox.setY(widgetY);
                renameBox.setWidth(renameConfirm.getX() - 4 - nameX + 4);
                renameBox.render(g, mouseX, mouseY, partialTick);
                renameConfirm.setAlpha(widgetAlpha);
                renameCancel.setAlpha(widgetAlpha);
                renameConfirm.render(g, mouseX, mouseY, partialTick);
                renameCancel.render(g, mouseX, mouseY, partialTick);
            }

            // Text helpers
            private Component boldFitting(String name, int maxWidth) {
                Component bold = Component.literal(name).withStyle(ChatFormatting.BOLD);
                if (font.width(bold) <= maxWidth) {
                    return bold;
                }
                String trimmed = name;
                while (!trimmed.isEmpty()
                        && font.width(Component.literal(trimmed).withStyle(ChatFormatting.BOLD)) > maxWidth) {
                    trimmed = trimmed.substring(0, trimmed.length() - 1);
                }
                return Component.literal(trimmed).withStyle(ChatFormatting.BOLD);
            }

            private Component truncatedName(SectionCatalog.Entry entry, int maxWidth) {
                String full = entry.name().getString();
                if (full.isBlank()) {
                    Component placeholder = Component.literal(entry.id().toString())
                            .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC);
                    return placeholder;
                }
                Component base;
                if (font.width(full) <= maxWidth) {
                    base = entry.name();
                } else {
                    String ellipsis = "...";
                    int budget = Math.max(0, maxWidth - font.width(ellipsis));
                    base = Component.literal(font.plainSubstrByWidth(full, budget) + ellipsis);
                }
                return base;
            }
        }
    }
}

