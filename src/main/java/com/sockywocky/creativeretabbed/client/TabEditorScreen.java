package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.ChatFormatting;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.CustomTabRegistry;
import com.sockywocky.creativeretabbed.LayoutApplier;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

public class TabEditorScreen extends Screen {

    // Constants
    private static final int CELL = ItemGridWidget.CELL;
    private static final int HEADER_H = SectionBanner.ROW_H;

    private static final long HOVER_TOOLTIP_MS = 1000;

    private static final int TIP_BASE = 0xFF8A9AA8;
    private static final long TIP_FADE_MS = 450;
    private static final long TIP_HOLD_MS = 3200;
    private static final long TIP_STEP_MS = TIP_FADE_MS * 2 + TIP_HOLD_MS;
    private static final String[] TIP_KEYS = {
            "creativeretabbed.tabs.tip.bulk",
            "creativeretabbed.tabs.tip.history",
            "creativeretabbed.tabs.tip.divider",
            "creativeretabbed.tabs.tip.trash",
            "creativeretabbed.tabs.tip.banner",
            "creativeretabbed.tabs.tip.cut",
            "creativeretabbed.tabs.tip.sort",
    };

    private static final int BANNER_BADGE_W = 16;

    private static final int AUTO_SCROLL_EDGE = 26;
    private static final int AUTO_SCROLL_REACH = 40;
    private static final double AUTO_SCROLL_MIN_SPEED = 60.0;
    private static final double AUTO_SCROLL_MAX_SPEED = 520.0;
    private static final int BANNER_W = SectionBanner.WIDTH;

    private static final int TRASH_W = 48;
    private static final int BIN_H = 22;
    private static final int BIN_PAD = 6;

    private static final int DRAG_THRESHOLD = 3;
    private static final int INSET = 1;
    private static final long SLIDE_MS = 130;
    private static final int SPLIT_W = 8;
    private static final int PANE_PAD = 8;
    private static final int MIN_COLS = 6;
    private static final int BANNER_COLS = (BANNER_W + INSET + CELL - 1) / CELL;
    private static final int MIN_PANE = CELL * MIN_COLS + PANE_PAD;

    // Split pane state
    private static float splitFraction = 0.62f;
    private static long resizeCursor;
    private static final long SETTLE_MS = 150;
    private static final long POP_MS = 170;

    // Colors and metrics
    private static final int ACCENT_BASE = GlassSkin.DEFAULT_ACCENT;

    private static final int LANDING_WASH = 0x38FFFFFF;
    private static final int REMOVE_DIM = 0x90000000;
    private static final float HELD_Z = 200f;
    private static final int WELL_TOP = 0x52000000;
    private static final int WELL_BOTTOM = 0x22000000;
    private static final int WELL_SHADE = 0x58000000;
    private static final int WELL_LIGHT = 0x22FFFFFF;
    private static final int WELL_TOP_ACCENT = 0x5A;
    private static final int WELL_BOTTOM_ACCENT = 0x2A;
    private static final int WELL_SHADE_ACCENT = 0x62;
    private static final int WELL_LIGHT_ACCENT = 0x44;

    // Color helpers
    private static int accent() {
        return MenuSkin.accent(ACCENT_BASE);
    }

    // Layout metrics
    private static final int RAIL_W = 26;
    private static final int TOOL = 20;
    private static final int STRIP_TOP = 4;
    private static final int STRIP_H = 26;
    private static final int PANEL_TOP = 34;
    private static final int PANEL_PAD = 3;
    private static final int PANEL_HEAD = 18;
    private static final int DROP_WASH = 0x24AA2E24;
    private static final int DROP_WASH_HOT = 0x60AA2E24;

    private static final int EDGE_FADE = 16;
    private static final int SEAM_LINE = 0x60FFFFFF;

    // Tab and widget state
    private final ResourceLocation tabId;
    private final CreativeModeTab realTab;

    private EditBox nameBox;
    private ItemGridWidget library;
    private final HoverFade contentsHover = new HoverFade();
    private EditBox librarySearch;
    private MusicPane musicPane;
    private boolean musicOpen;
    private ToolIconButton musicButton;

    private int contentsX;
    private int contentsY;
    private int contentsW;
    private int contentsH;
    private int contentsScroll;
    private long autoScrollNanos;
    private String hoverItem;
    private long hoverStart;
    private static int tipIndex;
    private long tipStart = System.currentTimeMillis();
    private int statusLeft;
    private int tipLeft;
    private int tipRight;
    private boolean tipHovered;
    private final SmoothScroll contentsScrollGlide = new SmoothScroll();
    private int contentsHeightPx;
    private int contentsCols;
    private int gridW;
    private int libX;
    private int libY;
    private int libW;
    private int libH;
    private Integer activeSection;

    private Mode mode = Mode.CLASSIC;
    private int frameLeft;
    private int frameTop;
    private int frameRight;
    private int frameBottom;
    private int libInset;
    private int libSearchY;
    private int libGridY;
    private int panelBottom;
    private int iconSlotY = 7;
    private int tipY = 12;
    private final List<Integer> stripDividers = new ArrayList<>();
    private int railTrashY;
    private ToolIconButton moreButton;
    private EditorMenu menu;
    private TabLayout.Entry menuBanner;

    private boolean resetting;
    private boolean resetPainted;
    private long resetStart;

    // Boot and reset state
    private static final long BOOT_MIN_MS = 500;
    private static final int BOOT_FADE_MS = 380;
    private boolean booting = true;
    private boolean bootPainted;
    private boolean bootLoaded;
    private long bootStart = -1L;

    // Split and scroll state
    private boolean resizing;
    private int lastSplitCols = -1;
    private boolean overSplit;
    private boolean settling;
    private int settleFromW;
    private int settleToW;
    private long settleStart;
    private boolean contentsScrollbarActive;
    private boolean libScrollbarActive;

    // Item slides
    private final Map<TabLayout.Entry, Slide> slides = new IdentityHashMap<>();

    // Slide state
    private static final class Slide {
        private float fromX;
        private float fromY;
        private int toX;
        private int toY;
        private long start;
    }

    // Undo and widgets
    private final UndoStack<TabLayout> history = new UndoStack<>();
    private boolean nameEditOpen;
    private boolean syncingName;
    private Button undoButton;
    private Button redoButton;
    private Button resetSectionButton;
    private int iconLabelX;
    private int iconSlotX;
    private boolean iconHot;
    private boolean carriedFromLibrary;
    private TabLayout libraryDragBase;
    private Button addSectionButton;
    private final MenuTour tour = new MenuTour(Config.Tour.EDITOR, this::tourReady)
            .add(MenuTour.page("editor.add", MenuTour.Kind.TRY)
                    .pic(MenuTour.Pic.ADD)
                    .target(this::firstLibraryCell))
            .add(MenuTour.page("editor.section", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.SECTION)
                    .target(() -> MenuTour.Rect.of(addSectionButton)))
            .add(MenuTour.page("editor.arrange", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.ARRANGE)
                    .when(() -> mode == Mode.TOP_BAR)
                    .target(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, contentsH))
                    .anchor(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, ItemGridWidget.CELL)))
            .add(MenuTour.page("editor.arrangeBin", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.ARRANGE)
                    .when(() -> mode != Mode.TOP_BAR)
                    .target(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, contentsH))
                    .anchor(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, ItemGridWidget.CELL)))
            .add(MenuTour.page("editor.move", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.MOVE)
                    .target(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, contentsH))
                    .anchor(() -> new MenuTour.Rect(contentsX, contentsY, contentsW, ItemGridWidget.CELL)))
            .add(MenuTour.page("editor.name", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.NAME)
                    .target(this::nameRect))
            .add(MenuTour.page("editor.undo", MenuTour.Kind.LAST)
                    .target(this::historyRect));

    // Drag state
    private final List<TabLayout.Entry> carried = new ArrayList<>();
    private final Set<TabLayout.Entry> carriedSet = identitySet();
    private boolean dragging;
    private boolean frozen;
    private double pressX;
    private double pressY;
    private int dropTarget = -1;
    private int dragButton;
    private int cutHomeY;
    private int cutGrabY;
    private boolean cutLeftHome;

    private ItemLibrary.Entry libPress;
    private boolean libPressResolved;

    private boolean binHot;

    private final Map<TabLayout.Entry, Long> popStart = new IdentityHashMap<>();

    private EditBox renameBox;
    private int renameEntry = -1;


    // Helpers
    private static Set<TabLayout.Entry> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    // Placed entries
    private final List<Placed> placed = new ArrayList<>();
    private TabLayout placedLayout;
    private int placedColumns;
    private int placedTarget;
    private int carriedRevision;
    private int placedRevision;

    private record Placed(TabLayout.Entry entry, int index, int x, int y, boolean header, Integer section) {}

    private record HeaderDraw(Placed placed, int x, int y) {}

    private final List<HeaderDraw> pendingHeaders = new ArrayList<>();

    // Layout modes
    private enum Mode { CLASSIC, TOP_BAR, SIDE_BAR }

    private static Mode currentMode() {
        if (Config.classicTabEditor()) {
            return Mode.CLASSIC;
        }
        return Config.tabEditorLayout() == Config.TabEditorLayout.SIDE_BAR ? Mode.SIDE_BAR : Mode.TOP_BAR;
    }

    private boolean demo;
    private boolean demoShift;

    // Construction
    public TabEditorScreen(ResourceLocation tabId) {
        super(Component.translatable("creativeretabbed.tabs.editor"));
        this.tabId = tabId;
        this.realTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
    }

    // Opening
    public static void open(Screen parent, ResourceLocation tabId) {
        ScreenNav.push(parent, () -> new TabEditorScreen(tabId));
    }

    static TabEditorScreen demo(ResourceLocation tabId, TabLayout sample, int width, int height) {
        TabEditorScreen screen = new TabEditorScreen(tabId);
        screen.demo = true;
        screen.bootLoaded = true;
        screen.booting = false;
        screen.working = sample != null ? sample : screen.seed();
        screen.init(Minecraft.getInstance(), width, height);
        screen.setFocused(null);
        return screen;
    }

    private boolean shiftDown() {
        return demo ? demoShift : hasShiftDown();
    }

    private boolean musicAllowed() {
        return !demo && MusicNotificationSupport.showButton();
    }

    // Working layout
    private final Map<String, Integer> containedCounts = new HashMap<>();
    private boolean pendingLive;
    private TabLayout working;

    // Layout queries
    private TabLayout tab() {
        return working;
    }

    private boolean isCustom() {
        return TabLayout.slotOf(tabId) >= 0;
    }

    private String realName() {
        return realTab == null ? tabId.toString() : ReTabbed.unrenamedTabName(tabId).getString();
    }

    // Seeding
    private TabLayout seed() {
        TabLayout stored = TabLayoutStore.byId(tabId);
        if (stored == null) {
            stored = TabLayout.empty(tabId, null, null);
        }
        if (stored.isCustom()) {
            return stored;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tabId);
        if (stored.seeded()) {
            TabLayout healed = healOwnSection(stored);
            return sections == null || sections.isEmpty() ? healed : healSections(healed, sections);
        }
        if (sections != null && !sections.isEmpty()) {
            return seedFromSections(stored, sections);
        }
        if (realTab == null) {
            return stored;
        }
        TabLayout reconciled = stored.reconciledWith(LayoutApplier.producedIds(realTab.getDisplayItems()));
        return reconciled.seeded() ? reconciled : reconciled.withSeeded(reconciled.safeEntries());
    }

    // Healing
    private TabLayout healOwnSection(TabLayout layout) {
        if (layout.sectionCount() == 0 || realTab == null || NativeRegistry.isHostWithoutOwnSection(tabId)
                || (ReTabbed.isForeignFtsTab(tabId) && NativeRegistry.host(tabId) == null)) {
            return layout;
        }
        List<TabLayout.Entry> existing = layout.safeEntries();
        if (!existing.isEmpty() && existing.get(0).isItem()) {
            return layout;
        }
        for (TabLayout.Entry entry : existing) {
            if (entry.isSection() && tabId.equals(layout.sectionIdFor(entry))) {
                return healOwnItems(layout, entry);
            }
        }
        List<TabLayout.Entry> entries = new ArrayList<>(existing);
        TabLayout.Entry header = TabLayout.Entry.section(layout.nextSectionId(),
                realTab == null ? tabId.toString() : SectionCatalog.labelFor(tabId, null).getString(), tabId.toString());
        entries.add(0, header);
        ReTabbed.LOGGER.info("[CRT] {} had no section of its own; restoring it at the top", tabId);
        return healOwnItems(layout.withSeeded(entries, layout.nextSectionId() + 1), header);
    }

    private TabLayout healOwnItems(TabLayout layout, TabLayout.Entry header) {
        List<TabLayout.Entry> entries = layout.safeEntries();
        int headerAt = entries.indexOf(header);
        if (headerAt < 0) {
            return layout;
        }
        if (headerAt + 1 < entries.size() && entries.get(headerAt + 1).isItem()) {
            return layout;
        }
        Set<String> claimed = new LinkedHashSet<>(layout.removedSet());
        for (TabLayout.Entry entry : entries) {
            if (entry.isItem()) {
                claimed.add(entry.item());
            }
        }
        List<TabLayout.Entry> restored = new ArrayList<>();
        for (String id : ReTabbed.nativeItemsOf(tabId)) {
            if (claimed.add(id)) {
                restored.add(TabLayout.Entry.item(id));
            }
        }
        if (restored.isEmpty()) {
            return layout;
        }
        List<TabLayout.Entry> out = new ArrayList<>(entries);
        out.addAll(headerAt + 1, restored);
        ReTabbed.LOGGER.info("[CRT] {}'s own section had no items; restoring {} from the last "
                + "captured contents", tabId, restored.size());
        return layout.withSeeded(out, layout.nextSectionId());
    }

    private TabLayout healSections(TabLayout layout, List<Section<?>> sections) {
        layout = refillEmptySections(layout, sections);

        Set<String> known = new LinkedHashSet<>();
        Set<String> claimed = new LinkedHashSet<>(layout.removedSet());
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isSection()) {
                ResourceLocation sectionId = layout.sectionIdFor(entry);
                if (sectionId != null) {
                    known.add(sectionId.toString());
                }
            } else if (entry.isItem()) {
                claimed.add(entry.item());
            }
        }

        List<TabLayout.Entry> added = new ArrayList<>();
        int next = layout.nextSectionId();
        int restored = 0;
        for (Section<?> section : sections) {
            ResourceLocation source = section.id();
            if (source == null || tabId.equals(source) || !known.add(source.toString())) {
                continue;
            }
            List<TabLayout.Entry> items = new ArrayList<>();
            for (ItemStack stack : stacksOf(section)) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key != null && claimed.add(key.toString())) {
                    items.add(TabLayout.Entry.item(key.toString()));
                }
            }
            if (items.isEmpty()) {
                continue;
            }
            added.add(TabLayout.Entry.section(next++, CrtSection.titleOf(section).getString(),
                    source.toString()));
            added.addAll(items);
            restored++;
        }

        if (added.isEmpty()) {
            return layout;
        }
        List<TabLayout.Entry> out = new ArrayList<>(layout.safeEntries());
        out.addAll(added);
        ReTabbed.LOGGER.info("[CRT] {} was seeded before its folded sections existed; restoring {} "
                + "of them", tabId, restored);
        return layout.withSeeded(out, next);
    }

    // Refilling empty sections
    private TabLayout refillEmptySections(TabLayout layout, List<Section<?>> sections) {
        Map<String, Section<?>> byId = new HashMap<>();
        for (Section<?> section : sections) {
            ResourceLocation source = section.id();
            if (source != null && !tabId.equals(source) && !(section instanceof CrtSection)) {
                byId.putIfAbsent(source.toString(), section);
            }
        }
        if (byId.isEmpty()) {
            return layout;
        }

        List<TabLayout.Entry> entries = layout.safeEntries();
        Set<String> claimed = new LinkedHashSet<>(layout.removedSet());
        for (TabLayout.Entry entry : entries) {
            if (entry.isItem()) {
                claimed.add(entry.item());
            }
        }

        List<TabLayout.Entry> out = new ArrayList<>(entries.size());
        int refilled = 0;
        for (int i = 0; i < entries.size(); i++) {
            TabLayout.Entry entry = entries.get(i);
            out.add(entry);
            if (!entry.isSection() || (i + 1 < entries.size() && entries.get(i + 1).isItem())) {
                continue;
            }
            ResourceLocation sectionId = layout.sectionIdFor(entry);
            Section<?> section = sectionId == null ? null : byId.get(sectionId.toString());
            if (section == null) {
                continue;
            }
            int before = out.size();
            for (ItemStack stack : stacksOf(section)) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key != null && claimed.add(key.toString())) {
                    out.add(TabLayout.Entry.item(key.toString()));
                }
            }
            if (out.size() > before) {
                refilled++;
            }
        }

        if (refilled == 0) {
            return layout;
        }
        ReTabbed.LOGGER.info("[CRT] {} had {} empty folded section(s); refilled them", tabId, refilled);
        return layout.withSeeded(out, layout.nextSectionId());
    }

    // Seeding from sections
    private TabLayout seedFromSections(TabLayout base, List<Section<?>> sections) {
        List<TabLayout.Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int next = 0;
        for (Section<?> section : sections) {
            ResourceLocation source = section.id();
            entries.add(TabLayout.Entry.section(next++, CrtSection.titleOf(section).getString(),
                    source == null ? null : source.toString()));
            for (ItemStack stack : stacksOf(section)) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key != null && seen.add(key.toString())) {
                    entries.add(TabLayout.Entry.item(key.toString()));
                }
            }
        }
        return base.withSeeded(entries, next);
    }

    // Stacks
    private static List<ItemStack> stacksOf(Section<?> section) {
        List<ItemStack> stacks = ForeignSections.stacksOf(section);
        if (!stacks.isEmpty()) {
            return new ArrayList<>(stacks);
        }
        List<ItemStack> hosted = NativeRegistry.itemsOf(section.id());
        if (!hosted.isEmpty()) {
            return new ArrayList<>(hosted);
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(section.id());
        if (tab != null && tab.getDisplayItems() != null) {
            return new ArrayList<>(tab.getDisplayItems());
        }
        return List.of();
    }

    // Applying changes
    private void mutate(TabLayout updated) {
        nameEditOpen = false;
        if (working != null && !working.equals(updated)) {
            history.push(working);
            refreshHistoryButtons();
        }
        applyLayout(updated);
    }

    private TabLayout libraryBaseOr(TabLayout fallback) {
        return libraryDragBase != null ? libraryDragBase : fallback;
    }

    private void commitLibraryDrag(TabLayout result) {
        nameEditOpen = false;
        TabLayout base = libraryBaseOr(working);
        if (base != null && !base.equals(result)) {
            history.push(base);
            refreshHistoryButtons();
        }
        applyLayout(result);
    }

    private void applyLayout(TabLayout updated) {
        working = updated;
        if (!demo) {
            TabLayoutStore.putQuiet(updated);
            pendingLive = true;
        }
        rebuildContainedIndex(updated);
        layoutContents();
    }

    // Undo and redo
    private void undo() {
        nameEditOpen = false;
        if (dragging || !history.canUndo()) {
            return;
        }
        applyLayout(history.undo(working));
        syncNameBox();
        refreshHistoryButtons();
    }

    private void redo() {
        nameEditOpen = false;
        if (dragging || !history.canRedo()) {
            return;
        }
        applyLayout(history.redo(working));
        syncNameBox();
        refreshHistoryButtons();
    }

    // Name box and buttons
    private void syncNameBox() {
        if (nameBox == null || working == null) {
            return;
        }
        String wanted = working.nameOverride() == null ? realName() : working.nameOverride();
        if (!wanted.equals(nameBox.getValue())) {
            syncingName = true;
            nameBox.setValue(wanted);
            syncingName = false;
        }
    }

    private void refreshHistoryButtons() {
        if (undoButton != null) {
            undoButton.active = history.canUndo();
        }
        if (redoButton != null) {
            redoButton.active = history.canRedo();
        }
        if (resetSectionButton != null) {
            resetSectionButton.active = canResetSection();
        }
    }

    // Button tooltips
    private static Component toolTip(Component title, Component detail) {
        return Component.empty().append(title).append("\n")
                .append(detail.copy().withStyle(ChatFormatting.GRAY));
    }

    // Contained item index
    private void rebuildContainedIndex(TabLayout tab) {
        containedCounts.clear();
        containedCounts.putAll(tab.itemCounts());
    }

    // Live refresh
    private void refreshLive() {
        if (demo) {
            return;
        }
        TabLayoutStore.flush();
        if (!pendingLive) {
            return;
        }
        pendingLive = false;
        CustomTabRegistry.invalidateIcon(tabId);
        ReTabbed.refreshTabLayout(ClientRegistries.displayParams(), tabId);
    }

    // Layout and widgets
    @Override
    protected void init() {
        if (!bootLoaded) {
            return;
        }
        if (working == null) {
            working = seed();
        }
        TabLayout tab = tab();
        if (tab == null) {
            onClose();
            return;
        }
        mode = currentMode();
        tipStart = System.currentTimeMillis();
        menu = null;
        musicButton = null;
        moreButton = null;
        resetSectionButton = null;
        stripDividers.clear();
        switch (mode) {
            case TOP_BAR -> initBar(tab);
            case SIDE_BAR -> initRail(tab);
            default -> initClassic(tab);
        }
        refreshHistoryButtons();
        layoutContents();
    }

    // Widget builders
    private void createNameBox(TabLayout tab, int x, int y, int w) {
        nameBox = new EditBox(this.font, x, y, w, 18,
                Component.translatable("creativeretabbed.tabs.name"));
        nameBox.setMaxLength(48);
        nameBox.setValue(tab.nameOverride() == null ? realName() : tab.nameOverride());
        nameBox.setResponder(s -> {
            TabLayout current = tab();
            if (current == null || syncingName) {
                return;
            }
            if (nameEditOpen) {
                applyLayout(current.withName(s));
            } else {
                mutate(current.withName(s));
                nameEditOpen = true;
            }
        });
        addRenderableWidget(nameBox);
    }

    private void createLibrary(TabLayout tab) {
        librarySearch = new SearchBox(this.font, libX, libSearchY, libW - 2, 16,
                Component.translatable("creativeretabbed.tabs.searchItems"));
        librarySearch.setHint(ItemLibrary.searchHint(this.font, libW - 2 - SearchBox.ICON_W));
        librarySearch.setResponder(s -> library.setEntries(ItemLibrary.search(s)));
        addRenderableWidget(librarySearch);

        library = new ItemGridWidget(libX, libY, libW, libH);
        library.setEntries(ItemLibrary.search(""));
        rebuildContainedIndex(tab);
        library.setPlacedCount(entry -> containedCounts.getOrDefault(entry.id(), 0));
        addRenderableWidget(library);

        if (!musicAllowed()) {
            musicPane = null;
            musicOpen = false;
        } else if (musicPane == null) {
            musicPane = new MusicPane(this, this.font, true, true);
            musicPane.open();
        }
        placeMusicPane();
        applyMusicVisibility();
    }

    // Music pane
    private boolean musicShowing() {
        return musicOpen && musicPane != null;
    }

    private void toggleMusic() {
        if (musicPane == null) {
            return;
        }
        musicOpen = !musicOpen;
        applyMusicVisibility();
        if (musicOpen) {
            if (getFocused() == librarySearch) {
                setFocused(null);
            }
            musicPane.open();
        } else {
            musicPane.unfocus();
        }
    }

    private void applyMusicVisibility() {
        boolean items = !musicShowing();
        if (library != null) {
            library.visible = items;
            library.active = items;
        }
        if (librarySearch != null) {
            librarySearch.visible = items;
            librarySearch.active = items;
            if (!items) {
                librarySearch.setFocused(false);
            }
        }
    }

    private void placeMusicPane() {
        if (musicPane != null) {
            musicPane.setBounds(libX, libSearchY, libW, frameBottom - libSearchY, 0);
        }
    }

    private ToolIconButton musicTool(int x, int y) {
        musicButton = MusicPane.discButton(x, y, TOOL, this::musicShowing, b -> toggleMusic());
        return musicButton;
    }

    private void closeMusicIfUnavailable() {
        boolean available = musicAllowed();
        if (musicButton != null) {
            musicButton.visible = available;
        }
        if (!available && musicOpen) {
            musicOpen = false;
            applyMusicVisibility();
        }
    }

    // Tool button helpers
    private Component deleteLabel() {
        return Component.translatable(isCustom()
                ? "creativeretabbed.tabs.delete"
                : "creativeretabbed.tabs.reset");
    }

    private ToolIconButton tool(int x, int y, ToolGlyph glyph, Component label, Button.OnPress press) {
        ToolIconButton button = new ToolIconButton(x, y, TOOL, glyph, label, press);
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    // Frame placement
    private void placeFrame(Mode layout) {
        int m = 8;
        frameRight = this.width - m;
        switch (layout) {
            case TOP_BAR -> {
                frameLeft = m + PANEL_PAD;
                panelBottom = this.height - 6;
                frameTop = PANEL_TOP + PANEL_HEAD;
                frameBottom = panelBottom - PANEL_PAD - 1;
                libInset = PANEL_PAD;
            }
            case SIDE_BAR -> {
                frameLeft = RAIL_W + 6 + PANEL_PAD;
                panelBottom = this.height - 6;
                frameTop = PANEL_TOP + PANEL_PAD + 1;
                frameBottom = panelBottom - PANEL_PAD - 1;
                libInset = PANEL_PAD;
            }
            default -> {
                frameLeft = m;
                frameTop = 32;
                frameBottom = this.height - 28;
                libInset = 0;
            }
        }
    }

    // Layout builders
    private void initClassic(TabLayout tab) {
        int m = 8;
        placeFrame(Mode.CLASSIC);
        libSearchY = frameTop + 2;
        libGridY = frameTop + 22;
        iconSlotY = 7;
        tipY = 12;

        addRenderableWidget(tool(m, 6, ToolGlyph.BACK, Component.translatable("gui.back"), b -> onClose()));
        createNameBox(tab, m + 24, 7, 140);

        iconLabelX = m + 168;
        iconSlotX = iconLabelX + this.font.width(Component.translatable("creativeretabbed.tabs.icon")) + 4;

        addSectionButton = addRenderableWidget(Button.builder(
                        Component.translatable("creativeretabbed.tabs.addSection"), b -> addSection())
                .bounds(this.width - m - 74, 6, 74, 20).build());
        if (musicAllowed()) {
            addRenderableWidget(musicTool(this.width - m - 74 - 4 - TOOL, 6));
        }

        layoutPanes();
        createLibrary(tab);

        addRenderableWidget(Button.builder(deleteLabel(), b -> confirmDelete())
                .bounds(m, this.height - 22, 74, 18).build());

        resetSectionButton = addRenderableWidget(Button.builder(
                        Component.translatable("creativeretabbed.tabs.resetSection"), b -> resetSection())
                .bounds(m + 78, this.height - 22, 92, 18)
                .tooltip(Tooltip.create(Component.translatable("creativeretabbed.tabs.resetSection.tooltip")))
                .build());
        undoButton = addRenderableWidget(new ToolIconButton(m + 174, this.height - 22, 18, ToolGlyph.UNDO,
                Component.translatable("creativeretabbed.undo.tooltip"), b -> undo())
                .look(ToolIconButton.Look.GHOST)
                .tooltip(Component.translatable("creativeretabbed.undo.tooltip")));
        redoButton = addRenderableWidget(new ToolIconButton(m + 196, this.height - 22, 18, ToolGlyph.REDO,
                Component.translatable("creativeretabbed.redo.tooltip"), b -> redo())
                .look(ToolIconButton.Look.GHOST)
                .tooltip(Component.translatable("creativeretabbed.redo.tooltip")));
    }

    private void initBar(TabLayout tab) {
        int m = 8;

        placeFrame(Mode.TOP_BAR);
        libSearchY = frameTop;
        libGridY = frameTop + 20;
        int y = STRIP_TOP + (STRIP_H - TOOL) / 2;
        iconSlotY = STRIP_TOP + (STRIP_H - CELL) / 2;
        tipY = STRIP_TOP + (STRIP_H - 8) / 2;

        addRenderableWidget(tool(m + 4, y, ToolGlyph.BACK, Component.translatable("gui.back"), b -> onClose())
                .look(ToolIconButton.Look.GHOST));
        iconLabelX = -1;
        iconSlotX = m + 28;

        int right = this.width - m - 4;
        moreButton = addRenderableWidget(tool(right - TOOL, y, ToolGlyph.MORE,
                Component.translatable("creativeretabbed.tabs.more"), b -> toggleMenu()));
        moreButton.lit(() -> menu != null);
        int x = moreButton.getX() - 4 - 74;
        if (musicAllowed()) {
            ToolIconButton disc = addRenderableWidget(musicTool(moreButton.getX() - 2 - TOOL, y));
            x = disc.getX() - 4 - 74;
        }
        addSectionButton = addRenderableWidget(GlassButton.of(
                        Component.translatable("creativeretabbed.tabs.addSection"), b -> addSection())
                .bounds(x, y, 74, TOOL).build());

        x -= 5;
        stripDividers.add(x);
        x -= 4 + TOOL;
        redoButton = addRenderableWidget(tool(x, y, ToolGlyph.REDO,
                Component.translatable("creativeretabbed.redo.tooltip"), b -> redo())
                .look(ToolIconButton.Look.GHOST));
        x -= 2 + TOOL;
        undoButton = addRenderableWidget(tool(x, y, ToolGlyph.UNDO,
                Component.translatable("creativeretabbed.undo.tooltip"), b -> undo())
                .look(ToolIconButton.Look.GHOST));

        int nameX = iconSlotX + CELL + 4;
        createNameBox(tab, nameX, iconSlotY, Mth.clamp(undoButton.getX() - 10 - nameX, 40, 120));

        layoutPanes();
        createLibrary(tab);
    }

    private void initRail(TabLayout tab) {
        int m = 8;
        placeFrame(Mode.SIDE_BAR);
        libSearchY = frameTop;
        libGridY = frameTop + 20;
        iconSlotY = STRIP_TOP + (STRIP_H - CELL) / 2;
        tipY = iconSlotY + 5;

        int x = (RAIL_W - TOOL) / 2;
        int y = 4;
        addRenderableWidget(tool(x, y, ToolGlyph.BACK, Component.translatable("gui.back"), b -> onClose())
                .look(ToolIconButton.Look.GHOST));
        y += TOOL + 6;
        stripDividers.add(y - 3);
        addSectionButton = addRenderableWidget(tool(x, y, ToolGlyph.PLUS,
                Component.translatable("creativeretabbed.tabs.addSection"), b -> addSection())
                .look(ToolIconButton.Look.GHOST));
        y += TOOL + 2;
        resetSectionButton = addRenderableWidget(tool(x, y, ToolGlyph.RESET,
                Component.translatable("creativeretabbed.tabs.resetSection"), b -> resetSection())
                .look(ToolIconButton.Look.GHOST));
        resetSectionButton.setTooltip(Tooltip.create(toolTip(
                Component.translatable("creativeretabbed.tabs.resetSection"),
                Component.translatable("creativeretabbed.tabs.resetSection.tooltip"))));
        y += TOOL + 6;
        stripDividers.add(y - 3);
        undoButton = addRenderableWidget(tool(x, y, ToolGlyph.UNDO,
                Component.translatable("creativeretabbed.undo.tooltip"), b -> undo())
                .look(ToolIconButton.Look.GHOST));
        y += TOOL + 2;
        redoButton = addRenderableWidget(tool(x, y, ToolGlyph.REDO,
                Component.translatable("creativeretabbed.redo.tooltip"), b -> redo())
                .look(ToolIconButton.Look.GHOST));
        if (musicAllowed()) {
            y += TOOL + 6;
            stripDividers.add(y - 3);
            addRenderableWidget(musicTool(x, y).look(ToolIconButton.Look.GHOST));
        }

        moreButton = addRenderableWidget(tool(x, this.height - 4 - TOOL, ToolGlyph.MORE,
                Component.translatable("creativeretabbed.tabs.more"), b -> toggleMenu())
                .look(ToolIconButton.Look.GHOST)
                .lit(() -> menu != null));
        railTrashY = moreButton.getY() - 2 - TOOL;

        iconLabelX = -1;
        iconSlotX = frameLeft - PANEL_PAD;
        int nameX = iconSlotX + CELL + 4;
        createNameBox(tab, nameX, iconSlotY, Mth.clamp(this.width / 4, 80, 120));

        layoutPanes();
        createLibrary(tab);
    }

    // Pane sizing
    private int paneSpan() {
        return frameRight - frameLeft - SPLIT_W - libInset * 2;
    }

    private void layoutPanes() {
        int span = paneSpan();
        contentsX = frameLeft;
        contentsY = frameTop;
        contentsH = frameBottom - frameTop;

        int minContents = minContentsWidth();
        int maxContentsW = Math.max(minContents, span - MIN_PANE);
        int rawW = Mth.clamp(Math.round(span * splitFraction), minContents, maxContentsW);
        applyContentsWidth(rawW);
    }

    private int minContentsCols() {
        TabLayout current = tab();
        return current != null && current.sectionCount() > 0 ? BANNER_COLS : MIN_COLS;
    }

    private int minContentsWidth() {
        return minContentsCols() * CELL + PANE_PAD;
    }

    private void applyContentsWidth(int w) {
        contentsW = w;
        contentsCols = Math.max(1, (contentsW - PANE_PAD) / CELL);
        gridW = contentsCols * CELL;
        libX = contentsX + contentsW + SPLIT_W + libInset;
        libW = frameRight - libInset - libX;
        libY = libGridY;
        libH = frameBottom - libY;
        if (library != null) {
            library.setX(libX);
            library.setWidth(libW);
        }
        if (librarySearch != null) {
            librarySearch.setX(libX);
            librarySearch.setWidth(libW - 2);
            librarySearch.setHint(ItemLibrary.searchHint(this.font, libW - 2 - SearchBox.ICON_W));
        }
        placeMusicPane();
        layoutContents();
    }

    private int snappedContentsWidth(int rawW) {
        int span = paneSpan();
        if (span <= 0) {
            return rawW;
        }
        int minCols = minContentsCols();
        int maxContentsW = Math.max(minCols * CELL + PANE_PAD, span - MIN_PANE);
        int maxCols = Math.max(minCols, (maxContentsW - PANE_PAD) / CELL);
        int cols = Mth.clamp(Math.round((rawW - PANE_PAD) / (float) CELL), minCols, maxCols);
        return cols * CELL + PANE_PAD;
    }

    // Width settling
    private void beginSettle(int targetW) {
        if (targetW == contentsW) {
            slides.clear();
            if (library != null) {
                library.setAnimate(false);
            }
            return;
        }
        settling = true;
        settleFromW = contentsW;
        settleToW = targetW;
        settleStart = System.currentTimeMillis();
    }

    private void tickSettle() {
        if (!settling) {
            return;
        }
        long now = System.currentTimeMillis();
        float t = Config.animOn(Config.ANIM_PANE_RESIZE)
                ? Mth.clamp((now - settleStart) / (float) SETTLE_MS, 0f, 1f)
                : 1f;
        float inv = 1f - t;
        float eased = 1f - inv * inv * inv;
        applyContentsWidth(Math.round(Mth.lerp(eased, settleFromW, settleToW)));
        if (t >= 1f) {
            settling = false;
            int span = paneSpan();
            if (span > 0) {
                splitFraction = Mth.clamp(contentsW / (float) span, 0f, 1f);
            }
            slides.clear();
            if (library != null) {
                library.setAnimate(false);
            }
        }
    }

    // Contents scrolling
    private int maxContentsScroll() {
        return Math.max(0, contentsHeightPx - contentsH);
    }

    private void advanceContentsScroll() {
        contentsScroll = (int) Math.round(contentsScrollGlide.advance());
    }

    private void autoScrollWhileDragging(int mouseX, int mouseY) {
        long now = System.nanoTime();
        long previous = autoScrollNanos;
        autoScrollNanos = now;
        if (!dragging || carried.isEmpty() || previous == 0 || overIconSlot(mouseX, mouseY)) {
            return;
        }

        int maxScroll = maxContentsScroll();
        if (maxScroll <= 0 || mouseX < contentsX || mouseX >= contentsX + contentsW) {
            return;
        }
        int top = contentsY;
        int bottom = contentsY + contentsH;
        if (mouseY < top - AUTO_SCROLL_REACH || mouseY >= bottom + AUTO_SCROLL_REACH) {
            return;
        }

        double speed;
        if (mouseY < top + AUTO_SCROLL_EDGE) {
            speed = -edgeRamp(top + AUTO_SCROLL_EDGE - mouseY);
        } else if (mouseY >= bottom - AUTO_SCROLL_EDGE) {
            speed = edgeRamp(mouseY - (bottom - AUTO_SCROLL_EDGE) + 1);
        } else {
            return;
        }

        double dt = Math.min(0.1, (now - previous) / 1_000_000_000.0);
        double target = Mth.clamp(contentsScrollGlide.target() + speed * dt, 0, maxScroll);
        if (target == contentsScrollGlide.target()) {
            return;
        }
        contentsScrollGlide.setTarget(target);
        contentsScroll = (int) Math.round(contentsScrollGlide.advance());
        layoutContents();
        if (!frozen) {
            int next = dropTargetAt(mouseX, mouseY);
            if (next >= 0) {
                dropTarget = next;
            }
        }
    }

    private static double edgeRamp(int intoEdge) {
        double frac = Mth.clamp(intoEdge / (double) AUTO_SCROLL_EDGE, 0.0, 1.0);
        return AUTO_SCROLL_MIN_SPEED + (AUTO_SCROLL_MAX_SPEED - AUTO_SCROLL_MIN_SPEED) * frac * frac;
    }

    private void clampContentsScroll() {
        int maxScroll = maxContentsScroll();
        contentsScrollGlide.setTarget(Mth.clamp(contentsScrollGlide.target(), 0, maxScroll));
        contentsScroll = Mth.clamp(contentsScroll, 0, maxScroll);
    }

    // Splitter
    private int splitX() {
        return contentsX + contentsW;
    }

    private int splitTop() {
        return mode == Mode.CLASSIC ? contentsY : PANEL_TOP;
    }

    private int splitBottom() {
        return mode == Mode.CLASSIC ? contentsY + contentsH : panelBottom;
    }

    private boolean overSplitter(double mouseX, double mouseY) {
        return mouseX >= splitX() && mouseX < splitX() + SPLIT_W
                && mouseY >= splitTop() && mouseY < splitBottom();
    }

    private void applySplit(double mouseX) {
        int span = paneSpan();
        if (span <= 0) {
            return;
        }
        splitFraction = Mth.clamp((float) (mouseX - frameLeft - SPLIT_W / 2f) / span, 0f, 1f);
        layoutPanes();
        int cols = (snappedContentsWidth(contentsW) - PANE_PAD) / CELL;
        if (cols != lastSplitCols) {
            if (lastSplitCols >= 0) {
                Sfx.step();
            }
            lastSplitCols = cols;
        }
    }

    // Cursor
    private void setCursor(boolean resize) {
        if (demo || resize == overSplit) {
            return;
        }
        overSplit = resize;
        long window = this.minecraft.getWindow().getWindow();
        if (resize && resizeCursor == 0L) {
            resizeCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_HRESIZE_CURSOR);
        }
        GLFW.glfwSetCursor(window, resize ? resizeCursor : 0L);
    }

    private void cancelDrag() {
        if (libraryDragBase != null) {
            working = libraryDragBase;
            rebuildContainedIndex(working);
            libraryDragBase = null;
        }
        libPress = null;
        clearCarried();
        dragging = frozen = carriedFromLibrary = binHot = iconHot = false;
        dropTarget = -1;
    }

    // Removal
    @Override
    public void removed() {
        cancelDrag();
        setCursor(false);
        if (!demo) {
            TabLayoutStore.flush();
        }
        super.removed();
    }

    // Section and reset actions
    private String editorTitle() {
        TabLayout current = tab();
        String override = current == null ? null : current.nameOverride();
        return override == null ? realName() : override;
    }

    private void addSection() {
        TabLayout current = tab();
        if (current == null) {
            return;
        }
        int id = current.nextSectionId();
        if (!demo) {
            Config.purgeSectionConfig(current.sectionId(id));
        }
        mutate(current.withSectionAdded(Component.translatable(
                "creativeretabbed.tabs.defaultSectionName", current.sectionCount() + 1).getString()));
        activeSection = id;
        layoutPanes();
    }

    private void confirmDelete() {
        TabLayout current = tab();
        if (current == null || demo) {
            return;
        }
        boolean custom = isCustom();
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed && custom) {
                Config.purgeTabSectionConfig(current.id());
                Config.purgeSectionConfig(current.id());
                TabLayoutStore.delete(tabId);
                TabLayoutStore.flush();
                working = null;
                pendingLive = false;
                CustomTabRegistry.invalidateIcon(tabId);
                ReTabbed.refreshTabLayout(ClientRegistries.displayParams(), tabId);
                ScreenNav.back();
            } else {
                if (confirmed) {
                    resetting = true;
                    resetPainted = false;
                    resetStart = System.currentTimeMillis();
                }
                this.minecraft.setScreen(this);
            }
        }, Component.translatable(custom
                ? "creativeretabbed.tabs.delete.title"
                : "creativeretabbed.tabs.reset.title"),
                Component.translatable(custom
                        ? "creativeretabbed.tabs.delete.message"
                        : "creativeretabbed.tabs.reset.message", editorTitle())));
    }

    private void performReset() {
        if (demo) {
            return;
        }
        TabLayout current = tab();
        if (current != null) {
            Config.purgeTabSectionConfig(current.id());
        }
        TabLayoutStore.delete(tabId);
        TabLayoutStore.flush();
        working = null;
        pendingLive = false;
        CustomTabRegistry.invalidateIcon(tabId);
        ReTabbed.releaseTab(tabId);
        ReTabbed.organize(ClientRegistries.displayParams());
        history.clear();
        activeSection = null;
        endRename();
        resetting = false;
        rebuildWidgets();
    }

    // Drop preview
    private List<TabLayout.Entry> previewEntries() {
        TabLayout tab = tab();
        List<TabLayout.Entry> source = tab == null ? List.of() : tab.safeEntries();
        if (!dragging || carried.isEmpty() || dropTarget < 0) {
            return source;
        }
        List<TabLayout.Entry> out = new ArrayList<>(source.size());
        int insertAt = 0;
        for (int i = 0; i < source.size(); i++) {
            boolean held = carriedSet.contains(source.get(i));
            if (i < dropTarget && !held) {
                insertAt++;
            }
            if (!held) {
                out.add(source.get(i));
            }
        }
        out.addAll(Mth.clamp(insertAt, 0, out.size()), carried);
        return out;
    }

    // Contents layout
    private void layoutContents() {
        if (frozen) {
            return;
        }

        int target = dragging ? dropTarget : -1;
        if (working == placedLayout && placedColumns == contentsCols && target == placedTarget
                && placedRevision == carriedRevision) {
            clampContentsScroll();
            return;
        }
        boolean itemsChanged = working != placedLayout;
        placedLayout = working;
        placedColumns = contentsCols;
        placedTarget = target;
        placedRevision = carriedRevision;
        placed.clear();
        List<TabLayout.Entry> entries = previewEntries();
        int cols = Math.max(1, contentsCols);
        int y = 0;
        int col = 0;
        Integer section = null;
        for (int i = 0; i < entries.size(); i++) {
            TabLayout.Entry entry = entries.get(i);
            if (entry.isSection()) {
                if (col != 0) {
                    y += CELL;
                    col = 0;
                }
                section = entry.section();
                placed.add(new Placed(entry, i, 0, y, true, section));
                y += HEADER_H;
            } else if (entry.isItem()) {
                Placed cell = new Placed(entry, i, col * CELL, y, false, section);
                placed.add(cell);
                col++;
                if (col >= cols) {
                    col = 0;
                    y += CELL;
                }
            }
        }
        if (col != 0) {
            y += CELL;
        }

        contentsHeightPx = y;
        clampContentsScroll();
        if (!itemsChanged || (slides.isEmpty() && popStart.isEmpty())) {
            return;
        }
        Set<TabLayout.Entry> live = identitySet();
        for (Placed p : placed) {
            live.add(p.entry());
        }
        slides.keySet().retainAll(live);
        popStart.keySet().retainAll(live);
    }

    // Hit testing
    private int firstPlacement(int top) {
        int first = 0;
        int end = placed.size();
        while (first < end) {
            int mid = (first + end) >>> 1;
            if (placed.get(mid).y() + Math.max(CELL, HEADER_H) < top) {
                first = mid + 1;
            } else {
                end = mid;
            }
        }
        return first;
    }

    private Placed placedAt(double mouseX, double mouseY) {
        int localX = (int) mouseX - contentsX - INSET;
        int localY = (int) mouseY - contentsY + contentsScroll;
        for (int i = firstPlacement(localY); i < placed.size(); i++) {
            Placed p = placed.get(i);
            if (p.y() > localY) {
                break;
            }
            int h = p.header() ? HEADER_H : CELL;
            int w = p.header() ? gridW : CELL;
            if (localX >= p.x() && localX < p.x() + w && localY >= p.y() && localY < p.y() + h) {
                return p;
            }
        }
        return null;
    }

    private boolean inContents(double mouseX, double mouseY) {
        return mouseX >= contentsX && mouseX < contentsX + contentsW
                && mouseY >= contentsY && mouseY < contentsY + contentsH;
    }

    private boolean overContentsScrollbar(double mouseX, double mouseY) {
        int maxScroll = maxContentsScroll();
        if (maxScroll <= 0) {
            return false;
        }
        int trackX = contentsX + contentsW - 6;
        return mouseX >= trackX && mouseX < trackX + 6 && mouseY >= contentsY && mouseY < contentsY + contentsH;
    }

    private void dragContentsScrollbar(double mouseY) {
        int maxScroll = maxContentsScroll();
        if (maxScroll <= 0) {
            return;
        }
        int thumbH = Math.max(10, contentsH * contentsH / Math.max(1, contentsHeightPx));
        float usable = Math.max(1, contentsH - thumbH);
        float frac = (float) (mouseY - contentsY - thumbH / 2.0) / usable;
        contentsScrollGlide.setTarget(Mth.clamp(Math.round(frac * maxScroll), 0, maxScroll));
    }

    // Bin and icon slot
    private int binX() {
        return this.width - 8 - TRASH_W;
    }

    private int binY() {
        return this.height - BIN_H - 3;
    }

    private int binZoneX() {
        return binX() - BIN_PAD;
    }

    private boolean overBin(double mouseX, double mouseY) {
        if (mode == Mode.TOP_BAR) {
            return mouseX >= splitX() + SPLIT_W && mouseX < frameRight
                    && mouseY >= PANEL_TOP && mouseY < panelBottom;
        }
        if (mode == Mode.SIDE_BAR) {
            int x = (RAIL_W - TOOL) / 2;
            return mouseX >= x - 2 && mouseX < x + TOOL + 2
                    && mouseY >= railTrashY - 2 && mouseY < railTrashY + TOOL + 2;
        }
        return mouseX >= binZoneX() && mouseX < this.width
                && mouseY >= binY() - 2 && mouseY < this.height;
    }

    private boolean overIconSlot(double mouseX, double mouseY) {
        return iconSlotX > 0 && mouseX >= iconSlotX && mouseX < iconSlotX + CELL
                && mouseY >= iconSlotY && mouseY < iconSlotY + CELL;
    }

    private boolean carryingOneItem() {
        return carried.size() == 1 && carried.get(0).isItem();
    }

    private void openIconPicker() {
        if (demo) {
            return;
        }
        ScreenNav.push(this, () -> new ItemPickerScreen(id -> {
            TabLayout current = tab();
            if (current != null) {
                mutate(current.withIcon(id));
            }
        }));
    }

    private ItemStack currentIconStack(TabLayout tab) {
        ItemStack stack = tab.iconStack();
        if (stack.isEmpty() && realTab != null) {
            try {
                stack = realTab.getIconItem();
            } catch (Throwable ignored) {
                stack = ItemStack.EMPTY;
            }
        }
        return stack;
    }

    private void iconDrop() {
        TabLayout tab = tab();
        if (tab == null || !carryingOneItem()) {
            return;
        }
        String id = carried.get(0).item();
        if (carriedFromLibrary) {
            commitLibraryDrag(libraryBaseOr(tab.withEntriesRemoved(new ArrayList<>(carried))).withIcon(id));
        } else {
            mutate(tab.withIcon(id));
        }
    }

    private void renderIconSlot(GuiGraphics g, TabLayout tab, int mouseX, int mouseY) {
        if (iconLabelX >= 0) {
            Component label = Component.translatable("creativeretabbed.tabs.icon");
            g.drawString(this.font, label, iconLabelX, iconSlotY + 5, 0xFFFFFFFF, true);
        }
        boolean hot = iconHot || (!dragging && overIconSlot(mouseX, mouseY));
        drawCell(g, iconSlotX, iconSlotY, hot);
        SafeIcon.render(g, currentIconStack(tab), iconSlotX + 1, iconSlotY + 1);
    }

    // Carried entries
    private void setCarried(List<TabLayout.Entry> entries) {
        carried.clear();
        carriedRevision++;
        carriedSet.clear();
        carried.addAll(entries);
        carriedSet.addAll(entries);
    }

    private void addCarried(TabLayout.Entry entry) {
        carried.add(entry);
        carriedRevision++;
        carriedSet.add(entry);
    }

    private void clearCarried() {
        carried.clear();
        carriedRevision++;
        carriedSet.clear();
        dragButton = 0;
    }

    // Section helpers
    private List<TabLayout.Entry> sectionBlock(TabLayout.Entry header) {
        TabLayout tab = tab();
        List<TabLayout.Entry> block = new ArrayList<>();
        block.add(header);
        if (tab == null) {
            return block;
        }
        List<TabLayout.Entry> entries = tab.safeEntries();
        int start = TabLayout.indexOfSame(entries, header);
        if (start < 0) {
            return block;
        }
        for (int i = start + 1; i < entries.size() && !entries.get(i).isSection(); i++) {
            block.add(entries.get(i));
        }
        return block;
    }

    private TabLayout.Entry activeSectionHeader() {
        TabLayout tab = tab();
        if (tab == null || activeSection == null) {
            return null;
        }
        for (TabLayout.Entry entry : tab.safeEntries()) {
            if (entry.isSection() && entry.section().equals(activeSection)) {
                return entry;
            }
        }
        return null;
    }

    // Section reset
    private boolean canResetSection() {
        TabLayout.Entry header = activeSectionHeader();
        return header != null && header.sourceId() != null;
    }

    private void resetSection() {
        TabLayout tab = tab();
        TabLayout.Entry header = activeSectionHeader();
        if (tab == null || header == null) {
            return;
        }

        List<String> original = sourceItemsOf(header);
        if (original.isEmpty()) {
            Feedback.error(Component.translatable("creativeretabbed.tabs.resetSection.empty"));
            return;
        }

        Set<String> restored = new LinkedHashSet<>(original);
        List<TabLayout.Entry> out = new ArrayList<>();
        boolean inTarget = false;
        int insertAt = -1;
        for (TabLayout.Entry entry : tab.safeEntries()) {
            if (entry.isSection()) {
                inTarget = entry.equals(header);
                out.add(entry);
                if (inTarget) {
                    insertAt = out.size();
                }
                continue;
            }
            if (entry.isItem() && (inTarget || restored.contains(entry.item()))) {
                continue;
            }
            out.add(entry);
        }
        if (insertAt < 0) {
            return;
        }

        List<TabLayout.Entry> items = new ArrayList<>(restored.size());
        for (String id : restored) {
            items.add(TabLayout.Entry.item(id));
        }
        out.addAll(insertAt, items);

        List<String> stillRemoved = new ArrayList<>(tab.safeRemoved());
        stillRemoved.removeAll(restored);
        mutate(tab.withEntriesAndRemoved(out, stillRemoved));
        Feedback.applied(Component.translatable("creativeretabbed.tabs.resetSection.done",
                header.title() == null ? "Section" : header.title(), items.size()));
    }

    // Source items
    private List<String> sourceItemsOf(TabLayout.Entry header) {
        ResourceLocation source = header.sourceId();
        if (source == null) {
            return List.of();
        }
        if (source.equals(tabId)) {
            return ReTabbed.nativeItemsOf(tabId);
        }
        return ReTabbed.sourceItemsOf(source);
    }

    private String activeSectionTitle() {
        TabLayout tab = tab();
        if (tab == null || activeSection == null) {
            return null;
        }
        for (TabLayout.Entry entry : tab.safeEntries()) {
            if (entry.isSection() && entry.section().equals(activeSection)) {
                return entry.title() == null || entry.title().isBlank() ? "Section" : entry.title();
            }
        }
        return null;
    }

    // Index lookups
    private int sectionEndIndex(int sectionId) {
        TabLayout tab = tab();
        if (tab == null) {
            return -1;
        }
        List<TabLayout.Entry> entries = tab.safeEntries();
        int start = -1;
        for (int i = 0; i < entries.size(); i++) {
            TabLayout.Entry entry = entries.get(i);
            if (entry.isSection() && entry.section() == sectionId) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return -1;
        }
        int end = start + 1;
        while (end < entries.size() && !entries.get(end).isSection()) {
            end++;
        }
        return end;
    }

    // Drop targets
    private int dropTargetAt(double mouseX, double mouseY) {
        if (!inContents(mouseX, mouseY)) {
            return -1;
        }
        TabLayout tab = tab();
        if (tab == null) {
            return -1;
        }
        List<TabLayout.Entry> source = tab.safeEntries();
        if (!carried.isEmpty() && carried.get(0).isSection()) {
            int localY = (int) mouseY - contentsY + contentsScroll;
            return dragButton == 1
                    ? cutDropTarget(source, localY - cutGrabY)
                    : sectionDropTarget(source, localY);
        }
        Placed p = placedAt(mouseX, mouseY);
        if (p == null) {
            return trailingDropTarget(source, mouseX, mouseY);
        }
        if (carriedSet.contains(p.entry())) {
            return -1;
        }
        int index = TabLayout.indexOfSame(source, p.entry());
        if (index < 0) {
            return -1;
        }
        return p.header() ? index + 1 : index;
    }

    private int trailingDropTarget(List<TabLayout.Entry> source, double mouseX, double mouseY) {
        int localX = (int) mouseX - contentsX - INSET;
        int localY = (int) mouseY - contentsY + contentsScroll;
        Placed best = null;
        int bestScore = Integer.MAX_VALUE;
        boolean after = true;
        int start = firstPlacement(localY);
        if (start > 0) {
            int previousRow = placed.get(start - 1).y();
            while (start > 0 && placed.get(start - 1).y() == previousRow) {
                start--;
            }
        }
        for (int i = start; i < placed.size(); i++) {
            Placed p = placed.get(i);
            if (p.y() > localY && (long) (p.y() - localY) * 1000 > bestScore) {
                break;
            }
            int h = p.header() ? HEADER_H : CELL;
            int w = p.header() ? gridW : CELL;
            int dy = localY < p.y() ? p.y() - localY : Math.max(0, localY - (p.y() + h - 1));
            int dx = localX < p.x() ? p.x() - localX : Math.max(0, localX - (p.x() + w - 1));
            int score = dy * 1000 + dx;
            if (score < bestScore) {
                bestScore = score;
                best = p;
                after = localY >= p.y() + h || localX >= p.x() + w / 2;
            }
        }
        if (best == null) {
            return source.size();
        }
        if (carriedSet.contains(best.entry())) {
            return -1;
        }
        int index = TabLayout.indexOfSame(source, best.entry());
        if (index < 0) {
            return source.size();
        }
        if (best.header()) {
            return index + 1;
        }
        return after ? index + 1 : index;
    }

    private int sectionDropTarget(List<TabLayout.Entry> source, int localY) {
        Placed header = null;
        int bottom = contentsHeightPx;
        for (Placed p : placed) {
            if (!p.header()) {
                continue;
            }
            if (header != null && p.y() > localY) {
                bottom = p.y();
                break;
            }
            header = p;
            if (p.y() > localY) {
                break;
            }
        }
        if (header == null || carriedSet.contains(header.entry())) {
            return -1;
        }
        int index = TabLayout.indexOfSame(source, header.entry());
        if (index < 0 || localY < (header.y() + bottom) / 2) {
            return index;
        }
        index++;
        while (index < source.size() && !source.get(index).isSection()) {
            index++;
        }
        return index;
    }

    private int cutDropTarget(List<TabLayout.Entry> source, int bannerTop) {
        if (!cutLeftHome) {
            if (Math.abs(bannerTop - cutHomeY) < HEADER_H / 2) {
                return TabLayout.indexOfSame(source, carried.get(0));
            }
            cutLeftHome = true;
        }
        return BannerCut.indexAt(source, carried.get(0), contentsCols, CELL, HEADER_H, bannerTop);
    }

    // Mouse input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (resetting || booting || !carried.isEmpty()) {
            return true;
        }

        if (tour.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (menu != null && menu.hidden()) {
            closePopups();
        }
        if (menu != null) {
            if (button == 0 && menu.click(mouseX, mouseY)) {
                if (!menu.childOpen()) {
                    menu = null;
                }
                return true;
            }
            if (popupContains(mouseX, mouseY)) {
                return true;
            }
            closePopups();
            if (button != 1) {
                return true;
            }
        }

        if (musicShowing() && musicPane.mouseClicked(mouseX, mouseY, button)) {
            commitRename();
            if (musicPane.searchFocused()) {
                setFocused(null);
            }
            return true;
        }

        if (button == 1) {
            handleRightClick(mouseX, mouseY);
            return true;
        }
        if (button != 0) {
            return true;
        }

        if (overTip(mouseX, mouseY)) {
            nextTip();
            return true;
        }
        if (overIconSlot(mouseX, mouseY)) {
            UiSound.click();
            openIconPicker();
            return true;
        }

        if (overSplitter(mouseX, mouseY)) {
            resizing = true;
            settling = false;
            lastSplitCols = -1;
            Sfx.grab();
            return true;
        }
        if (overContentsScrollbar(mouseX, mouseY)) {
            contentsScrollbarActive = true;
            dragContentsScrollbar(mouseY);
            return true;
        }
        if (library != null && library.visible && library.overScrollbar(mouseX, mouseY)) {
            libScrollbarActive = true;
            library.dragScrollbar(mouseY);
            return true;
        }

        if (renameBox != null) {
            if (renameBox.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            commitRename();
        }

        if (library != null && library.visible && library.isMouseOver(mouseX, mouseY)) {
            ItemLibrary.Entry entry = library.entryAt(mouseX, mouseY);
            if (entry != null) {
                libPress = entry;
                libPressResolved = false;
                pressX = mouseX;
                pressY = mouseY;
                return true;
            }
        }

        if (inContents(mouseX, mouseY) && !overBin(mouseX, mouseY)) {
            Placed p = placedAt(mouseX, mouseY);
            if (p != null && tab() != null) {
                if (p.header() && !demo && hasControlDown()) {
                    beginRename(p);
                    return true;
                }
                if (overHeaderBadge(p, mouseX, mouseY)) {
                    openSectionAppearance(p.entry());
                    return true;
                }
                setCarried(p.header() ? sectionBlock(p.entry()) : List.of(p.entry()));
                carriedFromLibrary = false;
                dropTarget = TabLayout.indexOfSame(tab().safeEntries(), p.entry());
                pressX = mouseX;
                pressY = mouseY;
                dragging = false;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // Right click
    private void handleRightClick(double mouseX, double mouseY) {
        if (!dragging && overIconSlot(mouseX, mouseY)) {
            TabLayout tab = tab();
            if (tab != null && tab.iconOverride() != null) {
                UiSound.click();
                mutate(tab.withIcon(null));
            }
            return;
        }
        if (dragging || resizing || contentsScrollbarActive || libScrollbarActive || libPress != null
                || !inContents(mouseX, mouseY) || overBin(mouseX, mouseY)) {
            return;
        }
        commitRename();
        Placed p = placedAt(mouseX, mouseY);
        if (p == null || !p.header() || tab() == null) {
            return;
        }
        setCarried(List.of(p.entry()));
        carriedFromLibrary = false;
        dragButton = 1;
        cutHomeY = p.y();
        cutGrabY = (int) mouseY - (contentsY + p.y() - contentsScroll);
        cutLeftHome = false;
        dropTarget = TabLayout.indexOfSame(tab().safeEntries(), p.entry());
        pressX = mouseX;
        pressY = mouseY;
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        EditorMenu open = menu;
        TabLayout.Entry banner = menuBanner;
        int fromLeft = open == null ? 0 : open.left() - contentsX;
        super.resize(minecraft, width, height);
        if (open == null) {
            return;
        }
        if (banner == null) {
            toggleMenu();
            return;
        }
        if (!open.hidden()) {
            scrollToBanner(banner);
            contentsScrollGlide.jumpTo(contentsScrollGlide.target());
            contentsScroll = (int) Math.round(contentsScrollGlide.displayed());
        }
        EditorMenu.Row row = bannerRow(banner);
        if (row != null) {
            openBannerMenu(banner, contentsX + fromLeft, row.top() + open.anchorOffset());
            if (menu != null) {
                menu.reopen(open.openRow());
            }
        }
    }

    // Popups
    private boolean popupContains(double mouseX, double mouseY) {
        return menu != null && menu.contains(mouseX, mouseY);
    }

    private void closePopups() {
        menu = null;
    }

    private void toggleMenu() {
        if (menu != null) {
            menu = null;
            return;
        }
        if (moreButton == null) {
            return;
        }
        menuBanner = null;
        List<EditorMenu.Item> items = new ArrayList<>();
        if (mode == Mode.TOP_BAR) {
            items.add(new EditorMenu.Item(Component.translatable("creativeretabbed.tabs.resetSection"), false,
                    this::canResetSection, this::resetSection));
        }
        items.add(new EditorMenu.Item(Component.translatable("creativeretabbed.tabs.showTips"), false,
                () -> !Config.tabEditorTips(), this::showTipsAgain));
        items.add(EditorMenu.Item.of(Component.translatable("creativeretabbed.tour.replayHere"), tour::replay));
        items.add(new EditorMenu.Item(deleteLabel(), true, () -> true, this::confirmDelete));
        if (mode == Mode.TOP_BAR) {
            menu = new EditorMenu(this.font, moreButton.getX() + TOOL, moreButton.getY() + TOOL + 2, true, false,
                    items, this.width, this.height);
        } else {
            menu = new EditorMenu(this.font, moreButton.getX() + TOOL + 5, moreButton.getY() + TOOL, false, true,
                    items, this.width, this.height);
        }
    }

    // Banner menu
    private EditorMenu.Row bannerRow(TabLayout.Entry header) {
        for (Placed p : placed) {
            if (p.entry() == header) {
                int top = contentsY + Math.round(slidePos(header, p.x(), p.y())[1]) - contentsScroll;
                return new EditorMenu.Row(top, HEADER_H, contentsY, contentsY + contentsH);
            }
        }
        return null;
    }

    private void openBannerMenu(TabLayout.Entry header, int mouseX, int mouseY) {
        List<EditorMenu.Item> edits = List.of(
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.edit.text"),
                        () -> editBannerText(header)),
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.edit.banner"),
                        () -> openSectionAppearance(header)));
        List<EditorMenu.Item> sorts = List.of(
                sortItem("az", header, this::byName),
                sortItem("za", header, () -> byName().reversed()),
                sortItem("tab", header, () -> byTabOrder(header)),
                sortItem("mod", header, this::byMod));
        List<EditorMenu.Item> moves = List.of(
                moveItem("up2", header, -2),
                moveItem("up1", header, -1),
                moveItem("down1", header, 1),
                moveItem("down2", header, 2));
        List<EditorMenu.Item> copies = List.of(
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.duplicate.banner"),
                        () -> duplicateBanner(header, false)),
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.duplicate.all"),
                        () -> duplicateBanner(header, true)));
        List<EditorMenu.Item> removals = List.of(
                EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.remove.banner"),
                        () -> removeBanner(header, false)),
                new EditorMenu.Item(Component.translatable("creativeretabbed.tabs.banner.remove.all"), true,
                        () -> true, () -> removeBanner(header, true)));
        TabLayout current = tab();
        if (current == null) {
            return;
        }
        menuBanner = header;
        menu = new EditorMenu(this.font, mouseX, mouseY, false, false, List.of(
                EditorMenu.Item.submenu(Component.translatable("creativeretabbed.tabs.banner.edit"),
                        () -> true, edits),
                EditorMenu.Item.submenu(Component.translatable("creativeretabbed.tabs.banner.sort"),
                        () -> tab() != null && SectionOrder.canSort(tab().safeEntries(), header), sorts),
                EditorMenu.Item.submenu(Component.translatable("creativeretabbed.tabs.banner.move"),
                        () -> tab() != null && tab().sectionCount() > 1, moves),
                EditorMenu.Item.submenu(Component.translatable("creativeretabbed.tabs.banner.duplicate"),
                        () -> true, copies),
                EditorMenu.Item.submenu(Component.translatable("creativeretabbed.tabs.banner.remove"),
                        () -> true, removals)),
                this.width, this.height).palette(new BannerGlow(current.sectionIdFor(header)))
                .follow(() -> bannerRow(header));
    }

    private void editBannerText(TabLayout.Entry header) {
        for (Placed p : placed) {
            if (p.entry() == header) {
                beginRename(p);
                return;
            }
        }
    }

    private EditorMenu.Item sortItem(String key, TabLayout.Entry header, Supplier<Comparator<String>> order) {
        return EditorMenu.Item.of(Component.translatable("creativeretabbed.tabs.banner.sort." + key), () -> {
            TabLayout tab = tab();
            if (tab != null) {
                mutate(tab.withEntries(SectionOrder.sorted(tab.safeEntries(), header, order.get())));
            }
        });
    }

    private EditorMenu.Item moveItem(String key, TabLayout.Entry header, int steps) {
        return new EditorMenu.Item(Component.translatable("creativeretabbed.tabs.banner.move." + key), false,
                () -> tab() != null && SectionOrder.canMove(tab().safeEntries(), header, steps), () -> {
                    TabLayout tab = tab();
                    if (tab != null) {
                        mutate(tab.withEntries(SectionOrder.moved(tab.safeEntries(), header, steps)));
                        scrollToBanner(header);
                    }
                });
    }

    private void duplicateBanner(TabLayout.Entry header, boolean withItems) {
        TabLayout tab = tab();
        if (tab == null) {
            return;
        }
        TabLayout updated = tab.withSectionDuplicated(header, withItems);
        if (demo || updated == tab) {
            return;
        }
        int id = tab.nextSectionId();
        ResourceLocation from = tab.sectionIdFor(header);
        ResourceLocation to = tab.sectionId(id);
        Config.batch(() -> {
            Config.purgeSectionConfig(to);
            LayerDraft.duplicate(from, to);
            if (Config.hasOwnSectionName(from)) {
                Config.setSectionName(to, Config.sectionNameOverride(from));
            }
        });
        mutate(updated);
        activeSection = id;
        for (TabLayout.Entry entry : updated.safeEntries()) {
            if (entry.isSection() && entry.section() == id) {
                scrollToBanner(entry);
                return;
            }
        }
    }

    private void removeBanner(TabLayout.Entry header, boolean withItems) {
        TabLayout tab = tab();
        if (tab == null || TabLayout.indexOfSame(tab.safeEntries(), header) < 0) {
            return;
        }
        if (header.section().equals(activeSection)) {
            activeSection = null;
        }
        mutate(tab.withEntriesRemoved(withItems ? sectionBlock(header) : List.of(header)));
        if (withItems) {
            Sfx.thud();
        }
    }

    private void scrollToBanner(TabLayout.Entry header) {
        for (Placed p : placed) {
            if (p.entry() == header) {
                double lowest = Math.max(0, p.y() + HEADER_H + CELL - contentsH);
                double target = Mth.clamp(contentsScrollGlide.target(), Math.min(lowest, p.y()), p.y());
                contentsScrollGlide.setTarget(Mth.clamp(target, 0, maxContentsScroll()));
                return;
            }
        }
    }

    // Sort orders
    private Comparator<String> byName() {
        return Comparator.comparing(id -> {
            ItemLibrary.Entry entry = ItemLibrary.byId(id);
            return entry == null ? id : entry.name();
        }, String.CASE_INSENSITIVE_ORDER);
    }

    private Comparator<String> byMod() {
        Comparator<String> vanillaFirst = Comparator.comparing(id -> !id.startsWith("minecraft:"));
        return vanillaFirst
                .thenComparing(id -> ItemLibrary.modName(id.substring(0, Math.max(0, id.indexOf(':')))),
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(byName());
    }

    private Comparator<String> byTabOrder(TabLayout.Entry header) {
        Map<String, Integer> ranks = new HashMap<>();
        rankItems(ranks, sourceItemsOf(header));
        for (CreativeModeTab other : CreativeModeTabs.allTabs()) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(other);
            if (id == null || other.getType() != CreativeModeTab.Type.CATEGORY || TabLayout.slotOf(id) >= 0) {
                continue;
            }
            List<String> items = ReTabbed.nativeItemsOf(id);
            rankItems(ranks, items.isEmpty() ? ReTabbed.sourceItemsOf(id) : items);
        }
        return Comparator.comparingInt(id -> ranks.getOrDefault(id, Integer.MAX_VALUE));
    }

    private static void rankItems(Map<String, Integer> ranks, List<String> items) {
        for (String id : items) {
            ranks.putIfAbsent(id, ranks.size());
        }
    }

    // Dragging
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (button != dragButton || booting) {
            return true;
        }

        if (resizing) {
            applySplit(mouseX);
            return true;
        }
        if (musicShowing() && musicPane.mouseDragged(mouseY)) {
            return true;
        }
        if (contentsScrollbarActive) {
            dragContentsScrollbar(mouseY);
            return true;
        }
        if (libScrollbarActive) {
            if (library != null) {
                library.dragScrollbar(mouseY);
            }
            return true;
        }

        if (libPress != null && !libPressResolved && moved(mouseX, mouseY)) {
            beginLibraryDrag();
        }

        if (carried.isEmpty()) {
            return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        if (!dragging && moved(mouseX, mouseY)) {
            dragging = true;
            Sfx.grab();
        }

        if (dragging) {
            frozen = shiftDown() && carried.get(0).isItem();
            boolean overBin = overBin(mouseX, mouseY);
            if (overBin && !binHot) {
                Sfx.snap();
            }
            binHot = overBin;
            iconHot = !overBin && carryingOneItem() && overIconSlot(mouseX, mouseY);
            if (frozen) {
                if (!binHot && !iconHot) {
                    Placed hovered = placedAt(mouseX, mouseY);
                    if (hovered != null && !hovered.header() && hovered.entry().isItem()
                            && !carriedSet.contains(hovered.entry())) {
                        addCarried(hovered.entry());
                        Sfx.pickup(carried.size() - 1);
                    }
                }
            } else {
                if (!binHot && !iconHot) {
                    int target = dropTargetAt(mouseX, mouseY);
                    if (target >= 0 && target != dropTarget) {
                        dropTarget = target;
                        Sfx.step();
                    }
                }
                layoutContents();
            }
        }
        return true;
    }

    // Library drags
    private boolean moved(double mouseX, double mouseY) {
        return Math.abs(mouseX - pressX) > DRAG_THRESHOLD || Math.abs(mouseY - pressY) > DRAG_THRESHOLD;
    }

    private void beginLibraryDrag() {
        libPressResolved = true;
        TabLayout current = tab();
        ItemLibrary.Entry pressed = libPress;
        libPress = null;
        if (current == null || pressed == null) {
            return;
        }
        TabLayout.Entry added = TabLayout.Entry.item(pressed.id());
        TabLayout updated = current.withEntryInserted(added, -1);
        nameEditOpen = false;
        libraryDragBase = current;
        working = updated;
        rebuildContainedIndex(updated);
        layoutContents();
        List<TabLayout.Entry> entries = updated.safeEntries();
        if (entries.isEmpty()) {
            return;
        }
        setCarried(List.of(added));
        carriedFromLibrary = true;
        dropTarget = entries.size() - 1;
        dragging = true;
        Sfx.grab();
    }

    // Mouse release
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != dragButton || booting) {
            return true;
        }
        if (musicPane != null) {
            musicPane.mouseReleased();
        }

        if (resizing) {
            resizing = false;
            lastSplitCols = -1;
            int settleTo = snappedContentsWidth(contentsW);
            if (settleTo != contentsW) {
                Sfx.snap();
            }
            beginSettle(settleTo);
            return true;
        }

        if (contentsScrollbarActive) {
            contentsScrollbarActive = false;
            return true;
        }
        if (libScrollbarActive) {
            libScrollbarActive = false;
            return true;
        }

        if (libPress != null && !libPressResolved) {
            clickLibrary(libPress);
            libPress = null;
            return true;
        }
        libPress = null;

        if (carried.isEmpty()) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        frozen = false;
        TabLayout.Entry clickedBanner = !dragging && button == 1 ? carried.get(0) : null;
        if (dragging) {
            if (binHot) {
                binDrop();
            } else if (iconHot) {
                iconDrop();
                Sfx.drop();
            } else {
                Sfx.drop();
                layoutContents();
                TabLayout tab = tab();
                if (tab != null) {
                    int target = dropTargetAt(mouseX, mouseY);
                    if (target >= 0) {
                        dropTarget = target;
                    }
                    if (carriedFromLibrary) {
                        commitLibraryDrag(tab.withEntries(previewEntries()));
                        tour.itemAdded();
                    } else {
                        mutate(tab.withEntries(previewEntries()));
                    }
                }
            }
        } else if (clickedBanner == null) {
            clickEntry(carried.get(0));
        }

        clearCarried();
        dragging = false;
        dropTarget = -1;
        binHot = false;
        iconHot = false;
        carriedFromLibrary = false;
        libraryDragBase = null;
        layoutContents();
        if (clickedBanner != null) {
            UiSound.click();
            openBannerMenu(clickedBanner, (int) mouseX, (int) mouseY);
        }
        return true;
    }

    // Click actions
    private void clickEntry(TabLayout.Entry entry) {
        if (!entry.isSection()) {
            return;
        }
        TabLayout tab = tab();
        if (tab == null) {
            return;
        }
        if (shiftDown()) {
            if (entry.section().equals(activeSection)) {
                activeSection = null;
            }
            mutate(tab.withEntriesRemoved(List.of(entry)));
            return;
        }
        activeSection = entry.section().equals(activeSection) ? null : entry.section();
    }

    private void clickLibrary(ItemLibrary.Entry entry) {
        TabLayout current = tab();
        if (current == null) {
            return;
        }
        int index = activeSection == null ? -1 : sectionEndIndex(activeSection);
        TabLayout.Entry added = TabLayout.Entry.item(entry.id());
        mutate(current.withEntryInserted(added, index));
        Sfx.pickup(0);
        popStart.put(added, System.currentTimeMillis());
        tour.itemAdded();
    }

    // Tour hooks
    private boolean tourReady() {
        return bootLoaded && !booting && !resetting && menu == null && library != null && !musicShowing()
                && tab() != null;
    }

    private MenuTour.Rect firstLibraryCell() {
        int[] cell = library == null ? null : library.firstItemCell();
        return cell == null ? null : new MenuTour.Rect(cell[0], cell[1], ItemGridWidget.CELL, ItemGridWidget.CELL);
    }

    private MenuTour.Rect nameRect() {
        MenuTour.Rect name = MenuTour.Rect.of(nameBox);
        return name == null || iconSlotX <= 0 ? name : name.union(new MenuTour.Rect(iconSlotX, iconSlotY, CELL, CELL));
    }

    private MenuTour.Rect historyRect() {
        MenuTour.Rect undo = MenuTour.Rect.of(undoButton);
        MenuTour.Rect redo = MenuTour.Rect.of(redoButton);
        return undo == null ? redo : undo.union(redo);
    }

    // Dropping into the bin
    private void binDrop() {
        TabLayout tab = tab();
        if (tab == null) {
            return;
        }
        if (carriedFromLibrary) {
            applyLayout(libraryBaseOr(tab.withEntriesRemoved(new ArrayList<>(carried))));
            return;
        }
        for (TabLayout.Entry entry : carried) {
            if (entry.isSection() && entry.section().equals(activeSection)) {
                activeSection = null;
            }
        }
        mutate(tab.withEntriesRemoved(new ArrayList<>(carried)));
        Sfx.thud();
    }

    // Animation
    private float[] slidePos(TabLayout.Entry entry, int x, int y) {
        long now = System.currentTimeMillis();
        Slide slide = slides.get(entry);
        if (slide == null) {
            slide = new Slide();
            slide.fromX = x;
            slide.fromY = y;
            slide.toX = x;
            slide.toY = y;
            slide.start = now - SLIDE_MS;
            slides.put(entry, slide);
        } else if (slide.toX != x || slide.toY != y) {
            float t = slideEase(slide.start, now);
            slide.fromX = Mth.lerp(t, slide.fromX, slide.toX);
            slide.fromY = Mth.lerp(t, slide.fromY, slide.toY);
            slide.toX = x;
            slide.toY = y;
            slide.start = now;
        }
        float t = slideEase(slide.start, now);
        return new float[] {Mth.lerp(t, slide.fromX, slide.toX), Mth.lerp(t, slide.fromY, slide.toY)};
    }

    private static float slideEase(long start, long now) {
        if (!Config.animOn(Config.ANIM_ITEM_SLIDE)) {
            return 1f;
        }
        float t = Mth.clamp((now - start) / (float) SLIDE_MS, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private float popScale(TabLayout.Entry placement) {
        Long start = popStart.get(placement);
        if (start == null) {
            return 1f;
        }
        if (!Config.animOn(Config.ANIM_ITEM_POP)) {
            popStart.remove(placement);
            return 1f;
        }
        long elapsed = System.currentTimeMillis() - start;
        if (elapsed >= POP_MS) {
            popStart.remove(placement);
            return 1f;
        }
        float t = elapsed / (float) POP_MS;
        float inv = 1f - t;
        return 0.4f + 0.6f * (1f - inv * inv * inv);
    }

    // Renaming
    private void beginRename(Placed p) {
        renameEntry = p.index();
        renameBox = new EditBox(this.font, contentsX + 4, contentsY + p.y() - contentsScroll + 1,
                contentsW - 16, 16, Component.empty());
        renameBox.setMaxLength(TabLayout.SECTION_NAME_LIMIT);
        renameBox.setValue(p.entry().title() == null ? "" : p.entry().title());
        renameBox.setFocused(true);
        setFocused(renameBox);
    }

    private void endRename() {
        if (renameBox != null && getFocused() == renameBox) {
            setFocused(null);
        }
        renameBox = null;
        renameEntry = -1;
    }

    private void commitRename() {
        if (renameBox == null) {
            return;
        }
        TabLayout tab = tab();
        String value = renameBox.getValue().trim();
        int index = renameEntry;
        endRename();
        if (tab == null || index < 0 || index >= tab.safeEntries().size() || value.isEmpty()) {
            return;
        }
        List<TabLayout.Entry> entries = new ArrayList<>(tab.safeEntries());
        TabLayout.Entry old = entries.get(index);
        if (old.isSection()) {
            entries.set(index, TabLayout.Entry.section(old.section(), value, old.source()));
            mutate(tab.withEntries(entries));
        }
    }

    // Keyboard input
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (booting) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                onClose();
            }
            return true;
        }
        if (resetting) {
            return true;
        }

        if (dragging && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancelDrag();
            layoutContents();
            return true;
        }
        if (tour.keyPressed(keyCode)) {
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE && menu != null && !menu.hidden()) {
            closePopups();
            return true;
        }
        if (musicShowing() && musicPane.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        if (Screen.hasControlDown() && renameBox == null && !(musicShowing() && musicPane.searchFocused())) {
            if (keyCode == GLFW.GLFW_KEY_Z && Screen.hasShiftDown()) {
                redo();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Z) {
                undo();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Y) {
                redo();
                return true;
            }
        }

        if (renameBox != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitRename();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                endRename();
                return true;
            }
            if (renameBox.keyPressed(keyCode, scanCode, modifiers) || renameBox.canConsumeInput()) {
                return true;
            }
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE && musicShowing()) {
            toggleMusic();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (booting) {
            return true;
        }
        if (renameBox != null && renameBox.charTyped(codePoint, modifiers)) {
            return true;
        }
        if (musicShowing() && musicPane.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    // Scroll input
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (booting) {
            return true;
        }
        if (tour.covers(mouseX, mouseY)) {
            return true;
        }
        if (popupContains(mouseX, mouseY)) {
            if (menu.following()) {
                scrollContents(scrollY);
            }
            return true;
        }
        if (musicShowing() && musicPane.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (inContents(mouseX, mouseY)) {
            scrollContents(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void scrollContents(double scrollY) {
        double target = contentsScrollGlide.target() - scrollY * SmoothScroll.WHEEL_STEP;
        contentsScrollGlide.setTarget(Mth.clamp(target, 0, maxContentsScroll()));
    }

    // Demo hooks
    enum Part { ADD_SECTION, NAME, ICON, SEARCH, BIN }

    MenuTour.Rect demoPart(Part part) {
        return switch (part) {
            case ADD_SECTION -> MenuTour.Rect.of(addSectionButton);
            case NAME -> MenuTour.Rect.of(nameBox);
            case SEARCH -> MenuTour.Rect.of(librarySearch);
            case ICON -> new MenuTour.Rect(iconSlotX, iconSlotY, CELL, CELL);
            case BIN -> switch (mode) {
                case TOP_BAR -> new MenuTour.Rect(libX, libY, libW, libH);
                case SIDE_BAR -> new MenuTour.Rect((RAIL_W - TOOL) / 2, railTrashY, TOOL, TOOL);
                default -> new MenuTour.Rect(binZoneX(), binY(), this.width - binZoneX(), this.height - binY());
            };
        };
    }

    boolean demoTopBar() {
        return mode == Mode.TOP_BAR;
    }

    MenuTour.Rect demoEntry(boolean header, int index) {
        int seen = 0;
        for (Placed p : placed) {
            if (p.header() == header && seen++ == index) {
                int y = contentsY + p.y() - contentsScroll;
                return header
                        ? new MenuTour.Rect(contentsX + INSET, y, gridW, HEADER_H)
                        : new MenuTour.Rect(contentsX + INSET + p.x(), y, CELL, CELL);
            }
        }
        return null;
    }

    MenuTour.Rect demoLibraryCell(int index) {
        MenuTour.Rect first = firstLibraryCell();
        return first == null ? null : new MenuTour.Rect(first.x() + index * CELL, first.y(), CELL, CELL);
    }

    MenuTour.Rect demoMenuRow(boolean submenu, int row) {
        EditorMenu open = submenu && menu != null ? menu.submenu() : menu;
        return open == null ? null : open.rowBounds(row);
    }

    void demoSearch(String query) {
        if (librarySearch != null && !librarySearch.getValue().equals(query)) {
            librarySearch.setValue(query);
        }
    }

    void demoName(String name) {
        if (nameBox != null && !nameBox.getValue().equals(name)) {
            nameBox.setValue(name);
        }
    }

    void demoShift(boolean held) {
        demoShift = held;
    }

    // Closing
    @Override
    public void onClose() {
        if (demo) {
            return;
        }
        commitRename();
        refreshLive();
        ScreenNav.back();
    }

    // Outlines
    private static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        outline(g, RenderType.gui(), x1, y1, x2, y2, color);
    }

    private static void outline(GuiGraphics g, RenderType type, int x1, int y1, int x2, int y2, int color) {
        g.fill(type, x1, y1, x2, y1 + 1, color);
        g.fill(type, x1, y2 - 1, x2, y2, color);
        g.fill(type, x1, y1 + 1, x1 + 1, y2 - 1, color);
        g.fill(type, x2 - 1, y1 + 1, x2, y2 - 1, color);
    }

    // Seams and splitter drawing
    private void renderContentSeams(GuiGraphics g) {
        RenderType overlay = RenderType.guiOverlay();
        int topY = contentsY - 4;
        g.fill(overlay, 0, topY, this.width, topY + 1, SEAM_LINE);
        g.fillGradient(overlay, 0, topY + 1, this.width, topY + 1 + EDGE_FADE, 0x90000000, 0x00000000, 0);

        int botY = contentsY + contentsH + 3;
        g.fillGradient(overlay, 0, botY - EDGE_FADE, this.width, botY, 0x00000000, 0x90000000, 0);
        g.fill(overlay, 0, botY, this.width, botY + 1, SEAM_LINE);
    }

    private void renderSplitter(GuiGraphics g) {
        int x = splitX();
        int top = splitTop();
        int bottom = splitBottom();

        int rail;
        int plate;
        if (resizing) {
            rail = MenuSkin.accent(GlassSkin.DEFAULT_ACCENT_LIT);
            plate = GlassSkin.accentPale();
        } else if (overSplit) {
            rail = 0xFFA0A0A0;
            plate = 0xFFFFFFFF;
        } else {
            rail = 0xFF6E6E6E;
            plate = 0xFFC6C6C6;
        }

        int shadow = 0xFF000000;
        int cx = x + 3;
        int dots = 6;
        int half = Mth.clamp((bottom - top) / 2 - 2 * dots - 4, 7, 26);
        int reach = half + 3 + 2 * dots;
        int mid = Mth.clamp(this.height / 2, top + reach, bottom - reach);

        g.fill(cx, top, cx + 1, mid - reach + 1, rail);
        g.fill(cx + 1, top + 1, cx + 2, mid - reach + 2, shadow);
        g.fill(cx, mid + reach, cx + 1, bottom, rail);
        g.fill(cx + 1, mid + reach + 1, cx + 2, bottom + 1, shadow);

        for (int i = 0; i < dots; i++) {
            int d = half + 3 + 2 * i;
            int dot = i % 2 == 0 ? plate : rail;
            for (int sign = -1; sign <= 1; sign += 2) {
                int py = mid + sign * d;
                g.fill(cx, py, cx + 1, py + 1, dot);
                g.fill(cx + 1, py + 1, cx + 2, py + 2, shadow);
            }
        }

        g.fill(cx, mid - half + 1, cx + 3, mid + half + 2, shadow);
        g.fill(cx - 1, mid - half, cx + 2, mid + half + 1, plate);
    }

    // Cell drawing
    static void drawCell(GuiGraphics g, int x, int y) {
        drawCell(g, x, y, false);
    }

    static void drawCell(GuiGraphics g, int x, int y, boolean accent) {
        g.fillGradient(x + 1, y + 1, x + CELL - 1, y + CELL - 1,
                accent ? GlassSkin.accentDeep(WELL_TOP_ACCENT) : WELL_TOP,
                accent ? GlassSkin.accentDeep(WELL_BOTTOM_ACCENT) : WELL_BOTTOM);
        int shade = accent ? GlassSkin.accentDeep(WELL_SHADE_ACCENT) : WELL_SHADE;
        int light = accent ? GlassSkin.accentBright(WELL_LIGHT_ACCENT) : WELL_LIGHT;
        g.fill(x, y, x + CELL, y + 1, shade);
        g.fill(x, y + 1, x + 1, y + CELL, shade);
        g.fill(x + CELL - 1, y + 1, x + CELL, y + CELL, light);
        g.fill(x + 1, y + CELL - 1, x + CELL - 1, y + CELL, light);
    }

    static void drawBannerFrame(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, WELL_SHADE);
        g.fill(x, y + 1, x + 1, y + HEADER_H, WELL_SHADE);
        g.fill(x + w - 1, y + 1, x + w, y + HEADER_H, WELL_LIGHT);
        g.fill(x + 1, y + HEADER_H - 1, x + w - 1, y + HEADER_H, WELL_LIGHT);
    }

    // Color helpers
    private static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    // Background and frame
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!demo) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
        if (!resetting && mode != Mode.CLASSIC && tab() != null) {
            renderFrame(g);
        }
    }

    private void renderBoot(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        if (bootStart < 0L) {
            bootStart = now;
        }
        renderBackground(g, mouseX, mouseY, partialTick);
        placeFrame(currentMode());
        int span = paneSpan();
        int minContents = minContentsWidth();
        int contents = Mth.clamp(Math.round(span * splitFraction), minContents,
                Math.max(minContents, span - MIN_PANE));
        int library = span - contents;
        int centerX = contents >= library ? frameLeft + contents / 2
                : frameLeft + contents + SPLIT_W + libInset + library / 2;
        int centerY = (frameTop + frameBottom) / 2;
        LoadingSpinner.render(g, centerX, centerY, now - bootStart, 0xFFFFFFFF);
        g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.loading"),
                centerX, centerY + LoadingSpinner.labelOffset(), MenuSkin.tint(0xFF8A9AA8));
        if (!bootPainted) {
            bootPainted = true;
            return;
        }
        if (!bootLoaded) {
            bootLoaded = true;
            rebuildWidgets();
            return;
        }
        long hold = Config.ANIM_ENABLED.get() ? BOOT_MIN_MS : 0L;
        if (now - bootStart >= hold) {
            booting = false;
            ScreenSwoosh.reveal(BOOT_FADE_MS);
        }
    }

    // Frame drawing
    private void renderFrame(GuiGraphics g) {
        int contentsLeft = contentsX - PANEL_PAD;
        int contentsRight = splitX() + 1;
        int libLeft = splitX() + SPLIT_W;
        int panelH = panelBottom - PANEL_TOP;
        if (mode == Mode.TOP_BAR) {
            GlassSkin.panel(g, 8, STRIP_TOP, this.width - 16, STRIP_H);
            int y = STRIP_TOP + (STRIP_H - TOOL) / 2;
            for (int x : stripDividers) {
                g.fill(x, y + 3, x + 1, y + TOOL - 3, 0x60FFFFFF);
            }
        } else {
            GlassSkin.panel(g, -1, -1, RAIL_W + 1, this.height + 2);
            int x = (RAIL_W - TOOL) / 2;
            for (int y : stripDividers) {
                g.fill(x + 2, y, x + TOOL - 2, y + 1, 0x60FFFFFF);
            }
        }
        GlassSkin.panel(g, contentsLeft, PANEL_TOP, contentsRight - contentsLeft, panelH);
        GlassSkin.panel(g, libLeft, PANEL_TOP, frameRight - libLeft, panelH);
        if (mode != Mode.TOP_BAR) {
            return;
        }
        GlassSkin.header(g, this.font, Component.translatable("creativeretabbed.tabs.contents"),
                contentsLeft + 6, PANEL_TOP + 5, contentsRight - contentsLeft - 12, 1f);
        GlassSkin.header(g, this.font, Component.translatable(musicShowing()
                        ? "creativeretabbed.music.title" : "creativeretabbed.tabs.library"),
                libLeft + 6, PANEL_TOP + 5, frameRight - libLeft - 12, 1f);
    }

    // Main render
    @Override
    @SuppressWarnings("deprecation")
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (booting) {
            renderBoot(g, mouseX, mouseY, partialTick);
            return;
        }
        if (resetting) {
            renderBackground(g, mouseX, mouseY, partialTick);
            LoadingSpinner.renderCentered(g, 0, 0, this.width, this.height,
                    System.currentTimeMillis() - resetStart);
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.loading"),
                    this.width / 2, this.height / 2 + LoadingSpinner.labelOffset(),
                    MenuSkin.tint(0xFF8A9AA8));
            if (resetPainted) {
                performReset();
            } else {
                resetPainted = true;
            }
            return;
        }

        tickSettle();
        advanceContentsScroll();
        autoScrollWhileDragging(mouseX, mouseY);
        if (library != null) {
            library.setAnimate(resizing || settling);
        }
        if (resetSectionButton != null) {
            resetSectionButton.active = canResetSection();
        }

        if (menu != null && !menu.track()) {
            closePopups();
        }
        int realX = mouseX;
        int realY = mouseY;
        if (popupContains(mouseX, mouseY) || (!demo && tour.covers(mouseX, mouseY))) {
            mouseX = -1000;
            mouseY = -1000;
        }

        super.render(g, mouseX, mouseY, partialTick);
        TabLayout tab = tab();
        if (tab == null) {
            tour.close();
            return;
        }
        closeMusicIfUnavailable();
        if (musicShowing()) {
            musicPane.render(g, mouseX, mouseY, partialTick);
        }

        setCursor(!dragging && overSplitter(mouseX, mouseY));

        g.enableScissor(contentsX, contentsY, contentsX + contentsW, contentsY + contentsH);
        Placed hoverCell = !dragging && inContents(mouseX, mouseY) ? placedAt(mouseX, mouseY) : null;
        contentsHover.frame(hoverCell == null || hoverCell.header() ? null : hoverCell.index());
        g.drawManaged(() -> renderContentsPane(g, tab));
        renderPendingHeaders(g, tab, mouseX, mouseY);
        g.disableScissor();

        g.drawManaged(() -> renderChrome(g));
        if (mode == Mode.CLASSIC) {
            renderTrashButton(g, mouseX, mouseY);
        } else if (mode == Mode.SIDE_BAR) {
            renderRailTrash(g);
        }
        renderIconSlot(g, tab, mouseX, mouseY);

        if (renameBox != null) {
            renameBox.render(g, mouseX, mouseY, partialTick);
        }

        if (mode == Mode.TOP_BAR) {
            renderLibraryDrop(g);
        }

        renderCarried(g, mouseX, mouseY);

        if (tab.itemCount() == 0) {
            g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.emptyTab"),
                    contentsX + INSET + gridW / 2, contentsY + contentsH / 2 - 4, 0xFFAAAAAA);
        }

        switch (mode) {
            case TOP_BAR -> statusLeft = frameRight;
            case SIDE_BAR -> renderRailStatus(g, tab);
            default -> {
                if (!demo) {
                    renderClassicStatus(g, tab);
                }
            }
        }

        tipHovered = !dragging && overTip(mouseX, mouseY);
        renderControlTip(g);
        if (!demo) {
            tour.render(g, this.font, this.width, this.height, realX, realY);
        }

        if (!dragging) {
            Component musicTip = musicShowing() ? musicPane.hoverTip() : null;
            Component tip = musicShowing() ? null : library.tooltipAt(mouseX, mouseY);
            if (musicTip != null) {
                g.renderTooltip(this.font, this.font.split(musicTip, 200), mouseX, mouseY);
            }
            if (overIconSlot(mouseX, mouseY)) {
                g.renderComponentTooltip(this.font, List.of(
                        currentIconStack(tab).getHoverName(),
                        Component.translatable("creativeretabbed.tabs.icon.tooltip")
                                .withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            } else if (tip != null) {
                g.renderTooltip(this.font, tip, mouseX, mouseY);
            } else if (mode == Mode.SIDE_BAR && overBin(mouseX, mouseY)) {
                g.renderComponentTooltip(this.font, List.of(
                        Component.translatable("creativeretabbed.tabs.dropRemove"),
                        Component.translatable("creativeretabbed.tabs.trash.tooltip")
                                .withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            } else if (carried.isEmpty() && inContents(mouseX, mouseY)
                    && overHeaderBadge(placedAt(mouseX, mouseY), mouseX, mouseY)) {
                g.renderTooltip(this.font, Component.translatable("creativeretabbed.tabs.editBanner"),
                        mouseX, mouseY);
            } else {
                renderContentsTooltip(g, mouseX, mouseY);
            }
        }

        renderPopups(g, realX, realY);
    }

    // Popups and status
    private void renderPopups(GuiGraphics g, int mouseX, int mouseY) {
        if (menu == null) {
            return;
        }
        GlassDropdown.begin(g);
        menu.render(g, this.font, mouseX, mouseY);
        GlassDropdown.end(g);
    }

    // Status text
    private Component rowMeta(TabLayout tab) {
        return Component.translatable("creativeretabbed.tabs.rowMeta", tab.itemCount(), tab.sectionCount());
    }

    private void renderRailStatus(GuiGraphics g, TabLayout tab) {
        int left = nameBox == null ? frameLeft : nameBox.getX() + nameBox.getWidth() + 10;
        int x = frameRight;
        int y = iconSlotY + 5;
        statusLeft = x;
        String target = activeSectionTitle();
        if (target != null) {
            int w = this.font.width(target);
            if (x - w >= left) {
                x -= w;
                g.drawString(this.font, target, x, y, accent(), GlassSkin.shadow());
                statusLeft = x;
                x -= 10;
            }
        }
        Component meta = rowMeta(tab);
        int w = this.font.width(meta);
        if (x - w < left) {
            return;
        }
        g.drawString(this.font, meta, x - w, y, GlassSkin.titleTextColor(), GlassSkin.shadow());
        statusLeft = x - w;
    }

    private void renderRailTrash(GuiGraphics g) {
        int x = (RAIL_W - TOOL) / 2;
        int y = railTrashY;
        boolean hot = dragging && binHot;
        if (dragging) {
            GlassSkin.widgetBox(g, x, y, TOOL, TOOL, hot);
            if (hot) {
                g.fill(x + 1, y + 1, x + TOOL - 1, y + TOOL - 1, DROP_WASH_HOT);
            }
        }
        int color = hot ? GlassSkin.DANGER_LIT : dragging ? 0xFFFFFFFF : GlassSkin.disabledTextColor();
        ToolGlyph glyph = ToolGlyph.TRASH;
        glyph.draw(g, x + (TOOL - glyph.width()) / 2, y + (TOOL - glyph.height()) / 2, color, GlassSkin.shadow());
    }

    private void renderLibraryDrop(GuiGraphics g) {
        if (!dragging || carried.isEmpty()) {
            return;
        }
        int x1 = splitX() + SPLIT_W + 1;
        int x2 = frameRight - 1;
        int y1 = PANEL_TOP + 1;
        int y2 = panelBottom - 1;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 300f);
        g.fill(x1, y1, x2, y2, binHot ? DROP_WASH_HOT : DROP_WASH);
        if (binHot) {
            outline(g, x1, y1, x2, y2, GlassSkin.DANGER_LIT);
            Component label = Component.translatable(carriedFromLibrary
                    ? "creativeretabbed.tabs.dropCancel"
                    : "creativeretabbed.tabs.dropRemove");
            int cx = (x1 + x2) / 2;
            int cy = (y1 + y2) / 2;
            ToolGlyph glyph = ToolGlyph.TRASH;
            glyph.draw(g, cx - glyph.width() / 2, cy - 14, 0xFFFFFFFF, GlassSkin.shadow());
            g.drawCenteredString(this.font, label, cx, cy, 0xFFFFFFFF);
        }
        g.pose().popPose();
    }

    private void renderClassicStatus(GuiGraphics g, TabLayout tab) {
        Component meta = rowMeta(tab);
        String target = activeSectionTitle();
        Component editing = target == null
                ? Component.translatable("creativeretabbed.tabs.editingNone")
                : Component.translatable("creativeretabbed.tabs.editing", target);
        int metaX = redoButton == null ? contentsX + 82 : redoButton.getX() + redoButton.getWidth() + 8;
        int available = binX() - 8 - metaX;
        int metaY = this.height - 18;
        Component inline = Notice.inlineMessage();
        Component shown = inline == null ? meta : inline;
        int shownW = this.font.width(shown);
        int editingX = metaX;
        boolean roomForBoth = shownW + 10 + this.font.width(editing) <= available;
        if (inline != null) {
            Notice.drawInline(g, this.font, metaX, metaY);
            editingX = metaX + shownW + 10;
        } else if (roomForBoth) {
            g.drawString(this.font, meta, metaX, metaY, 0xFFAAAAAA);
            editingX = metaX + shownW + 10;
        }
        if (inline == null || roomForBoth) {
            g.drawString(this.font, editing, editingX, metaY,
                    target == null ? MenuSkin.tint(0xFF6A737B) : accent());
        }
    }

    // Control tips
    private void renderControlTip(GuiGraphics g) {
        // Find the free space
        tipLeft = 0;
        tipRight = 0;
        int left;
        int right;
        boolean oneShot = mode != Mode.CLASSIC;
        if (oneShot) {
            if (nameBox == null) {
                return;
            }
            left = nameBox.getX() + nameBox.getWidth() + 10;
            right = (mode == Mode.TOP_BAR
                    ? (undoButton == null ? frameRight : undoButton.getX())
                    : statusLeft) - 10;
        } else if (iconSlotX > 0 && addSectionButton != null) {
            left = iconSlotX + CELL + 8;
            right = (musicButton != null && musicButton.visible ? musicButton.getX() : addSectionButton.getX()) - 8;
        } else {
            return;
        }
        if (right - left < 40) {
            return;
        }

        if (oneShot) {
            Component inline = Notice.inlineMessage();
            if (inline != null) {
                int w = this.font.width(inline);
                if (w <= right - left) {
                    Notice.drawInline(g, this.font, (left + right) / 2 - w / 2, tipY);
                }
                return;
            }
            if (!Config.tabEditorTips()) {
                return;
            }
        }

        long now = System.currentTimeMillis();
        float fade = 1f;
        boolean animate = Config.animOn(Config.ANIM_CONTROL_TIPS);
        if (animate || oneShot) {
            while (now - tipStart >= TIP_STEP_MS) {
                tipStart += TIP_STEP_MS;
                if (!advanceTip()) {
                    return;
                }
            }
        }
        if (animate) {
            long phase = now - tipStart;
            if (phase < TIP_FADE_MS) {
                fade = phase / (float) TIP_FADE_MS;
            } else if (phase > TIP_FADE_MS + TIP_HOLD_MS) {
                fade = (TIP_STEP_MS - phase) / (float) TIP_FADE_MS;
            }
        } else if (!oneShot) {
            tipStart = now;
        }

        Component tip = Component.translatable(TIP_KEYS[tipIndex]);
        int width = this.font.width(tip);
        if (width > right - left) {
            return;
        }
        int centerX = (left + right) / 2;
        tipLeft = centerX - width / 2 - 4;
        tipRight = centerX + width / 2 + 4;

        boolean hovered = tipHovered;
        int alpha = Math.round((hovered ? 0xFF : 0xC0) * Mth.clamp(fade, 0f, 1f));
        if (alpha < 8) {
            return;
        }
        int color = MenuSkin.mixColor(MenuSkin.tint(TIP_BASE), accent(), hovered ? 0.85f : 0.55f);
        g.drawCenteredString(this.font, tip, centerX, tipY, (alpha << 24) | (color & 0x00FFFFFF));
    }

    // Tip cycling
    private boolean overTip(double mouseX, double mouseY) {
        return tipRight > tipLeft && mouseX >= tipLeft && mouseX < tipRight
                && mouseY >= tipY - 6 && mouseY < tipY + 14;
    }

    private void nextTip() {
        if (demo) {
            return;
        }
        tipStart = System.currentTimeMillis();
        advanceTip();
    }

    private boolean advanceTip() {
        tipIndex++;
        if (tipIndex < TIP_KEYS.length) {
            return true;
        }
        tipIndex = 0;
        if (mode == Mode.CLASSIC) {
            return true;
        }
        Config.setTabEditorTips(false);
        return false;
    }

    private void showTipsAgain() {
        if (demo) {
            return;
        }
        tipIndex = 0;
        tipStart = System.currentTimeMillis();
        Config.setTabEditorTips(true);
    }

    // Hover tooltip
    private void renderContentsTooltip(GuiGraphics g, int mouseX, int mouseY) {
        String hovered = null;
        if (inContents(mouseX, mouseY) && !overBin(mouseX, mouseY) && carried.isEmpty()) {
            Placed p = placedAt(mouseX, mouseY);
            if (p != null && !p.header() && p.entry().isItem()) {
                hovered = p.entry().item();
            }
        }
        if (hovered == null || !hovered.equals(hoverItem)) {
            hoverItem = hovered;
            hoverStart = System.currentTimeMillis();
            return;
        }
        if (System.currentTimeMillis() - hoverStart < HOVER_TOOLTIP_MS) {
            return;
        }
        ItemStack stack = ItemLibrary.stackOf(hovered);
        if (stack.isEmpty()) {
            return;
        }
        g.renderComponentTooltip(this.font, tooltipLines(stack), mouseX, mouseY);
    }

    private List<Component> tooltipLines(ItemStack stack) {
        List<Component> lines = new ArrayList<>(3);
        lines.add(stack.getHoverName());
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return lines;
        }
        lines.add(Component.literal(ModList.get().getModContainerById(id.getNamespace())
                        .map(container -> container.getModInfo().getDisplayName())
                        .orElse(id.getNamespace()))
                .withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
        if (this.minecraft.options.advancedItemTooltips) {
            lines.add(Component.literal(id.toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    // Contents drawing
    private void renderContentsPane(GuiGraphics g, TabLayout tab) {
        int cullTop = contentsScroll - CELL * 2;
        int cullBottom = contentsScroll + contentsH + CELL * 2;
        pendingHeaders.clear();
        SafeIcon.beginBatch();
        int first = firstPlacement(cullTop);
        for (int i = first; i < placed.size(); i++) {
            Placed p = placed.get(i);
            if (p.y() > cullBottom) {
                break;
            }
            if (dragging && dragButton == 0 && carriedSet.contains(p.entry())) {
                renderLandingSpot(g, p);
                continue;
            }
            float[] pos = slidePos(p.entry(), p.x(), p.y());
            int x = contentsX + INSET + Math.round(pos[0]);
            int y = contentsY + Math.round(pos[1]) - contentsScroll;
            if (y + HEADER_H < contentsY || y > contentsY + contentsH) {
                continue;
            }
            if (p.header()) {
                pendingHeaders.add(new HeaderDraw(p, x, y));
            } else {
                renderItemCell(g, p, x, y);
            }
        }
        SafeIcon.endBatch(g);
        IconAtlas.flushQuads(g);
    }

    private void renderLandingSpot(GuiGraphics g, Placed p) {
        if (binHot || iconHot) {
            return;
        }
        int x = contentsX + INSET + p.x();
        int y = contentsY + p.y() - contentsScroll;
        if (p.header()) {
            g.fill(x, y, x + Math.max(CELL, gridW), y + HEADER_H, LANDING_WASH);
        } else {
            drawCell(g, x, y);
            g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, LANDING_WASH);
        }
    }

    private void renderPendingHeaders(GuiGraphics g, TabLayout tab, int mouseX, int mouseY) {
        for (HeaderDraw header : pendingHeaders) {
            if (!heldForCut(header.placed())) {
                renderHeader(g, tab, header.placed(), header.x(), header.y(), mouseX, mouseY);
            }
        }
        for (HeaderDraw header : pendingHeaders) {
            if (heldForCut(header.placed())) {
                g.pose().pushPose();
                g.pose().translate(0f, 0f, HELD_Z);
                renderHeader(g, tab, header.placed(), header.x(), header.y(), mouseX, mouseY);
                if (binHot) {
                    g.fill(header.x(), header.y(), header.x() + Math.max(CELL, gridW), header.y() + HEADER_H,
                            REMOVE_DIM);
                }
                g.pose().popPose();
            }
        }
        pendingHeaders.clear();
    }

    private boolean heldForCut(Placed p) {
        return dragging && dragButton == 1 && carriedSet.contains(p.entry());
    }

    // Section header badges
    private int headerBadgeX() {
        return contentsX + INSET + Math.max(CELL, gridW) - BANNER_BADGE_W - 2;
    }

    private boolean overHeaderBadge(Placed p, double mouseX, double mouseY) {
        if (p == null || !p.header() || dragging) {
            return false;
        }
        int badgeX = headerBadgeX();
        int top = contentsY + p.y() - contentsScroll;
        return mouseX >= badgeX && mouseX < badgeX + BANNER_BADGE_W
                && mouseY >= top && mouseY < top + HEADER_H;
    }

    private void openSectionAppearance(TabLayout.Entry header) {
        TabLayout tab = tab();
        if (tab == null || demo) {
            return;
        }
        activeSection = header.section();
        ResourceLocation id = tab.sectionIdFor(header);
        Component title = Component.literal(sectionTitle(header));
        if (Config.classicOrganizerLayout()) {
            BannerEditor.open(this, id, title, false);
            return;
        }
        ModContainer container = ModList.get().getModContainerById(ReTabbed.MODID).orElseThrow();
        ScreenNav.push(this, () -> new SectionColorsScreen(this, container).editOnly(tabId, id, title));
    }

    private static String sectionTitle(TabLayout.Entry header) {
        return header.title() == null ? "Section" : header.title();
    }

    // Chrome drawing
    private void renderChrome(GuiGraphics g) {
        int maxScroll = maxContentsScroll();
        int fadeL = contentsX + INSET;
        int fadeR = contentsX + INSET + gridW;
        if (contentsScroll > 0) {
            g.fillGradient(RenderType.guiOverlay(), fadeL, contentsY, fadeR, contentsY + EDGE_FADE,
                    0x90000000, 0x00000000, 0);
        }
        if (contentsScroll < maxScroll) {
            g.fillGradient(RenderType.guiOverlay(), fadeL, contentsY + contentsH - EDGE_FADE, fadeR,
                    contentsY + contentsH, 0x00000000, 0x90000000, 0);
        }
        if (maxScroll > 0) {
            int trackX = contentsX + contentsW - 6;
            int thumbH = Math.max(16, Math.round((float) contentsH * contentsH / Math.max(1, contentsHeightPx)));
            float progress = Mth.clamp((float) (contentsScrollGlide.displayed() / maxScroll), 0f, 1f);
            int thumbY = contentsY + Math.round((contentsH - thumbH) * progress);
            Scrollbar.paint(g, trackX, contentsY, 6, contentsH, thumbY, thumbH, contentsScrollbarActive);
        }

        if (mode == Mode.CLASSIC) {
            renderContentSeams(g);
        }
        renderSplitter(g);
    }

    // Header drawing
    private void renderHeader(GuiGraphics g, TabLayout tab, Placed p, int x, int y, int mouseX, int mouseY) {
        int rowW = resizing || settling ? contentsW - INSET - 6 : gridW;
        int rowEnd = x + Math.max(CELL, rowW);
        boolean active = p.entry().section().equals(activeSection);
        ResourceLocation id = tab.sectionIdFor(p.entry());
        String title = p.entry().title() == null ? "Section" : p.entry().title();
        if (p.index() != renameEntry) {
            Runnable art = () -> {
                SectionBanner.drawFor(g, this.font, x, y, id, Component.literal(title), false);
                BannerTail.draw(g, id, Component.literal(title), x, y, rowEnd - 1);
            };
            if (menu != null && p.entry() == menuBanner) {
                SectionBanner.playing(art);
            } else {
                art.run();
            }
        }
        drawBannerFrame(g, x, y, rowEnd - x);
        if (heldForCut(p)) {
            g.fill(x + 1 + BANNER_W, y + 1, rowEnd - 1, y + HEADER_H - 1, LANDING_WASH);
        }
        if (active) {
            outline(g, x, y, rowEnd, y + HEADER_H, accent());
        }
        renderBannerBadge(g, p, y, mouseX, mouseY);
    }

    private void renderBannerBadge(GuiGraphics g, Placed p, int y, int mouseX, int mouseY) {
        if (dragging || resizing || settling || p.index() == renameEntry) {
            return;
        }
        boolean rowHovered = mouseY >= y && mouseY < y + HEADER_H
                && mouseX >= contentsX && mouseX < contentsX + contentsW;
        if (!rowHovered) {
            return;
        }
        int badgeX = headerBadgeX();
        if (badgeX <= contentsX + INSET) {
            return;
        }
        boolean hot = overHeaderBadge(p, mouseX, mouseY);
        int badgeY = y + (HEADER_H - BANNER_BADGE_W) / 2;
        ToolGlyph.PENCIL.drawDoubled(g, badgeX, badgeY, BANNER_BADGE_W, BANNER_BADGE_W,
                hot ? accent() : 0xFFFFFFFF, true);
    }

    // Item cells
    private void renderItemCell(GuiGraphics g, Placed p, int x, int y) {
        drawCell(g, x, y, activeSection != null && activeSection.equals(p.section()));

        ItemStack stack = ItemLibrary.stackOf(p.entry().item());
        float scale = popScale(p.entry());
        if (scale >= 0.999f) {
            if (!IconAtlas.queue(stack, x + 1, y + 1, Config.IconSurface.TAB_STUDIO)) {
                SafeIcon.batched(g, stack, x + 1, y + 1);
            }
        } else {
            float cx = x + CELL / 2f;
            float cy = y + CELL / 2f;
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0f);
            g.pose().scale(scale, scale, 1f);
            g.pose().translate(-cx, -cy, 0f);
            SafeIcon.render(g, stack, x + 1, y + 1);
            g.pose().popPose();
        }
        int wash = contentsHover.tint(MenuSkin.accent(ItemGridWidget.HOVER), p.index());
        if (wash != 0) {
            g.fill(RenderType.guiOverlay(), x + 1, y + 1, x + CELL - 1, y + CELL - 1, wash);
        }
    }

    // Trash and drag drawing
    private void renderTrashButton(GuiGraphics g, int mouseX, int mouseY) {
        int x = binX();
        int y = this.height - 22;
        int w = TRASH_W;
        int h = 18;
        boolean hot = dragging && binHot;
        if (!dragging) {
            GlassSkin.disabledBox(g, x, y, w, h, 1f);
        } else {
            GlassSkin.widgetBox(g, x, y, w, h, hot);
        }
        int color = hot ? GlassSkin.DANGER_LIT : dragging ? 0xFFFFFFFF : GlassSkin.disabledTextColor();
        ToolGlyph.TRASH.drawCentered(g, x, y, w, h, color, GlassSkin.shadow());
    }

    private void renderCarried(GuiGraphics g, int mouseX, int mouseY) {
        if (!dragging || carried.isEmpty()) {
            return;
        }
        if (dragButton == 1) {
            return;
        }
        TabLayout.Entry primary = carried.get(0);
        boolean section = primary.isSection();
        int limit = DragCard.capacity(section);
        List<ItemStack> shown = new ArrayList<>(Math.min(limit, carried.size()));
        int total = 0;
        for (TabLayout.Entry entry : carried) {
            if (entry.isItem()) {
                total++;
                if (shown.size() < limit) {
                    shown.add(ItemLibrary.stackOf(entry.item()));
                }
            }
        }
        TabLayout tab = tab();
        if (section && tab != null) {
            DragCard.section(g, this.font, mouseX, mouseY, tab.sectionIdFor(primary),
                    Component.literal(sectionTitle(primary)), shown, total);
        } else {
            DragCard.items(g, this.font, mouseX, mouseY, shown, total);
        }
    }
}
