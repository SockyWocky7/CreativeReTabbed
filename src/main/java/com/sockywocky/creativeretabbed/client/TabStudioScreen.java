package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.ReTabbed;
import org.lwjgl.glfw.GLFW;

public class TabStudioScreen extends Screen implements SwooshPanels {

    // Constants
    private static final long PRIME_BUDGET_NANOS = 10_000_000L;

    // Intro animation timing
    private static final long FADE_MS = 300;
    private static final long TITLE_SLIDE_MS = 500;
    private static final long SUB_DELAY_MS = 260;
    private static final long ROWS_DELAY_MS = 340;
    private static final long ROW_STAGGER_MS = 45;
    private static final int ROW_STAGGER_CAP = 8;
    private static final long[] WIDGET_DELAYS = {300, 420, 540, 660, 780};
    private static final long ANIM_TOTAL_MS = 1400;

    // Layout sizes
    private static final int OUTER = 6;
    private static final int PANEL_GAP = 6;
    private static final int SIDE_GUTTER = 26;
    private static final int SEARCH_H = 18;
    private static final int LIST_PAD = 8;
    private static final int ROW_H = 24;
    private static final int FULL_COLOR = 0xFFFFAA55;

    private static boolean introShown;

    // Tab groups in the list
    private enum Group {
        CUSTOM("creativeretabbed.tabs.group.custom"),
        EDITED("creativeretabbed.tabs.group.edited"),
        BAR("creativeretabbed.tabs.group.bar");

        private final String key;

        Group(String key) {
            this.key = key;
        }

        Component title() {
            return Component.translatable(key);
        }
    }

    // Widgets and list state
    private final Screen returnTo;
    private TabList list;
    private EditBox filterBox;
    private Button newTabButton;
    private Button arrangerButton;
    private final MenuTour tour;
    private final MenuPopup popup = new MenuPopup();
    private ResourceLocation hintRow;
    private String filterQuery = "";
    private double listScroll;

    // Background content priming
    private boolean contentsPrimed;
    private boolean priming;
    private int rowCount;
    private long primeStart;
    private boolean primeWorkDone;

    // Layout mode and sidebar
    private boolean classic;
    private GlassSidebar sidebar;
    private boolean tidy;
    private int listPad = LIST_PAD;
    private GlassSidebar.Row newTabRow;
    private GlassSidebar.Row arrangerRow;
    private final Map<Group, Integer> groupStarts = new EnumMap<>(Group.class);
    private final Map<Group, Integer> groupCounts = new EnumMap<>(Group.class);
    private Group jumpedGroup;

    // Music list
    private MusicPane musicPane;
    private ToolIconButton musicButton;
    private boolean musicOpen;
    private String musicQuery = "";

    // Bounds
    private int listX;
    private int listW;
    private int listTop;
    private int listBottom;
    private int sidebarX;
    private int sidebarW;
    private int contentX;
    private int contentW;
    private int panelTop;
    private int panelBottom;
    private int searchX;
    private int searchY;
    private int searchW;

    // Animation and tour state
    private long openedMillis = System.currentTimeMillis();
    private final List<AbstractWidget> fadingWidgets = new ArrayList<>();
    private final boolean playIntro;
    private final GlassArrow backArrow = new GlassArrow();
    private long frameNanos;
    private Component hoverTip;

    private final boolean demo;
    private ResourceLocation demoPicked;

    // Construction
    public TabStudioScreen(Screen returnTo) {
        this(returnTo, false);
    }

    private TabStudioScreen(Screen returnTo, boolean demo) {
        super(Component.translatable("creativeretabbed.tabs.title"));
        this.returnTo = returnTo;
        this.demo = demo;
        this.contentsPrimed = demo;
        this.playIntro = !demo && !introShown;
        introShown |= !demo;
        this.tour = new MenuTour(Config.Tour.STUDIO, () -> !priming && list != null && animationDone())
                .add(MenuTour.page("studio.welcome", MenuTour.Kind.ASK))
                .add(MenuTour.page("studio.arranger", MenuTour.Kind.PLAIN)
                        .above()
                        .target(this::arrangerRect))
                .add(MenuTour.page("studio.edit", MenuTour.Kind.LAST)
                        .pic(MenuTour.Pic.STUDIO_OPEN)
                        .target(this::firstUneditedRect)
                        .extra("studio.edit.unedited", "tab", this::firstUneditedName)
                        .onEnter(() -> list.reveal(firstUneditedIndex())));
    }

    // Demo hooks
    static TabStudioScreen demo(int width, int height) {
        TabStudioScreen screen = new TabStudioScreen(null, true);
        screen.init(Minecraft.getInstance(), width, height);
        screen.setFocused(null);
        return screen;
    }

    MenuTour.Rect demoRow(int index) {
        int seen = 0;
        for (int i = 0; i < list.children().size(); i++) {
            if (list.children().get(i) instanceof Row && seen++ == index) {
                return list.rowRect(i);
            }
        }
        return null;
    }

    ResourceLocation demoPicked() {
        return demoPicked;
    }

    // Tour target rectangles
    private MenuTour.Rect arrangerRect() {
        if (classic) {
            return MenuTour.Rect.of(arrangerButton);
        }
        return sidebar == null || arrangerRow == null ? null : MenuTour.Rect.of(sidebar.rowBounds(arrangerRow));
    }

    private MenuTour.Rect newTabRect() {
        if (classic) {
            return MenuTour.Rect.of(newTabButton);
        }
        return sidebar == null || newTabRow == null ? null : MenuTour.Rect.of(sidebar.rowBounds(newTabRow));
    }

    // First unedited tab lookup
    private int firstUneditedIndex() {
        if (list == null) {
            return -1;
        }
        List<Line> lines = list.children();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i) instanceof Row row && TabLayoutStore.byId(row.id) == null && TabLayout.slotOf(row.id) < 0) {
                return i;
            }
        }
        return -1;
    }

    private Row firstUnedited() {
        int index = firstUneditedIndex();
        return index < 0 ? null : (Row) list.children().get(index);
    }

    private MenuTour.Rect firstUneditedRect() {
        int index = firstUneditedIndex();
        return index < 0 ? newTabRect() : list.rowRect(index);
    }

    private Object firstUneditedName() {
        Row row = firstUnedited();
        return row == null ? null : row.name;
    }

    // Layout and widgets
    @Override
    protected void init() {
        if (!contentsPrimed && !priming) {
            priming = true;
            primeWorkDone = false;
            primeStart = System.currentTimeMillis();
        }
        if (list != null) {
            listScroll = list.getScrollAmount();
        }

        fadingWidgets.clear();
        newTabButton = null;
        arrangerButton = null;
        musicButton = null;
        classic = Config.classicOrganizerLayout();
        if (classic || !MusicNotificationSupport.showButton()) {
            musicOpen = false;
        }
        if (classic) {
            initClassic();
        } else {
            initPanels();
        }
    }

    // Classic layout
    private void initClassic() {
        listW = Math.min(400, this.width - 60);
        listX = (this.width - listW) / 2;
        listTop = 62;
        listBottom = this.height - 54;

        filterBox = new EditBox(this.font, listX, 40, listW, 18,
                Component.translatable("creativeretabbed.tabs.filter"));
        setUpFilter();
        addRenderableWidget(filterBox);
        fadingWidgets.add(filterBox);

        buildList(listW - 12);

        int fy = this.height - 48;
        int gap = 4;
        int each = (listW - gap) / 2;

        newTabButton = addRenderableWidget(GlassButton.of(
                        Component.translatable("creativeretabbed.tabs.newTab"), b -> createTab())
                .bounds(listX, fy, each, 20).build());
        fadingWidgets.add(newTabButton);
        arrangerButton = addRenderableWidget(GlassButton.of(
                        Component.translatable("creativeretabbed.tabs.arranger"), b -> openArranger())
                .bounds(listX + listW - each, fy, each, 20).build());
        fadingWidgets.add(arrangerButton);

        fadingWidgets.add(addRenderableWidget(GlassButton.of(Component.translatable("gui.done"), b -> onClose()).accent()
                .bounds(listX, fy + 24, listW, 20).build()));
    }

    // Panel layout
    private void initPanels() {
        sidebarW = GlassSidebar.widthFor(this.width);
        boolean sidebarRight = Config.colorsSidebarSide() == Config.SidebarSide.RIGHT;
        tidy = !Config.classicSectionListStyle();
        int outer = tidy ? MenuLayout.SPACE_WIDE : OUTER;
        int gap = tidy ? MenuLayout.SPACE_WIDE : PANEL_GAP;
        listPad = tidy ? GlassSidebar.TIDY_PAD : LIST_PAD;
        panelTop = outer;
        panelBottom = this.height - outer;
        contentW = this.width - sidebarW - gap - SIDE_GUTTER * 2;
        sidebarX = sidebarRight ? this.width - SIDE_GUTTER - sidebarW : SIDE_GUTTER;
        contentX = sidebarRight ? SIDE_GUTTER : SIDE_GUTTER + sidebarW + gap;

        listX = contentX + 1;
        listW = contentW - 2;
        listTop = panelTop + (tidy ? GlassSidebar.TIDY_HEADER_H + 2 : SEARCH_H + 12);
        listBottom = panelBottom - 4;
        searchX = contentX + listPad;
        searchY = panelTop + (tidy ? MenuLayout.SPACE_WIDE : 6);
        boolean music = !demo && MusicNotificationSupport.showButton();
        int headerRight = contentX + contentW - (tidy ? MenuLayout.SPACE_WIDE * 2 : LIST_PAD);
        searchW = headerRight - searchX - (music ? SEARCH_H + MenuLayout.SPACE_WIDE : 0);

        filterBox = new EditBox(this.font, searchX + 18, searchY + (SEARCH_H - 8) / 2, searchW - 24, SEARCH_H,
                Component.translatable("creativeretabbed.tabs.filter"));
        setUpFilter();
        filterBox.setBordered(false);
        addWidget(filterBox);

        buildList(listW - listPad * 2);
        buildSidebar();

        if (musicPane == null) {
            musicPane = new MusicPane(this, this.font, false, false);
        }
        musicPane.setBounds(contentX, listTop, contentW, listBottom - listTop, listPad);
        if (music) {
            musicButton = addRenderableWidget(MusicPane.discButton(headerRight - SEARCH_H, searchY, SEARCH_H,
                    () -> musicOpen, b -> toggleMusic()));
        }
    }

    // Filter and list building
    private void setUpFilter() {
        filterBox.setHint(Component.translatable(musicOpen
                ? "creativeretabbed.music.search" : "creativeretabbed.tabs.filter"));
        filterBox.setMaxLength(64);
        filterBox.setValue(musicOpen ? musicQuery : filterQuery);
        filterBox.setResponder(s -> {
            if (musicOpen) {
                musicQuery = s;
                musicPane.setFilter(s);
                return;
            }
            filterQuery = s;
            rebuildList();
        });
    }

    private void buildList(int rowWidth) {
        list = new TabList(this.minecraft, listW, listBottom - listTop, listTop, ROW_H, rowWidth);
        list.setX(listX);
        if (!musicOpen) {
            addRenderableWidget(list);
        }
        rebuildList();
        list.setScrollAmount(listScroll);
    }

    // Sidebar rows
    private void buildSidebar() {
        if (sidebar == null) {
            sidebar = new GlassSidebar(ModList.get().getModContainerById(ReTabbed.MODID).orElseThrow(),
                    this::onClose)
                    .title(this.title)
                    .theme("studio")
                    .shine(true)
                    .onUpdate(popup::openUpdate);
        }
        sidebar.tidy(tidy);
        List<GlassSidebar.Row> rows = sidebar.rows();
        rows.clear();
        for (Group group : Group.values()) {
            rows.add(GlassSidebar.Row.of(group.title(), () -> jumpTo(group))
                    .trailing(() -> Component.literal(String.valueOf(groupCounts.getOrDefault(group, 0))))
                    .active(() -> !musicOpen && topGroup() == group)
                    .enabled(() -> groupCounts.getOrDefault(group, 0) > 0, null));
        }
        rows.add(GlassSidebar.Row.gap());
        newTabRow = GlassSidebar.Row.of(Component.translatable("creativeretabbed.tabs.newTab"), this::createTab)
                .enabled(() -> TabLayoutStore.freeSlotCount() > 0,
                        Component.translatable("creativeretabbed.tabs.full"));
        rows.add(newTabRow);
        arrangerRow = GlassSidebar.Row.of(Component.translatable("creativeretabbed.tabs.arranger.open"),
                this::openArranger);
        rows.add(arrangerRow);
        rows.add(GlassSidebar.Row.gap());
        rows.add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.tour.replay"),
                        AllSettingsScreen::replayTours)
                .tooltip(Component.translatable("creativeretabbed.tour.replay.tooltip")));
        sidebar.setBounds(sidebarX, panelTop, sidebarW, panelBottom - panelTop);
    }

    // Navigation and group jumps
    private void openArranger() {
        if (demo) {
            return;
        }
        MenuTour.used(MenuTour.Spot.ARRANGER);
        ScreenNav.push(this, () -> new TabArrangerScreen());
    }

    private Group topGroup() {
        if (list == null || groupStarts.isEmpty()) {
            return null;
        }
        if (jumpedGroup != null && groupStarts.containsKey(jumpedGroup)) {
            return jumpedGroup;
        }
        int top = list.firstVisibleIndex();
        Group found = null;
        for (Map.Entry<Group, Integer> entry : groupStarts.entrySet()) {
            if (entry.getValue() <= top) {
                found = entry.getKey();
            }
        }
        return found;
    }

    private void toggleMusic() {
        if (demo) {
            return;
        }
        musicOpen = !musicOpen;
        musicQuery = "";
        musicPane.setFilter("");
        if (musicOpen) {
            musicPane.open();
        }
        rebuildWidgets();
    }

    private void jumpTo(Group group) {
        if (musicOpen) {
            toggleMusic();
        }
        if (!filterQuery.isEmpty() && filterBox != null) {
            filterBox.setValue("");
        }
        if (filterBox != null) {
            filterBox.setFocused(false);
        }
        Integer start = groupStarts.get(group);
        if (start != null && list != null) {
            list.glideTo(start);
            jumpedGroup = group;
        }
    }

    // Panels held during menu switches
    @Override
    public List<SwooshPanels.Panel> swooshPanels() {
        if (classic || priming) {
            return List.of();
        }
        return List.of(new Panel(sidebarX, panelTop, sidebarW, panelBottom - panelTop),
                new Panel(contentX, panelTop, contentW, panelBottom - panelTop));
    }

    // Back arrow and animation timing
    private void renderBackArrow(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = GlassArrow.leftX();
        int y = GlassArrow.top(this.height);
        boolean hovered = GlassArrow.containsEdge(mouseX, mouseY, false, this.width, this.height);
        backArrow.renderEdge(g, x, y, false, hovered, delta, 0f);
        if (hovered) {
            hoverTip = Component.translatable("creativeretabbed.colors.title");
        }
    }

    private boolean animationDone() {
        return !playIntro || System.currentTimeMillis() - openedMillis >= ANIM_TOTAL_MS;
    }

    private float animProgress(long delayMs, long durationMs) {
        if (!playIntro || !Config.animOn(Config.ANIM_MENU_ENTRANCE)) {
            return 1f;
        }
        float t = Mth.clamp((System.currentTimeMillis() - openedMillis - delayMs) / (float) durationMs, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    float rowAlpha(int rowIndex) {
        if (animationDone()) {
            return 1f;
        }
        return animProgress(ROWS_DELAY_MS + Math.min(rowIndex, ROW_STAGGER_CAP) * ROW_STAGGER_MS, FADE_MS);
    }

    static int mulAlpha(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * factor);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    // Priming and rebuilding rows
    private void advancePriming() {
        if (this.minecraft.level != null) {
            ClientRegistries.ensureTabContents();
            primeWorkDone = true;
        } else {
            primeWorkDone = ClientRegistries.advancePrime(PRIME_BUDGET_NANOS);
        }
        if (primeWorkDone) {
            rebuildList();
        }
    }

    private void rebuildList() {
        if (list == null) {
            return;
        }
        list.reset();
        rowCount = 0;
        jumpedGroup = null;
        groupStarts.clear();
        groupCounts.clear();
        for (Group group : Group.values()) {
            groupCounts.put(group, 0);
        }
        String query = filterQuery.trim().toLowerCase(Locale.ROOT);

        Map<Group, List<Row>> grouped = new LinkedHashMap<>();
        for (Group group : Group.values()) {
            grouped.put(group, new ArrayList<>());
        }

        for (CreativeModeTab tab : studioTabs()) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id == null) {
                continue;
            }
            TabLayout layout = TabLayoutStore.byId(id);
            String name = layout != null && layout.nameOverride() != null
                    ? layout.nameOverride()
                    : tab.getDisplayName().getString();
            Group group;
            if (TabLayout.slotOf(id) >= 0) {
                group = Group.CUSTOM;
            } else if (layout != null) {
                group = Group.EDITED;
            } else {
                group = Group.BAR;
            }
            groupCounts.merge(group, 1, Integer::sum);
            if (!matches(query, name, id)) {
                continue;
            }
            grouped.get(group).add(new Row(id, tab, name, sectionCountOf(id)));
        }

        boolean flat = !query.isEmpty();
        for (Map.Entry<Group, List<Row>> entry : grouped.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            if (!flat) {
                groupStarts.put(entry.getKey(), list.children().size());
                list.addEntry(new HeaderRow(entry.getKey().title(), entry.getValue().size()));
            }
            for (Row row : entry.getValue()) {
                list.addEntry(row);
                rowCount++;
            }
        }
    }

    // Tab data helpers
    private static List<CreativeModeTab> studioTabs() {
        Set<ResourceLocation> folded = TabArrangerScreen.foldedAway();
        List<CreativeModeTab> out = new ArrayList<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (CreativeModeTab tab : TabArrangerScreen.editableTabs()) {
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id == null || folded.contains(id)) {
                continue;
            }
            if (TabLayout.slotOf(id) >= 0 && TabLayoutStore.byId(id) == null) {
                continue;
            }
            if (seen.add(id)) {
                out.add(tab);
            }
        }
        return out;
    }

    static int sectionCountOf(ResourceLocation id) {
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(id);
        return sections == null ? 0 : sections.size();
    }

    private static boolean matches(String query, String name, ResourceLocation id) {
        if (query.isEmpty()) {
            return true;
        }
        if (query.startsWith("@")) {
            return id.getNamespace().contains(query.substring(1).trim());
        }
        return name.toLowerCase(Locale.ROOT).contains(query)
                || id.toString().toLowerCase(Locale.ROOT).contains(query);
    }

    // Creating tabs
    private void createTab() {
        if (demo) {
            return;
        }
        TabLayout tab = TabLayoutStore.createCustom(defaultName(), "minecraft:chest");
        if (tab == null) {
            return;
        }
        MenuTour.used(MenuTour.Spot.STUDIO_TAB);
        ScreenNav.push(this, () -> new TabEditorScreen(tab.id()));
    }

    private static String defaultName() {
        return Component.translatable("creativeretabbed.tabs.defaultTabName",
                TabLayoutStore.usedSlotCount() + 1).getString();
    }

    // Input
    private boolean panels() {
        return !classic && sidebar != null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (priming) {
            return false;
        }
        if (popup.mouseClicked(mouseX, mouseY, button) || tour.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0
                && GlassArrow.containsEdge(mouseX, mouseY, false, this.width, this.height)) {
            Feedback.click();
            onClose();
            return true;
        }
        if (panels() && button == 0 && sidebar.mouseClicked(mouseX, mouseY)) {
            filterBox.setFocused(false);
            setFocused(null);
            return true;
        }
        if (musicOpen && musicPane.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (popup.mouseDragged(mouseY) || (panels() && sidebar.mouseDragged(mouseY))) {
            return true;
        }
        if (musicOpen && musicPane.mouseDragged(mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        popup.mouseReleased();
        if (panels()) {
            sidebar.mouseReleased();
        }
        if (musicPane != null) {
            musicPane.mouseReleased();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popup.keyPressed(keyCode) || tour.keyPressed(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && musicOpen) {
            toggleMusic();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return !popup.isOpen() && !tour.blocksTyping() && super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (popup.mouseScrolled(scrollY) || tour.covers(mouseX, mouseY)) {
            return true;
        }
        if (panels() && !priming && sidebar.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (musicOpen && musicPane.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        MenuTour.leave(Config.Tour.STUDIO);
        tour.close();
        super.removed();
    }

    @Override
    public void onClose() {
        if (demo) {
            return;
        }
        ScreenSwoosh.pull(() -> returnTo, returnTo instanceof SwooshPanels);
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!demo) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
        }
        if (!classic && !priming) {
            GlassSkin.panel(g, contentX, panelTop, contentW, panelBottom - panelTop);
        }
    }

    @Override
    public void render(GuiGraphics g, int realMouseX, int realMouseY, float partialTick) {
        boolean covered = !demo && (popup.isOpen() || tour.covers(realMouseX, realMouseY));
        int mouseX = covered ? -1 : realMouseX;
        int mouseY = covered ? -1 : realMouseY;
        if (priming) {
            renderPriming(g, mouseX, mouseY, partialTick);
            return;
        }

        hoverTip = null;
        if (musicOpen && !MusicNotificationSupport.showButton()) {
            toggleMusic();
        }
        float pulse = MenuTour.hintPulse(MenuTour.Spot.STUDIO_TAB);
        Row hinted = pulse > 0f ? firstUnedited() : null;
        hintRow = hinted == null ? null : hinted.id;
        long now = System.nanoTime();
        float delta = frameNanos == 0 ? 0f : Math.min(0.25f, (now - frameNanos) / 1_000_000_000f);
        frameNanos = now;

        int free = TabLayoutStore.freeSlotCount();
        Component sub = free > 0
                ? Component.translatable("creativeretabbed.tabs.count",
                        rowCount, TabLayoutStore.usedSlotCount(), free)
                : Component.translatable("creativeretabbed.tabs.full");
        if (classic) {
            newTabButton.active = free > 0;
            if (!animationDone()) {
                for (int i = 0; i < fadingWidgets.size(); i++) {
                    long delay = WIDGET_DELAYS[Math.min(i, WIDGET_DELAYS.length - 1)];
                    fadingWidgets.get(i).setAlpha(Math.max(animProgress(delay, FADE_MS), 0.04f));
                }
            }
        }
        super.render(g, mouseX, mouseY, partialTick);

        if (classic) {
            renderClassicHeading(g, sub, free);
        } else {
            sidebar.layout();
            sidebar.render(g, this.font, mouseX, mouseY);
            renderContentChrome(g, mouseX, mouseY);
            if (musicOpen) {
                musicPane.render(g, mouseX, mouseY, partialTick);
                if (musicPane.hoverTip() != null) {
                    hoverTip = musicPane.hoverTip();
                }
            }
        }

        if (rowCount == 0 && !musicOpen) {
            int centerX = classic ? this.width / 2 : contentX + contentW / 2;
            int centerY = classic ? this.height / 2 - 4 : listTop + (listBottom - listTop) / 2 - 4;
            int alpha = Math.round(255 * animProgress(SUB_DELAY_MS, FADE_MS));
            if (alpha >= 8) {
                g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.empty"),
                        centerX, centerY, mulAlpha(0xFFAAAAAA, alpha / 255f));
            }
        }

        renderBackArrow(g, mouseX, mouseY, delta);
        if (pulse > 0f && hinted == null) {
            ScreenSwoosh.inPanel(g, sidebarX, panelTop, sidebarW, panelBottom - panelTop, () ->
                    MenuTour.pulseOutline(g, newTabRect(), pulse));
        }
        ScreenSwoosh.inPanel(g, sidebarX, panelTop, sidebarW, panelBottom - panelTop, () ->
                MenuTour.pulseOutline(g, arrangerRect(), MenuTour.hintPulse(MenuTour.Spot.ARRANGER)));
        if (!demo) {
            ScreenSwoosh.pinned(g, () -> {
                tour.render(g, this.font, this.width, this.height, realMouseX, realMouseY);
                popup.render(g, this.font, this.width, this.height, realMouseX, realMouseY);
            });
        }
        Component tip = hoverTip;
        if (tip == null && panels()) {
            tip = sidebar.hoverTip();
        }
        if (tip != null) {
            ScreenSwoosh.tooltip(g, this.font, tip, mouseX, mouseY);
        }
    }

    // Loading screen
    private void renderPriming(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        int spinX = classic ? listX : 0;
        int spinW = classic ? listW : this.width;
        g.drawCenteredString(this.font, this.title, this.width / 2, classic ? 12 : 16, 0xFFFFFFFF);
        long elapsed = System.currentTimeMillis() - primeStart;
        LoadingSpinner.renderCentered(g, spinX, listTop, spinW, listBottom - listTop, elapsed);
        g.drawCenteredString(this.font, Component.translatable("creativeretabbed.tabs.loading"),
                this.width / 2, listTop + (listBottom - listTop) / 2 + LoadingSpinner.labelOffset(),
                0xFF8A9AA8);
        if (!primeWorkDone) {
            advancePriming();
        }
        if (primeWorkDone) {
            priming = false;
            contentsPrimed = true;
            openedMillis = System.currentTimeMillis();
        }
    }

    // Heading and search bar
    private void renderClassicHeading(GuiGraphics g, Component sub, int free) {
        float slide = animProgress(0, TITLE_SLIDE_MS);
        int titleY = Math.round(-20 + (12 - -20) * slide);
        int titleAlpha = Math.round(255 * slide);
        if (titleAlpha >= 8) {
            g.drawCenteredString(this.font, this.title, this.width / 2, titleY,
                    (titleAlpha << 24) | 0x00FFFFFF);
        }
        int subAlpha = Math.round(255 * animProgress(SUB_DELAY_MS, FADE_MS));
        if (subAlpha >= 8) {
            g.drawCenteredString(this.font, sub, this.width / 2, 26,
                    mulAlpha(free > 0 ? 0xFFAAAAAA : FULL_COLOR, subAlpha / 255f));
        }
    }

    private void renderContentChrome(GuiGraphics g, int mouseX, int mouseY) {
        GlassSkin.textField(g, searchX, searchY, searchW, SEARCH_H, filterBox.isFocused());
        GlassSidebar.magnifier(g, searchX + 6, searchY + 6, GlassSkin.bodyTextColor());
        filterBox.setX(searchX + 18);
        filterBox.setY(searchY + (SEARCH_H - 8) / 2);
        filterBox.setWidth(searchW - 24);
        filterBox.render(g, mouseX, mouseY, 0f);
    }

    // List rows
    private abstract class Line extends ContainerObjectSelectionList.Entry<Line> {

        @Override
        public List<? extends GuiEventListener> children() {
            return RowChildren.none();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return RowChildren.none();
        }
    }

    // Group header row
    private class HeaderRow extends Line {

        private final Component label;
        private final int count;

        HeaderRow(Component label, int count) {
            this.label = label;
            this.count = count;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                int mouseX, int mouseY, boolean hovered, float partialTick) {
            float alpha = TabStudioScreen.this.rowAlpha(index);
            if (alpha <= 0.03f) {
                return;
            }
            if (!classic) {
                GlassSkin.header(g, TabStudioScreen.this.font, label, left, top + (rowHeight - 8) / 2,
                        rowWidth, alpha);
                return;
            }
            g.fill(left, top + rowHeight - 1, left + rowWidth, top + rowHeight,
                    mulAlpha(MenuSkin.accent(0x30FFFFFF), alpha));
            g.drawString(TabStudioScreen.this.font, label, left + 2, top + rowHeight - 11,
                    mulAlpha(MenuSkin.accent(0xFF8A9AA8), alpha));
            String n = String.valueOf(count);
            int w = TabStudioScreen.this.font.width(n);
            g.drawString(TabStudioScreen.this.font, n, left + rowWidth - w - 2, top + rowHeight - 11,
                    mulAlpha(0xFF5C656F, alpha));
        }
    }

    // Creative tab row
    private class Row extends Line {

        private final ResourceLocation id;
        private final CreativeModeTab tab;
        private final String name;
        private final int sections;

        Row(ResourceLocation id, CreativeModeTab tab, String name, int sections) {
            this.id = id;
            this.tab = tab;
            this.name = name;
            this.sections = sections;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            if (demo) {
                demoPicked = id;
                return true;
            }
            MenuTour.used(MenuTour.Spot.STUDIO_TAB);
            TabEditorScreen.open(TabStudioScreen.this, id);
            return true;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                int mouseX, int mouseY, boolean hovered, float partialTick) {
            float alpha = TabStudioScreen.this.rowAlpha(index);
            if (alpha <= 0.03f) {
                return;
            }
            int wash = rowHover.tint(0x30FFFFFF, id);
            if (wash != 0) {
                g.fill(left, top, left + rowWidth, top + rowHeight, mulAlpha(wash, alpha));
            }
            float pulse = id.equals(TabStudioScreen.this.hintRow) ? MenuTour.hintPulse(MenuTour.Spot.STUDIO_TAB) : 0f;
            if (pulse > 0f) {
                g.fill(left, top, left + rowWidth, top + rowHeight, mulAlpha(GlassSkin.accentBright(0x30), alpha * pulse));
            }
            TabLayout layout = TabLayoutStore.byId(id);
            boolean custom = layout != null && layout.isCustom();

            g.setColor(1f, 1f, 1f, alpha);
            SafeIcon.render(g, custom ? layout.iconStack() : SafeIcon.of(tab),
                    left + 4, top + (rowHeight - 16) / 2);
            g.setColor(1f, 1f, 1f, 1f);
            String label = custom ? layout.displayName() : name;
            int labelColor = custom || layout != null ? 0xFFFFFFFF : 0xFFC8C8C8;
            if (pulse > 0f) {
                labelColor = MenuSkin.mixColor(labelColor, GlassSkin.accentBright(), pulse);
            }
            g.drawString(TabStudioScreen.this.font, label, left + 26,
                    top + (rowHeight - 8) / 2, mulAlpha(labelColor, alpha));

            Component meta;
            if (custom) {
                meta = Component.translatable("creativeretabbed.tabs.rowMeta",
                        layout.itemCount(), layout.sectionCount());
            } else if (sections > 1) {
                meta = Component.translatable("creativeretabbed.tabs.rowMeta",
                        tab.getDisplayItems() == null ? 0 : tab.getDisplayItems().size(), sections);
            } else {
                meta = Component.translatable("creativeretabbed.tabs.rowVanilla",
                        tab.getDisplayItems() == null ? 0 : tab.getDisplayItems().size());
            }
            int metaW = TabStudioScreen.this.font.width(meta);
            if (!demo || 26 + TabStudioScreen.this.font.width(label) + 8 < rowWidth - metaW - 6) {
                g.drawString(TabStudioScreen.this.font, meta, left + rowWidth - metaW - 6,
                        top + (rowHeight - 8) / 2, mulAlpha(layout != null ? 0xFFAAAAAA : 0xFF808080, alpha));
            }
        }

    }

    // Hover fade for rows
    private final HoverFade rowHover = new HoverFade();

    // Scrolling list of tabs
    private class TabList extends ContainerObjectSelectionList<Line> {

        private final ListGlide glide = new ListGlide();
        private final int rowWidth;

        // Construction
        TabList(Minecraft mc, int width, int height, int top, int itemHeight, int rowWidth) {
            super(mc, width, height, top, itemHeight);
            this.rowWidth = rowWidth;
        }

        // Entries
        void reset() {
            clearEntries();
        }

        @Override
        public int addEntry(Line entry) {
            return super.addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return rowWidth;
        }

        // Scrolling and positions
        int firstVisibleIndex() {
            return Math.max(0, (int) ((getScrollAmount() + this.itemHeight / 2.0) / this.itemHeight));
        }

        void glideTo(int index) {
            glide.beginScroll(this);
            setScrollAmount(index * (double) this.itemHeight);
            glide.endScroll(this);
        }

        MenuTour.Rect rowRect(int index) {
            if (index < 0 || index >= getItemCount()) {
                return null;
            }
            int top = getRowTop(index);
            if (top < getY() || top + this.itemHeight > getBottom()) {
                return null;
            }
            return new MenuTour.Rect(getRowLeft(), top, getRowWidth(), this.itemHeight);
        }

        void reveal(int index) {
            if (index < 0 || rowRect(index) != null) {
                return;
            }
            setScrollAmount(index * (double) this.itemHeight - (this.height - this.itemHeight) / 2.0);
        }

        // Input
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            jumpedGroup = null;
            return glide.wheel(this, scrollY);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            jumpedGroup = null;
            glide.beginScroll(this);
            boolean handled = super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            glide.endScroll(this);
            return handled;
        }

        // Rendering
        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            glide.beforeRender(this);
            Line at = isMouseOver(mouseX, mouseY) ? getEntryAtPosition(mouseX, mouseY) : null;
            rowHover.frame(at instanceof Row row ? row.id : null);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }
    }
}
