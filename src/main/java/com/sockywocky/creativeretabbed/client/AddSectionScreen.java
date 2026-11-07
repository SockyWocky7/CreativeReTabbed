package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.AddonDetection;
import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.HubHosts;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.LayoutApplier;
import com.sockywocky.creativeretabbed.LegacyLane;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.ReTabbed;

public class AddSectionScreen extends Screen implements EmbeddedPane {
    // Modes
    private enum Mode { SUB, MAIN }

    // Mirror parts
    enum Part { MODE, HUB, LIST, FILTER }

    // Constants
    private static final int PANEL_W = 400;
    private static final int PAD = 10;
    private static final int BUTTON_H = 18;
    private static final int TITLE_Y = 16;
    private static final int CHROME_Y = 36;
    private static final int FILTER_W = 92;
    private static final float TITLE_SCALE = 1.6f;

    private static final int BAND_H = 26;
    private static final long TOUR_DELAY_MS = 350;
    private static final int MIRROR_ROWS = 8;

    // State
    private int panelW = PANEL_W;
    private boolean showPlaced = true;
    private boolean embedded;
    private int embedX;
    private int embedY;
    private int embedW;
    private int embedH;
    private int chromeY = CHROME_Y;
    private Runnable onEmbeddedDone;
    private Runnable onEmbeddedChanged;
    private Component hoverTip;
    private final long openedAt = System.currentTimeMillis();
    private final boolean mirror;
    private final Set<ResourceLocation> mirrorPlaced = new HashSet<>();
    private List<ResourceLocation> mirrorHubs;
    private GlassButton modeButton;
    private CycleActionButton hubButton;
    private GlassToggle placedToggle;
    private final MenuTour tour = new MenuTour(Config.Tour.ADD_SECTION, this::tourReady)
            .add(MenuTour.page("addSection.welcome", MenuTour.Kind.ASK))
            .add(MenuTour.page("addSection.list", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.ADD_PICK)
                    .target(this::listRect)
                    .anchor(() -> mirrorRow(0)))
            .add(MenuTour.page("addSection.hub", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.ADD_HUB)
                    .target(() -> MenuTour.Rect.of(hubButton))
                    .when(() -> hubButton != null))
            .add(MenuTour.page("addSection.mode", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.ADD_MODE)
                    .target(() -> MenuTour.Rect.of(modeButton)))
            .add(MenuTour.page("addSection.filter", MenuTour.Kind.LAST)
                    .target(this::filterRect));

    // Embedding
    @Override
    public void onEmbeddedChanged(Runnable listener) {
        this.onEmbeddedChanged = listener;
    }

    @Override
    public void embedInto(int x, int y, int width, int height, Runnable onDone) {
        this.embedded = true;
        this.embedX = x;
        this.embedY = y;
        this.embedW = width;
        this.embedH = height;
        this.onEmbeddedDone = onDone;
    }

    // Embedded area
    private int areaX() {
        return embedded ? embedX : 0;
    }

    private int areaW() {
        return embedded ? embedW : this.width;
    }

    private int areaCenterX() {
        return areaX() + areaW() / 2;
    }

    // Hub and list state
    private ResourceLocation currentHub;
    private Mode mode = Mode.SUB;
    private String searchQuery = "";
    private EditBox searchBox;
    private CandidateList list;

    // Chrome bounds
    private int chromeX;
    private int chromeW;
    private int chromeH;
    private int searchX;
    private int searchY;
    private int searchW;

    // Construction
    public AddSectionScreen() {
        this(false);
    }

    private AddSectionScreen(boolean mirror) {
        super(Component.translatable("creativeretabbed.addsection.title"));
        this.mirror = mirror;
        this.currentHub = mirror ? (mirrorHubs().isEmpty() ? null : mirrorHubs().get(0)) : firstHub();
    }

    // Mirror preview
    static AddSectionScreen mirror(int width, int height) {
        AddSectionScreen screen = new AddSectionScreen(true);
        screen.embedInto(0, 0, width, height, () -> {});
        screen.init(Minecraft.getInstance(), width, height);
        return screen;
    }

    MenuTour.Rect mirrorPart(Part part) {
        return switch (part) {
            case MODE -> MenuTour.Rect.of(modeButton);
            case HUB -> MenuTour.Rect.of(hubButton);
            case LIST -> listRect();
            case FILTER -> filterRect();
        };
    }

    MenuTour.Rect mirrorRow(int index) {
        return list == null ? null : list.rowRect(index);
    }

    // Tour
    private boolean tourReady() {
        return !mirror && list != null && System.currentTimeMillis() - openedAt > TOUR_DELAY_MS;
    }

    private MenuTour.Rect listRect() {
        return list == null ? null : new MenuTour.Rect(list.getX(), list.getY(), list.getWidth(), list.getHeight());
    }

    private MenuTour.Rect filterRect() {
        return searchBox == null ? null
                : new MenuTour.Rect(searchX, searchY, searchW, BUTTON_H).union(MenuTour.Rect.of(placedToggle));
    }

    @Override
    public void renderTour(GuiGraphics g, int mouseX, int mouseY) {
        tour.render(g, this.font, this.width, this.height, mouseX, mouseY);
    }

    @Override
    public boolean tourCovers(double mouseX, double mouseY) {
        return tour.covers(mouseX, mouseY);
    }

    @Override
    public boolean tourClicked(double mouseX, double mouseY, int button) {
        return tour.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean tourKey(int keyCode) {
        return tour.keyPressed(keyCode);
    }

    @Override
    public boolean tourBlocksTyping() {
        return tour.blocksTyping();
    }

    // Input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!embedded && tour.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!embedded && tour.covers(mouseX, mouseY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!embedded && tour.keyPressed(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!embedded && tour.blocksTyping()) {
            return false;
        }
        return super.charTyped(codePoint, modifiers);
    }

    // Lifecycle
    @Override
    public void removed() {
        tour.close();
        super.removed();
    }

    // Mirror candidates
    private List<ResourceLocation> mirrorHubs() {
        if (mirrorHubs == null) {
            List<ResourceLocation> out = new ArrayList<>(SectionCatalog.knownHubs());
            out.sort(Comparator.comparing(id -> nameOf(id).getString(), String.CASE_INSENSITIVE_ORDER));
            for (var entry : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
                if (out.size() >= 3) {
                    break;
                }
                ResourceLocation id = entry.getKey().location();
                if ("minecraft".equals(id.getNamespace()) && entry.getValue().getType() == CreativeModeTab.Type.CATEGORY
                        && !out.contains(id) && !nameOf(id).getString().isBlank()) {
                    out.add(id);
                }
            }
            mirrorHubs = out;
        }
        return mirrorHubs;
    }

    private List<Candidate> mirrorCandidates() {
        List<ResourceLocation> hubs = mirrorHubs();
        List<ResourceLocation> modded = new ArrayList<>();
        List<ResourceLocation> vanilla = new ArrayList<>();
        for (var entry : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            if (entry.getValue().getType() != CreativeModeTab.Type.CATEGORY || hubs.contains(id)
                    || nameOf(id).getString().isBlank()) {
                continue;
            }
            ("minecraft".equals(id.getNamespace()) ? vanilla : modded).add(id);
        }
        Comparator<ResourceLocation> byName =
                Comparator.comparing(id -> nameOf(id).getString(), String.CASE_INSENSITIVE_ORDER);
        modded.sort(byName);
        vanilla.sort(byName);
        modded.addAll(vanilla);
        List<Candidate> out = new ArrayList<>(MIRROR_ROWS);
        for (ResourceLocation id : modded) {
            if (out.size() >= MIRROR_ROWS) {
                break;
            }
            if (showPlaced || !mirrorPlaced.contains(id)) {
                out.add(new Candidate(id, null));
            }
        }
        return out;
    }

    // Hub selection
    private static ResourceLocation firstHub() {
        Set<ResourceLocation> known = SectionCatalog.knownHubs();
        ResourceLocation createHub = ReTabbed.createPresent() ? ReTabbed.defaultHub() : null;
        if (createHub != null && known.contains(createHub)) {
            return createHub;
        }
        return known.stream()
                .min(Comparator.comparing(id -> nameOf(id).getString(), String.CASE_INSENSITIVE_ORDER))
                .orElse(null);
    }

    private boolean showHubPicker() {
        return mode == Mode.SUB && currentHub != null;
    }

    // Widgets
    @Override
    protected void init() {
        panelW = Math.min(PANEL_W, areaW() - (embedded ? PAD * 4 : 60));
        int panelX = areaX() + (areaW() - panelW) / 2;
        int half = MenuLayout.split(panelW, 2);

        chromeX = embedded ? areaX() : panelX - PAD;
        chromeW = embedded ? areaW() : panelW + PAD * 2;
        chromeY = embedded ? embedY : CHROME_Y;
        chromeH = embedded ? embedH : this.height - 6 - chromeY;
        int rowTop = chromeY + PAD + (embedded ? BAND_H : 0);

        hubButton = null;
        if (showHubPicker()) {
            modeButton = addRenderableWidget(
                    new GlassButton(panelX, rowTop, half, BUTTON_H, modeLabel(), b -> toggleMode()));
            hubButton = new CycleActionButton(panelX + panelW - half, rowTop, half, BUTTON_H,
                    hubLabel(),
                    () -> {
                        currentHub = cycleHub(currentHub, 1);
                        rebuildWidgets();
                    },
                    () -> {
                        currentHub = cycleHub(currentHub, -1);
                        rebuildWidgets();
                    });
            hubButton.setTooltip(Tooltip.create(
                    Component.translatable("creativeretabbed.addsection.hub.cycleHint")));
            addRenderableWidget(hubButton);
        } else {
            modeButton = addRenderableWidget(
                    new GlassButton(panelX, rowTop, panelW, BUTTON_H, modeLabel(), b -> toggleMode()));
        }

        searchY = rowTop + BUTTON_H + MenuLayout.GAP;
        searchX = panelX;
        searchW = panelW - FILTER_W - MenuLayout.GAP;
        placedToggle = new GlassToggle(panelX + panelW - FILTER_W,
                searchY + (BUTTON_H - GlassToggle.HEIGHT) / 2,
                Component.translatable("creativeretabbed.addsection.showPlaced"), showPlaced,
                checked -> {
                    showPlaced = checked;
                    refreshList(list == null ? 0 : list.getScrollAmount());
                });
        placedToggle.key(mirror ? "crt:addSectionShowPlaced.mirror" : "crt:addSectionShowPlaced");
        placedToggle.setWidth(FILTER_W);
        addRenderableWidget(placedToggle);

        searchBox = new EditBox(this.font, searchX + 18, searchY, searchW - 24, BUTTON_H,
                Component.translatable("creativeretabbed.addsection.search"));
        searchBox.setHint(Component.translatable("creativeretabbed.addsection.search"));
        searchBox.setBordered(false);
        searchBox.setValue(searchQuery);
        searchBox.setResponder(s -> {
            searchQuery = s;
            refreshList(0);
        });
        addWidget(searchBox);

        int doneY = chromeY + chromeH - PAD - BUTTON_H;
        int listTop = searchY + BUTTON_H + 8;
        int listBottom = doneY - 8;

        list = new CandidateList(this.minecraft, panelW, listBottom - listTop, listTop, 20);
        list.setX(panelX);
        for (Candidate candidate : candidates()) {
            list.add(candidate);
        }
        addRenderableWidget(list);

        addRenderableWidget(new GlassButton(panelX, doneY, panelW, BUTTON_H,
                Component.translatable("gui.done"), b -> onClose()).style(GlassButton.Style.ACCENT));
    }

    // Helpers
    private void toggleMode() {
        mode = mode == Mode.SUB ? Mode.MAIN : Mode.SUB;
        rebuildWidgets();
    }

    private void refreshList(double scrollAmount) {
        list.setEntries(candidates());
        list.setScrollAmount(scrollAmount);
    }

    private Component modeLabel() {
        String key = mode == Mode.SUB ? "creativeretabbed.addsection.mode.sub" : "creativeretabbed.addsection.mode.main";
        return Component.translatable("creativeretabbed.addsection.mode").append(": ").append(Component.translatable(key));
    }

    private Component hubLabel() {
        return Component.translatable("creativeretabbed.addsection.hub").append(": ").append(nameOf(currentHub));
    }

    private ResourceLocation cycleHub(ResourceLocation current, int step) {
        List<ResourceLocation> hubs = mirror ? mirrorHubs() : SectionCatalog.knownHubs().stream()
                .sorted(Comparator.comparing(id -> nameOf(id).getString(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (hubs.isEmpty()) {
            return current;
        }
        int index = hubs.indexOf(current);
        return hubs.get(Math.floorMod(index + step, hubs.size()));
    }

    // Candidates
    private record Candidate(ResourceLocation id, Component blockedReason) {
        boolean addable() {
            return blockedReason == null;
        }
    }

    private List<Candidate> candidates() {
        if (mirror) {
            return mirrorCandidates();
        }
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        Set<ResourceLocation> knownHubs = SectionCatalog.knownHubs();
        Map<ResourceLocation, Component> names = new HashMap<>();
        List<ResourceLocation> out = new ArrayList<>();
        List<ResourceLocation> blocked = new ArrayList<>();
        for (var entry : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            Component name = nameOf(id);
            if (name.getString().isBlank()) {
                continue;
            }
            if (!query.isEmpty() && !matches(id, name, query)) {
                continue;
            }
            boolean eligible = mode == Mode.SUB
                    ? AddonDetection.isSubSectionCandidate(id, knownHubs)
                    : AddonDetection.isHubPromotionCandidate(id, knownHubs);
            if (!eligible) {
                if (!query.isEmpty()) {
                    names.put(id, name);
                    blocked.add(id);
                }
                continue;
            }
            if (!showPlaced && AddonDetection.isPlaced(id)) {
                continue;
            }
            names.put(id, name);
            out.add(id);
        }
        Comparator<ResourceLocation> byName =
                (a, b) -> names.get(a).getString().compareToIgnoreCase(names.get(b).getString());
        out.sort(byName);
        blocked.sort(byName);
        List<Candidate> candidates = new ArrayList<>(out.size() + blocked.size());
        for (ResourceLocation id : out) {
            candidates.add(new Candidate(id, null));
        }
        for (ResourceLocation id : blocked) {
            candidates.add(new Candidate(id, blockedReason(id, knownHubs)));
        }
        return candidates;
    }

    private static boolean matches(ResourceLocation id, Component name, String query) {
        return name.getString().toLowerCase(Locale.ROOT).contains(query)
                || id.toString().toLowerCase(Locale.ROOT).contains(query);
    }

    private Component blockedReason(ResourceLocation id, Set<ResourceLocation> knownHubs) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null || tab.getType() != CreativeModeTab.Type.CATEGORY) {
            return Component.translatable("creativeretabbed.addsection.blocked.notCategory");
        }
        if ("minecraft".equals(id.getNamespace())) {
            return Component.translatable("creativeretabbed.addsection.blocked.vanilla");
        }
        if (AddonDetection.isUnusedCustomSlot(id)) {
            return Component.translatable("creativeretabbed.addsection.blocked.emptySlot");
        }
        if (Config.isBuiltinExcluded(id)) {
            return Component.translatable("creativeretabbed.addsection.blocked.builtinExcluded");
        }
        if (knownHubs.contains(id)) {
            return id.equals(ReTabbed.defaultHub())
                    ? Component.translatable("creativeretabbed.addsection.blocked.defaultHub")
                    : Component.translatable("creativeretabbed.addsection.blocked.alreadyMain");
        }
        return Component.translatable("creativeretabbed.addsection.blocked.generic");
    }

    private static Component nameOf(ResourceLocation id) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        return tab != null ? tab.getDisplayName() : Component.literal(id.toString());
    }

    // Adding sections
    private void pick(ResourceLocation id) {
        double scroll = list.getScrollAmount();
        if (mirror) {
            mirrorPlaced.add(id);
            refreshList(scroll);
            return;
        }
        if (mode == Mode.SUB) {
            addSubSection(id);
        } else {
            addMainSection(id);
        }
        refreshList(scroll);
        if (onEmbeddedChanged != null) {
            onEmbeddedChanged.run();
        }
    }

    private void addSubSection(ResourceLocation id) {
        if (currentHub == null) {
            return;
        }
        Config.addForceInclude(id);
        Config.removeForceExclude(id);
        foldIntoLayout(id);
        Config.routeTo(id, currentHub);
        AbsorbedTabs.IDS.add(id);
        LiveColors.remove(id);
        Section<?> section = ReTabbed.sectionFromLiveTab(id);
        if (section != null) {
            FancyTabSections.addSection(currentHub, section);
        }
        ReTabbed.refreshTabLayout(ClientRegistries.displayParams());
    }

    private boolean foldIntoLayout(ResourceLocation id) {
        TabLayout layout = TabLayoutStore.byId(currentHub);
        if (layout == null || layout.sectionCount() == 0) {
            return false;
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab == null) {
            return false;
        }
        TabLayout updated = layout.withTabFolded(id, nameOf(id).getString(),
                LayoutApplier.producedIds(tab.getDisplayItems()));
        if (updated == layout) {
            return false;
        }
        TabLayoutStore.put(updated);
        return true;
    }

    private void addMainSection(ResourceLocation id) {
        HubHosts.release(id);
        Config.addExtraMainSection(id);
        Config.removeForceExclude(id);
        ReTabbed.MANAGED_PARENTS.add(id);
        LiveColors.remove(id);
        if (!FancyTabSections.REGISTERED_TABS.containsKey(id)) {
            Section<?> section = ReTabbed.sectionFromLiveTab(id);
            if (section != null) {
                FancyTabSections.addSection(id, section);
            }
        }
        ReTabbed.refreshTabLayout(ClientRegistries.displayParams());
    }

    // Closing
    @Override
    public void onClose() {
        if (embedded) {
            onEmbeddedDone.run();
            return;
        }
        ScreenNav.back();
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (embedded) {
            return;
        }
        super.renderBackground(g, mouseX, mouseY, partialTick);
        GlassSkin.panel(g, chromeX, chromeY, chromeW, chromeH);
    }

    @Override
    public void render(GuiGraphics g, int realMouseX, int realMouseY, float partialTick) {
        boolean covered = !embedded && tour.covers(realMouseX, realMouseY);
        int mouseX = covered ? -1 : realMouseX;
        int mouseY = covered ? -1 : realMouseY;
        hoverTip = null;
        super.render(g, mouseX, mouseY, partialTick);

        String titleText = this.title.getString();
        g.pose().pushPose();
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, TITLE_SCALE);
        g.drawString(this.font, titleText,
                Math.round(areaCenterX() / TITLE_SCALE) - this.font.width(titleText) / 2,
                Math.round((embedded ? chromeY + 6 : TITLE_Y) / TITLE_SCALE),
                GlassSkin.titleTextColor(), GlassSkin.shadow());
        g.pose().popPose();

        GlassSkin.textField(g, searchX, searchY, searchW, BUTTON_H, searchBox.isFocused());
        GlassSidebar.magnifier(g, searchX + 6, searchY + 6, GlassSkin.bodyTextColor());
        g.pose().pushPose();
        g.pose().translate(0f, (BUTTON_H - 8) / 2f, 0f);
        searchBox.render(g, mouseX, mouseY, partialTick);
        g.pose().popPose();

        if (list.children().isEmpty()) {
            Component empty = Component.translatable("creativeretabbed.colors.search.none");
            g.drawString(this.font, empty, areaCenterX() - this.font.width(empty) / 2,
                    list.getY() + 20, GlassSkin.bodyTextColor(), GlassSkin.shadow());
        }
        if (hoverTip != null) {
            g.renderTooltip(this.font, this.font.split(hoverTip, 200), mouseX, mouseY);
        }
        if (!embedded) {
            tour.render(g, this.font, this.width, this.height, realMouseX, realMouseY);
        }
    }

    // Candidate list
    private class CandidateList extends ContainerObjectSelectionList<CandidateList.Row> {
        // State
        private final ListGlide glide = new ListGlide();

        private final int rowH;

        // Construction
        CandidateList(Minecraft mc, int width, int height, int top, int itemHeight) {
            super(mc, width, height, top, itemHeight);
            this.rowH = itemHeight;
        }

        // Tour rows
        MenuTour.Rect rowRect(int index) {
            if (index < 0 || index >= getItemCount()) {
                return null;
            }
            int top = getRowTop(index);
            if (top < getY() || top + rowH > getBottom()) {
                return null;
            }
            return new MenuTour.Rect(getRowLeft(), top, getRowWidth(), rowH - 4);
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

        // Rendering
        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            glide.beforeRender(this);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }

        // Entries
        void add(Candidate candidate) {
            addEntry(new Row(candidate));
        }

        void setEntries(List<Candidate> candidates) {
            replaceEntries(candidates.stream().map(Row::new).toList());
        }

        // Layout
        @Override
        public int getRowWidth() {
            return AddSectionScreen.this.panelW - 16;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.getWidth() - 6;
        }

        // Row widget
        private class Row extends ContainerObjectSelectionList.Entry<Row> {
            // State
            private final ResourceLocation id;
            private final Component name;
            private final boolean placed;
            private final ItemStack icon;
            private final Component placedTag;
            private final Component blockedReason;

            // Construction
            Row(Candidate candidate) {
                this.id = candidate.id();
                this.name = nameOf(id);
                this.blockedReason = candidate.blockedReason();
                this.placed = candidate.addable() && (AddSectionScreen.this.mirror
                        ? AddSectionScreen.this.mirrorPlaced.contains(id) : AddonDetection.isPlaced(id));
                this.icon = SafeIcon.of(BuiltInRegistries.CREATIVE_MODE_TAB.get(id));
                this.placedTag = !AddSectionScreen.this.mirror ? autoTag(id, this.placed)
                        : placed ? Component.translatable("creativeretabbed.addsection.placed") : null;
            }

            // Tag text
            private static Component autoTag(ResourceLocation id, boolean placed) {
                AutoPlan.Verdict verdict = Config.isAskedForByName(id) || LegacyLane.owns(id)
                        ? null : AutoCombines.current().verdict(id.toString());
                if (verdict != null && verdict.isFold() && !Config.isForceExcluded(id)) {
                    return Component.translatable("creativeretabbed.addsection.placed.auto",
                            AutoCombineRows.tabTitle(verdict.hub()));
                }
                return placed ? Component.translatable("creativeretabbed.addsection.placed") : null;
            }

            // Input and narration
            @Override
            public List<? extends GuiEventListener> children() {
                return RowChildren.none();
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return RowChildren.none();
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button == 0 && blockedReason == null) {
                    pick(id);
                    return true;
                }
                return false;
            }

            // Rendering
            @Override
            public void render(GuiGraphics g, int index, int top, int left, int rowWidth, int rowHeight,
                    int mouseX, int mouseY, boolean hovered, float partialTick) {
                if (hovered && blockedReason == null) {
                    int accent = GlassSkin.accent();
                    g.fill(left, top, left + rowWidth, top + rowHeight, MenuSkin.fade(accent, 0.12f));
                    g.fill(left, top, left + 2, top + rowHeight, accent);
                }
                if (blockedReason != null && hovered) {
                    AddSectionScreen.this.hoverTip = blockedReason;
                }
                SafeIcon.render(g, icon, left + 6, top + (rowHeight - 16) / 2);
                int textY = top + (rowHeight - 8) / 2;
                Component tag = blockedReason != null ? blockedReason : placedTag;
                int tagWidth = tag != null ? Math.min(font.width(tag), rowWidth / 2) + 10 : 0;
                int nameWidth = Math.max(0, rowWidth - 28 - 6 - tagWidth);
                String fitted = font.plainSubstrByWidth(name.getString(), nameWidth);
                int nameColor = blockedReason != null
                        ? MenuSkin.fade(GlassSkin.rowTextColor(), 0.45f)
                        : hovered ? GlassSkin.titleTextColor() : GlassSkin.rowTextColor();
                g.drawString(font, fitted, left + 28, textY, nameColor, GlassSkin.shadow());
                if (tag != null) {
                    int tagColor = blockedReason != null
                            ? MenuSkin.fade(GlassSkin.bodyTextColor(), 0.45f)
                            : GlassSkin.bodyTextColor();
                    String fittedTag = font.plainSubstrByWidth(tag.getString(),
                            Math.max(0, Math.min(rowWidth / 2, rowWidth - 28 - 6 - font.width(fitted))));
                    g.drawString(font, fittedTag, left + rowWidth - font.width(fittedTag) - 6, textY,
                            tagColor, GlassSkin.shadow());
                }
            }
        }
    }
}

