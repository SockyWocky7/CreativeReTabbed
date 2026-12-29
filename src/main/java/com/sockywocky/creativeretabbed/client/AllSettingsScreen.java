package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.Config;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.glfw.GLFW;

public class AllSettingsScreen extends Screen implements SwooshPanels {

    // Links

    // Tour replay
    static void replayTours() {
        MenuTour.replayAll();
        Feedback.info(Component.translatable("creativeretabbed.tour.replay.done"));
    }

    // Layout constants
    private static final int OUTER = MenuLayout.SPACE_WIDE;
    private static final int SIDE_GUTTER = 26;
    private static final int PANEL_GAP = MenuLayout.SPACE_WIDE;
    private static final int CONTENT_MAX_W = 420;

    private static final int SEARCH_H = 18;
    private static final int RESET_W = 46;

    private static final int CARD_GAP = MenuLayout.SPACE;
    private static final int CARD_PAD_X = MenuLayout.SPACE_WIDE;
    private static final int CARD_PAD_Y = MenuLayout.SPACE_WIDE;
    private static final int CARD_MIN_H = 34;
    private static final int GROUP_H = 24;
    private static final int LINE_H = 10;
    private static final int MAX_DESC_LINES = 3;
    private static final int SCROLLBAR_W = 4;

    private static final int TOGGLE_W = 24;
    private static final int TOGGLE_H = 12;
    private static final float TOGGLE_SECONDS = 0.14f;
    private static final int CHOICE_H = 14;
    private static final int CHOICE_MIN_W = 56;
    private static final int CHOICE_MAX_W = 122;
    private static final int SLIDER_W = 72;
    private static final int SLIDER_H = 12;
    private static final int BOX_H = 14;
    private static final int TEXT_BOX_W = 132;
    private static final int NUMBER_BOX_W = 66;
    private static final int COLOR_BOX_W = 74;
    private static final int SWATCH_W = 12;
    private static final int LIST_BUTTON_W = 84;
    private static final int DEV_CELL_H = 20;
    private static final int CLEAR_BUTTON_W = 56;



    // Textures
    private static final ResourceLocation VANILLA_FIELD =
            ResourceLocation.withDefaultNamespace("widget/text_field");
    private static final ResourceLocation VANILLA_FIELD_FOCUS =
            ResourceLocation.withDefaultNamespace("widget/text_field_highlighted");

    // Pages and row kinds
    private enum Page { SETTINGS, CREDITS, BUGS }

    private enum RowKind { HEADER, CARD, AUTO, DEV, CLEAR_CACHE }

    // Clear cache card
    private static final Component CLEAR_CACHE_GROUP =
            Component.translatable("creativeretabbed.settings.group.bannerCache");
    private static final Component CLEAR_CACHE =
            Component.translatable("creativeretabbed.colors.credits.clearCache");
    private static final Component CLEAR_CACHE_TEXT =
            Component.translatable("creativeretabbed.colors.credits.clearCache.tooltip");

    // Indent and colors
    private static final int AUTO_INDENT = 14;
    private static final int MUTED_TEXT = 0xFFA0A0A0;

    // State
    private final Screen parent;
    private final ModContainer container;

    private final List<SettingsCatalog.Category> categories = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<ValueBox> boxes = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar();
    private final Map<String, Float> toggleAnim = new HashMap<>();
    private final Map<String, SliderGlide> sliderGlides = new HashMap<>();
    private final Map<ModConfigSpec.ConfigValue<?>, Object> openedWith = new IdentityHashMap<>();
    private final List<Object> autoOpenedWith = AutoCombineRows.savedChoices();
    private final InfoPane infoPane = new InfoPane(this);
    private final PageMotion motion = new PageMotion();
    private final GlassSidebar sidebar;

    // Remembered between opens
    private static int lastCategory;
    private static String lastQuery = "";

    // Build and follow state
    private boolean builtUnlocked;
    private String followKey;
    private boolean layoutForEditor;

    // Page and search state
    private Page page = Page.SETTINGS;
    private int selected;
    private String query = "";
    private EditBox searchBox;
    private int searchWidth;

    // Panel geometry
    private int panelY;
    private int panelH;
    private int sidebarX;
    private int sidebarW;
    private int contentX;
    private int contentW;
    private int listTop;
    private int listBottom;

    // Interaction state
    private long frameNanos;
    private SettingsCatalog.Option dragging;
    private SettingsCatalog.Option sliderEditOption;
    private EditBox sliderEditBox;
    private SettingsCatalog.Option openChoice;
    private AutoCombineRows.Row openPicker;
    private DevPage.Item openDev;
    private int choiceX;
    private int choiceY;
    private int choiceH;
    private int choiceW;
    private Component hoverTip;
    private final MenuPopup popup = new MenuPopup();

    // Construction
    public AllSettingsScreen(Screen parent, ModContainer container) {
        super(Component.translatable("creativeretabbed.settings.title"));
        this.parent = parent;
        this.container = container;
        this.sidebar = new GlassSidebar(container, this::onClose)
                .title(this.title)
                .shine(true)
                .onFolder(() -> Util.getPlatform().openPath(FMLPaths.CONFIGDIR.get()),
                        Component.translatable("creativeretabbed.settings.openFolder"));
    }

    // Init and sidebar setup
    @Override
    protected void init() {
        if (categories.isEmpty() || builtUnlocked != DevMode.isUnlocked()) {
            categories.clear();
            categories.addAll(SettingsCatalog.build());
            builtUnlocked = DevMode.isUnlocked();
            int followed = categoryHolding(followKey);
            if (followed >= 0) {
                lastQuery = "";
            }
            followKey = null;
            selected = followed >= 0 ? followed : Mth.clamp(lastCategory, 0, Math.max(0, categories.size() - 1));
            lastCategory = selected;
            query = lastQuery;
        }
        MenuTour.test(null);

        for (SettingsCatalog.Category category : categories) {
            for (SettingsCatalog.Group group : category.groups()) {
                for (SettingsCatalog.Option option : group.options()) {
                    openedWith.putIfAbsent(option.value(), option.current());
                }
            }
        }

        panelY = OUTER;
        panelH = this.height - OUTER * 2;
        sidebarW = GlassSidebar.widthFor(this.width);
        contentW = Math.min(CONTENT_MAX_W, this.width - SIDE_GUTTER * 2 - sidebarW - PANEL_GAP);
        sidebarX = SIDE_GUTTER;
        contentX = sidebarX + sidebarW + PANEL_GAP;

        listTop = panelY + GlassSidebar.TIDY_HEADER_H + 1;
        listBottom = panelY + panelH - 1;
        bar.bounds(contentX + contentW - 1 - Scrollbar.WIDTH, listTop, listBottom - listTop);

        int searchW = Math.max(60, contentW - 16 - RESET_W - MenuLayout.SPACE_WIDE);
        searchBox = new EditBox(this.font, contentX + 26, panelY + 13, Math.max(40, searchW - 24), SEARCH_H,
                Component.translatable("creativeretabbed.settings.search"));
        searchBox.setHint(Component.translatable("creativeretabbed.settings.search"));
        searchBox.setBordered(false);
        searchBox.setMaxLength(64);
        searchBox.setValue(query);
        searchBox.setResponder(value -> {
            if (!value.equals(query)) {
                query = value;
                if (page == Page.CREDITS) {
                    infoPane.search(value);
                    return;
                }
                lastQuery = value;
                if (!value.trim().isEmpty()) {
                    page = Page.SETTINGS;
                }
                bar.reset();
                rebuild();
            }
        });
        searchWidth = searchW;
        addWidget(searchBox);

        sidebar.rows().clear();
        for (int i = 0; i < categories.size(); i++) {
            int index = i;
            sidebar.rows().add(GlassSidebar.Row.of(categories.get(i).label(), () -> {
                motion.play(navIndex(), index);
                page = Page.SETTINGS;
                selected = index;
                lastCategory = selected;
                clearSearch();
                bar.reset();
                rebuild();
            }).active(() -> page == Page.SETTINGS && selected == index && query.trim().isEmpty()));
        }
        sidebar.rows().add(GlassSidebar.Row.gap());
        sidebar.rows().add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.tour.replay"),
                AllSettingsScreen::replayTours)
                .tooltip(Component.translatable("creativeretabbed.tour.replay.tooltip")));
        sidebar.rows().add(GlassSidebar.Row.gap());
        sidebar.rows().add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.colors.credits"), () -> {
            motion.play(navIndex(), categories.size());
            page = Page.CREDITS;
            clearSearch();
            bar.reset();
            infoPane.resetScroll();
            rebuild();
        }).active(() -> page == Page.CREDITS).bannerNotices());
        sidebar.rows().add(GlassSidebar.Row.of(Component.translatable("creativeretabbed.bugreport.title"), () -> {
            motion.play(navIndex(), categories.size() + 1);
            page = Page.BUGS;
            clearSearch();
            bar.reset();
            infoPane.resetScroll();
            rebuild();
        }).active(() -> page == Page.BUGS));
        sidebar.rows().add(GlassSidebar.Row.update(popup::openUpdate));
        sidebar.rows().add(GlassSidebar.Row.gap());
        GlassSidebar.Row discord = GlassSidebar.Row.of(Component.translatable("creativeretabbed.settings.discord"),
                () -> Util.getPlatform().openUri(Links.DISCORD)).external();
        GlassSidebar.Row github = GlassSidebar.Row.of(Component.translatable("creativeretabbed.settings.github"),
                () -> Util.getPlatform().openUri(Links.GITHUB)).external();
        sidebar.rows().add(discord.beside(github));
        sidebar.setBounds(sidebarX, panelY, sidebarW, panelH);

        rebuild();
    }

    private int resetX() {
        return contentX + contentW - 8 - RESET_W;
    }

    // Navigation and rebuilding
    public AllSettingsScreen follow(String key) {
        followKey = key;
        categories.clear();
        return this;
    }

    void showDevPage() {
        page = Page.SETTINGS;
        selected = Math.max(0, categoryHolding(SettingsCatalog.DEV_SECTION));
        lastCategory = selected;
        clearSearch();
        bar.reset();
        rebuild();
    }

    private int categoryHolding(String key) {
        if (key == null) {
            return -1;
        }
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).key().equals(key)) {
                return i;
            }
            for (SettingsCatalog.Group group : categories.get(i).groups()) {
                for (SettingsCatalog.Option option : group.options()) {
                    if (option.key().equals(key)) {
                        return i;
                    }
                }
            }
        }
        return -1;
    }

    // Pages in sidebar order
    private int navIndex() {
        return switch (page) {
            case CREDITS -> categories.size();
            case BUGS -> categories.size() + 1;
            default -> selected;
        };
    }

    private void rebuild() {
        closeSliderEdit(false);
        for (ValueBox box : boxes) {
            removeWidget(box);
        }
        boxes.clear();
        rows.clear();

        if (!searchBox.getValue().equals(query)) {
            searchBox.setValue(query);
        }
        searchBox.setHint(Component.translatable(page == Page.CREDITS
                ? "creativeretabbed.settings.credits.search"
                : "creativeretabbed.settings.search"));
        if (page == Page.SETTINGS) {
            buildSettings();
        } else {
            infoPane.setBounds(contentX, listTop, contentW, listBottom - listTop);
            infoPane.search(page == Page.CREDITS ? query : "");
            infoPane.build(page == Page.CREDITS ? InfoPane.Kind.CREDITS : InfoPane.Kind.BUGS, this.font);
        }
        layoutRows();
    }

    private void buildSettings() {
        String needle = query.trim().toLowerCase(Locale.ROOT);

        if (needle.isEmpty()) {
            if (selected < 0 || selected >= categories.size()) {
                return;
            }
            SettingsCatalog.Category category = categories.get(selected);
            if (SettingsCatalog.DEV_SECTION.equals(category.key())) {
                for (DevPage.Group group : DevPage.build(this, popup, container)) {
                    addDevGroup(group.title(), group.items());
                }
                return;
            }
            boolean autoPage = AutoCombineRows.CATEGORY.equals(category.key());
            boolean autoAdded = false;
            for (SettingsCatalog.Group group : category.groups()) {
                addGroup(group.title(), group.options());
                if (autoPage && !autoAdded) {
                    autoAdded = true;
                    addAutoRows(AutoCombineRows.build());
                }
            }
            if (SettingsCatalog.ADVANCED.equals(category.key())) {
                addClearCache(CLEAR_CACHE_GROUP);
            }
            return;
        }

        List<AutoCombineRows.Row> autoHits = new ArrayList<>();
        for (AutoCombineRows.Row auto : AutoCombineRows.build()) {
            if (auto.search().contains(needle)) {
                autoHits.add(auto);
            }
        }
        if (!autoHits.isEmpty()) {
            rows.add(Row.header(Component.translatable("creativeretabbed.settings.category.autoCombines"), 0));
            addAutoRows(autoHits);
        }

        for (SettingsCatalog.Category category : categories) {
            if (SettingsCatalog.DEV_SECTION.equals(category.key())) {
                for (DevPage.Group group : DevPage.build(this, popup, container)) {
                    List<DevPage.Item> hits = group.matching(needle);
                    if (!hits.isEmpty()) {
                        addDevGroup(category.label().getString() + " / " + group.title(), hits);
                    }
                }
                continue;
            }
            for (SettingsCatalog.Group group : category.groups()) {
                List<SettingsCatalog.Option> hits = new ArrayList<>();
                for (SettingsCatalog.Option option : group.options()) {
                    if (option.search().contains(needle)) {
                        hits.add(option);
                    }
                }
                if (!hits.isEmpty()) {
                    Component header = group.title().getString().equals(category.label().getString())
                            ? category.label()
                            : Component.empty().append(category.label()).append(" / ").append(group.title());
                    addGroup(header, hits);
                }
            }
            if (SettingsCatalog.ADVANCED.equals(category.key()) && clearCacheMatches(needle)) {
                addClearCache(Component.empty().append(category.label()).append(" / ").append(CLEAR_CACHE_GROUP));
            }
        }
    }

    // Link prompt and row building
    private void openLink(String url) {
        this.minecraft.setScreen(new ConfirmLinkScreen(confirmed -> {
            if (confirmed) {
                Util.getPlatform().openUri(url);
            }
            this.minecraft.setScreen(this);
        }, url, true));
    }

    private void addGroup(Component title, List<SettingsCatalog.Option> options) {
        rows.add(Row.header(title, 0));
        for (SettingsCatalog.Option option : options) {
            Row row = Row.card(option);
            rows.add(row);
            ValueBox box = createBox(option);
            if (box != null) {
                boxes.add(box);
                addWidget(box);
                row.box = box;
            }
        }
    }

    private void addClearCache(Component header) {
        rows.add(Row.header(header, 0));
        rows.add(new Row(RowKind.CLEAR_CACHE, null, null));
    }

    private static boolean clearCacheMatches(String needle) {
        return (CLEAR_CACHE.getString() + ' ' + CLEAR_CACHE_TEXT.getString())
                .toLowerCase(Locale.ROOT).contains(needle);
    }

    private void addAutoRows(List<AutoCombineRows.Row> autos) {
        for (AutoCombineRows.Row auto : autos) {
            rows.add(Row.auto(auto));
        }
    }

    private void addDevGroup(String title, List<DevPage.Item> items) {
        rows.add(Row.header(Component.literal(title), 0));
        int widest = 0;
        for (DevPage.Item item : items) {
            widest = Math.max(widest, CARD_PAD_X * 2 + this.font.width(item.label) + switch (item.kind) {
                case TOGGLE -> 8 + TOGGLE_W;
                case CHOICE -> 8 + devChoiceWidth(item);
                case ACTION -> 0;
            });
        }
        int columns = widest * 2 + CARD_GAP <= cardWidth() ? 2 : 1;
        for (int i = 0; i < items.size(); i += columns) {
            rows.add(Row.dev(items.subList(i, Math.min(items.size(), i + columns)), columns));
        }
    }

    private int devChoiceWidth(DevPage.Item item) {
        int widest = 0;
        for (String choice : item.choices()) {
            widest = Math.max(widest, this.font.width(devChoiceLabel(choice)));
        }
        return Mth.clamp(widest + 20, CHOICE_MIN_W, CHOICE_MAX_W);
    }

    private static String devChoiceLabel(String choice) {
        return choice.isEmpty() ? choice : Character.toUpperCase(choice.charAt(0)) + choice.substring(1);
    }

    // Value boxes
    private ValueBox createBox(SettingsCatalog.Option option) {
        int width = switch (option.kind()) {
            case TEXT -> TEXT_BOX_W;
            case NUMBER -> NUMBER_BOX_W;
            case COLOR -> COLOR_BOX_W;
            default -> 0;
        };
        if (width == 0) {
            return null;
        }
        ValueBox box = new ValueBox(option, width);
        box.visible = false;
        return box;
    }

    // Row heights and wrapping
    private void layoutRows() {
        int width = cardWidth();
        boolean editing = TextEditorOverlay.enabled();
        layoutForEditor = editing;
        int y = ScrollEdge.PAD;

        for (Row row : rows) {
            row.y = y;
            switch (row.kind) {
                case HEADER -> row.height = GROUP_H;
                case DEV -> row.height = DEV_CELL_H;
                case CARD -> {
                    int controlW = controlWidth(row.option);
                    int textW = Math.max(40, width - CARD_PAD_X * 2 - controlW - 10);
                    row.title = wrap(row.option.title(), textW);
                    row.emptyTitleKey = editing && row.title.isEmpty() ? langKey(row.option.title()) : null;
                    List<FormattedCharSequence> wrapped = wrap(row.option.description(), textW);
                    row.emptyDescKey = editing && wrapped.isEmpty() ? langKey(row.option.description()) : null;
                    row.truncated = wrapped.size() > MAX_DESC_LINES;
                    row.description = row.truncated ? wrapped.subList(0, MAX_DESC_LINES) : wrapped;
                    int titleLines = row.title.isEmpty() && row.emptyTitleKey != null ? 1 : row.title.size();
                    int descLines = row.description.isEmpty() && row.emptyDescKey != null
                            ? 1 : row.description.size();
                    row.textH = titleLines * LINE_H
                            + (descLines == 0 ? 0 : (titleLines == 0 ? 0 : 3) + descLines * LINE_H);
                    row.height = Math.max(CARD_MIN_H, CARD_PAD_Y * 2 + row.textH);
                }
                case CLEAR_CACHE -> {
                    int textW = Math.max(40, width - CARD_PAD_X * 2 - CLEAR_BUTTON_W - 10);
                    row.title = wrap(CLEAR_CACHE, textW);
                    row.description = wrap(CLEAR_CACHE_TEXT, textW);
                    row.textH = (row.title.size() + row.description.size()) * LINE_H + 3;
                    row.height = Math.max(CARD_MIN_H, CARD_PAD_Y * 2 + row.textH);
                }
                case AUTO -> {
                    int controlW = row.auto.isPicker() ? pickerWidth(row.auto) : TOGGLE_W;
                    int textW = Math.max(40, width - autoIndent(row) - CARD_PAD_X * 2 - controlW - 10);
                    row.title = wrap(row.auto.title(), textW);
                    List<FormattedCharSequence> wrapped = wrap(row.auto.description(), textW);
                    row.truncated = wrapped.size() > MAX_DESC_LINES;
                    row.description = row.truncated ? wrapped.subList(0, MAX_DESC_LINES) : wrapped;
                    row.textH = row.title.size() * LINE_H
                            + (row.description.isEmpty() ? 0 : 3 + row.description.size() * LINE_H);
                    row.height = Math.max(CARD_MIN_H, CARD_PAD_Y * 2 + row.textH);
                }
            }
            y += row.height + (row.kind == RowKind.HEADER ? 0 : CARD_GAP);
        }
        bar.content(y + ScrollEdge.PAD);
    }

    private List<FormattedCharSequence> wrap(Component text, int width) {
        return text.getString().isBlank() ? List.of() : this.font.split(text, width);
    }

    private static String langKey(Component text) {
        return text.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    // Sizing helpers
    private void emptyLine(GuiGraphics g, String key, int x, int y) {
        Component placeholder = Component.translatable("creativeretabbed.textEditor.emptyText");
        TextProbe.suspend(true);
        try {
            g.drawString(this.font, placeholder, x, y, GlassSkin.mutedTextColor(), shadow());
        } finally {
            TextProbe.suspend(false);
        }
        TextProbe.recordAs(this.font, key, placeholder.getString(), x, y, g.pose().last().pose());
    }

    private int cardWidth() {
        return contentW - 16 - SCROLLBAR_W;
    }

    private int controlWidth(SettingsCatalog.Option option) {
        return switch (option.kind()) {
            case TOGGLE -> TOGGLE_W;
            case CHOICE -> choiceWidth(option);
            case SLIDER -> SLIDER_W + 6 + this.font.width(sliderLabel(option));
            case NUMBER -> NUMBER_BOX_W;
            case TEXT -> TEXT_BOX_W;
            case COLOR -> COLOR_BOX_W + SWATCH_W + 4;
            case LIST -> LIST_BUTTON_W;
        };
    }

    private int choiceWidth(SettingsCatalog.Option option) {
        int widest = 0;
        for (Enum<?> value : SettingsCatalog.choices(option)) {
            widest = Math.max(widest, this.font.width(choiceLabel(value)));
        }
        return Mth.clamp(widest + 20, CHOICE_MIN_W, CHOICE_MAX_W);
    }

    private static String choiceLabel(Enum<?> value) {
        return SettingsCatalog.choiceLabel(value);
    }

    private String sliderLabel(SettingsCatalog.Option option) {
        return SettingsCatalog.display(option);
    }


    // Rendering
    @Override
    public void render(GuiGraphics g, int realMouseX, int realMouseY, float partialTick) {
        int mouseX = popup.isOpen() ? -1 : realMouseX;
        int mouseY = popup.isOpen() ? -1 : realMouseY;
        hoverTip = null;

        if (builtUnlocked != DevMode.isUnlocked()) {
            openChoice = null;
            openPicker = null;
            openDev = null;
            rebuildWidgets();
        }
        if (layoutForEditor != TextEditorOverlay.enabled()) {
            layoutRows();
        }

        sidebar.layout();
        this.renderBackground(g, mouseX, mouseY, partialTick);

        long now = System.nanoTime();
        float delta = frameNanos == 0 ? 0f : Math.min(0.25f, (now - frameNanos) / 1_000_000_000f);
        frameNanos = now;

        sidebar.render(g, this.font, mouseX, mouseY);
        panel(g, contentX, panelY, contentW, panelH);
        ScreenSwoosh.still(g, () -> ScrollEdge.rule(g, contentX + 1, listTop - 1, contentW - 2));

        renderSearch(g, mouseX, mouseY);
        motion.begin(g, new Panel(contentX + 1, listTop, contentW - 2, listBottom - listTop));
        if (page == Page.SETTINGS) {
            renderRows(g, mouseX, mouseY, delta);
        } else {
            infoPane.render(g, this.font, mouseX, mouseY);
            hoverTip = infoPane.hoverTip();
        }

        for (Renderable renderable : this.renderables) {
            renderable.render(g, mouseX, mouseY, partialTick);
        }
        motion.end(g);

        renderBackArrow(g, mouseX, mouseY, delta);
        renderChoicePopup(g, mouseX, mouseY);
        ScreenSwoosh.pinned(g, () ->
                popup.render(g, this.font, this.width, this.height, realMouseX, realMouseY));

        if (hoverTip == null) {
            hoverTip = sidebar.hoverTip();
        }
        if (hoverTip != null) {
            ScreenSwoosh.tooltip(g, this.font, hoverTip, mouseX, mouseY);
        }
    }

    // Panels held during menu switches
    @Override
    public List<SwooshPanels.Panel> swooshPanels() {
        return List.of(new Panel(sidebarX, panelY, sidebarW, panelH),
                new Panel(contentX, panelY, contentW, panelH));
    }

    // Back arrow and panel helpers
    private void renderBackArrow(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = GlassArrow.rightX(this.width);
        int y = GlassArrow.top(this.height);
        boolean hovered = GlassArrow.containsEdge(mouseX, mouseY, true, this.width, this.height);
        GlassArrow.renderEdge(g, x, y, true, hovered, delta, 0f);
        if (hovered) {
            hoverTip = Component.translatable("creativeretabbed.colors.title");
        }
    }

    private void panel(GuiGraphics g, int x, int y, int width, int height) {
        GlassSkin.panel(g, x, y, width, height);
    }

    private void widgetBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        GlassSkin.widgetBox(g, x, y, width, height, hovered);
    }

    private static void outline(GuiGraphics g, int x, int y, int width, int height, int color) {
        GlassSkin.outline(g, x, y, width, height, color);
    }

    // Color shortcuts
    private int cardColor(boolean hovered) {
        return GlassSkin.cardColor(hovered);
    }

    private int cardBorder(boolean hovered) {
        return GlassSkin.cardBorder(hovered);
    }

    private int accent() {
        return GlassSkin.accent();
    }

    private boolean shadow() {
        return GlassSkin.shadow();
    }

    private int titleTextColor() {
        return GlassSkin.titleTextColor();
    }

    private int bodyTextColor() {
        return GlassSkin.bodyTextColor();
    }

    private int headingColor() {
        return GlassSkin.headingColor();
    }

    // Search bar and reset button
    private void renderSearch(GuiGraphics g, int mouseX, int mouseY) {
        int x = contentX + 8;
        int y = panelY + MenuLayout.SPACE_WIDE;
        int width = searchWidth;
        g.blitSprite(searchBox.isFocused() ? VANILLA_FIELD_FOCUS : VANILLA_FIELD, x, y, width, SEARCH_H);
        magnifier(g, x + 6, y + 6, bodyTextColor());
        searchBox.setX(x + 18);
        searchBox.setY(y + (SEARCH_H - 8) / 2);
        searchBox.setWidth(width - 24);
        searchBox.render(g, mouseX, mouseY, 0f);

        if (page != Page.SETTINGS) {
            return;
        }
        int resetX = resetX();
        boolean hovered = inside(mouseX, mouseY, resetX, y, RESET_W, SEARCH_H);
        widgetBox(g, resetX, y, RESET_W, SEARCH_H, hovered);
        Component label = Component.translatable("creativeretabbed.settings.reset");
        g.drawString(this.font, label, resetX + (RESET_W - this.font.width(label)) / 2, y + (SEARCH_H - 8) / 2,
                titleTextColor(), shadow());
        if (hovered) {
            hoverTip = Component.translatable("creativeretabbed.settings.reset.tooltip");
        }
    }

    // Row drawing
    private void renderRows(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int offset = bar.offset();
        int x = contentX + 8;
        int width = cardWidth();
        boolean overList = mouseX >= contentX && mouseX < contentX + contentW
                && mouseY >= listTop && mouseY < listBottom;

        g.enableScissor(contentX + 1, listTop, contentX + contentW - 1, listBottom);
        if (rows.isEmpty()) {
            Component empty = Component.translatable("creativeretabbed.settings.empty");
            g.drawString(this.font, empty, x + (width - this.font.width(empty)) / 2, listTop + 20,
                    bodyTextColor(), shadow());
        }
        for (Row row : rows) {
            int y = listTop + row.y - offset;
            if (y + row.height < listTop - 8 || y > listBottom + 8) {
                if (row.box != null) {
                    row.box.visible = false;
                }
                continue;
            }
            boolean hovered = overList && mouseX >= x && mouseX < x + width
                    && mouseY >= y && mouseY < y + row.height;
            switch (row.kind) {
                case HEADER -> renderHeader(g, row, x, y, width);
                case DEV -> renderDevRow(g, row, x, y, width, mouseX, mouseY, overList, delta);
                case CARD -> renderCard(g, row, x, y, width, mouseX, mouseY, hovered, delta);
                case AUTO -> renderAutoCard(g, row, x, y, width, mouseX, mouseY, hovered, delta);
                case CLEAR_CACHE -> renderClearCache(g, row, x, y, width, mouseX, mouseY, hovered);
            }
        }
        g.disableScissor();

        bar.fades(g, contentX + 1, contentW - 2);
        bar.render(g, mouseX, mouseY);
    }

    private void renderHeader(GuiGraphics g, Row row, int x, int y, int width) {
        int textWidth = this.font.width(row.header);
        int textX = x + 2;
        int lineY = y + GROUP_H / 2;
        if (textX + textWidth + MenuLayout.SPACE_WIDE < x + width - 2) {
            g.fill(textX + textWidth + MenuLayout.SPACE_WIDE, lineY, x + width - 2, lineY + 1,
                    GlassSkin.ruleColor());
        }
        g.drawString(this.font, row.header, textX, lineY - 4, row.color == 0 ? headingColor() : row.color,
                shadow());
    }

    // Setting card
    private void renderCard(GuiGraphics g, Row row, int x, int y, int width, int mouseX, int mouseY,
            boolean hovered, float delta) {
        SettingsCatalog.Option option = row.option;
        boolean dormant = SettingsCatalog.dormant(option);
        int titleColor = dormant ? MUTED_TEXT : titleTextColor();
        int bodyColor = dormant ? MUTED_TEXT : bodyTextColor();

        g.fill(x, y, x + width, y + row.height, cardColor(hovered));
        outline(g, x, y, width, row.height, cardBorder(hovered));

        int textY = y + (row.height - row.textH) / 2;
        if (row.emptyTitleKey != null) {
            emptyLine(g, row.emptyTitleKey, x + CARD_PAD_X, textY);
            textY += LINE_H;
        }
        for (FormattedCharSequence line : row.title) {
            g.drawString(this.font, line, x + CARD_PAD_X, textY, titleColor, shadow());
            textY += LINE_H;
        }
        boolean hasTitle = !row.title.isEmpty() || row.emptyTitleKey != null;
        if (row.emptyDescKey != null) {
            emptyLine(g, row.emptyDescKey, x + CARD_PAD_X, textY + (hasTitle ? 3 : 0));
        }
        if (!row.description.isEmpty()) {
            textY += hasTitle ? 3 : 0;
            for (int i = 0; i < row.description.size(); i++) {
                FormattedCharSequence line = row.description.get(i);
                g.drawString(this.font, line, x + CARD_PAD_X, textY, bodyColor, shadow());
                if (row.truncated && i == row.description.size() - 1) {
                    g.drawString(this.font, "...", x + CARD_PAD_X + this.font.width(line), textY,
                            bodyColor, shadow());
                }
                textY += LINE_H;
            }
            if (row.truncated && hovered) {
                hoverTip = option.description();
            }
        }

        int right = x + width - CARD_PAD_X;
        int middle = y + row.height / 2;
        row.controlRight = right;
        row.controlMiddle = middle;
        renderControl(g, row, option, right, middle, mouseX, mouseY, delta);
    }

    private void renderClearCache(GuiGraphics g, Row row, int x, int y, int width, int mouseX, int mouseY,
            boolean hovered) {
        g.fill(x, y, x + width, y + row.height, cardColor(hovered));
        outline(g, x, y, width, row.height, cardBorder(hovered));
        int textY = y + (row.height - row.textH) / 2;
        for (FormattedCharSequence line : row.title) {
            g.drawString(this.font, line, x + CARD_PAD_X, textY, titleTextColor(), shadow());
            textY += LINE_H;
        }
        textY += 3;
        for (FormattedCharSequence line : row.description) {
            g.drawString(this.font, line, x + CARD_PAD_X, textY, bodyTextColor(), shadow());
            textY += LINE_H;
        }

        row.controlRight = x + width - CARD_PAD_X;
        row.controlMiddle = y + row.height / 2;
        int buttonX = row.controlRight - CLEAR_BUTTON_W;
        int buttonY = row.controlMiddle - CHOICE_H / 2;
        Component blocked = RemoteCache.blocked();
        boolean over = hovered && inside(mouseX, mouseY, buttonX, buttonY, CLEAR_BUTTON_W, CHOICE_H);
        if (blocked == null) {
            widgetBox(g, buttonX, buttonY, CLEAR_BUTTON_W, CHOICE_H, over);
        } else {
            GlassSkin.disabledBox(g, buttonX, buttonY, CLEAR_BUTTON_W, CHOICE_H, 1f);
            if (over) {
                hoverTip = blocked;
            }
        }
        Component label = Component.translatable("creativeretabbed.colors.credits.clearCache.button");
        g.drawString(this.font, label, buttonX + (CLEAR_BUTTON_W - this.font.width(label)) / 2, buttonY + 3,
                blocked == null ? GlassSkin.dangerTextColor(over) : GlassSkin.disabledTextColor(), shadow());
    }

    private boolean clickClearCache(Row row, double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, row.controlRight - CLEAR_BUTTON_W, row.controlMiddle - CHOICE_H / 2,
                CLEAR_BUTTON_W, CHOICE_H) || RemoteCache.blocked() != null) {
            return false;
        }
        Feedback.click();
        popup.openClearCache();
        return true;
    }

    private static int autoIndent(Row row) {
        return row.auto == null ? 0 : row.auto.indent() * AUTO_INDENT;
    }

    // Auto-combine card
    private void renderAutoCard(GuiGraphics g, Row row, int x, int y, int width, int mouseX, int mouseY,
            boolean hovered, float delta) {
        AutoCombineRows.Row auto = row.auto;
        int left = x + autoIndent(row);
        int cardW = width - autoIndent(row);
        AutoCombineRows.State state = auto.state();
        boolean possible = state != AutoCombineRows.State.NOT_POSSIBLE;

        g.fill(left, y, left + cardW, y + row.height, cardColor(hovered && possible));
        outline(g, left, y, cardW, row.height, cardBorder(hovered && possible));

        int titleColor = possible ? titleTextColor() : MUTED_TEXT;
        int bodyColor = possible ? bodyTextColor() : MUTED_TEXT;
        int textY = y + (row.height - row.textH) / 2;
        for (FormattedCharSequence line : row.title) {
            g.drawString(this.font, line, left + CARD_PAD_X, textY, titleColor, shadow());
            textY += LINE_H;
        }
        if (!row.description.isEmpty()) {
            textY += 3;
            for (int i = 0; i < row.description.size(); i++) {
                FormattedCharSequence line = row.description.get(i);
                g.drawString(this.font, line, left + CARD_PAD_X, textY, bodyColor, shadow());
                if (row.truncated && i == row.description.size() - 1) {
                    g.drawString(this.font, "...", left + CARD_PAD_X + this.font.width(line), textY, bodyColor,
                            shadow());
                }
                textY += LINE_H;
            }
        }

        int right = x + width - CARD_PAD_X;
        int middle = y + row.height / 2;
        row.controlRight = right;
        row.controlMiddle = middle;

        if (auto.isPicker()) {
            int pickW = pickerWidth(auto);
            int pickX = right - pickW;
            int pickY = middle - CHOICE_H / 2;
            boolean overPick = inside(mouseX, mouseY, pickX, pickY, pickW, CHOICE_H);
            GlassDropdown.box(g, this.font, pickX, pickY, pickW, CHOICE_H,
                    Component.literal(AutoCombineRows.tabTitle(auto.picked())), overPick, openPicker == auto);
            if (overPick && hoverTip == null) {
                hoverTip = auto.tip();
            }
            return;
        }

        int toggleX = right - TOGGLE_W;
        int toggleY = middle - TOGGLE_H / 2;
        boolean overToggle = inside(mouseX, mouseY, toggleX, toggleY, TOGGLE_W, TOGGLE_H);
        float progress = advanceToggle(auto.key(), state == AutoCombineRows.State.ON, delta);
        float eased = progress * progress * (3f - 2f * progress);
        boolean live = possible && auto.clickable();
        GlassToggle.drawTrack(g, toggleX, toggleY, eased, overToggle && live, live ? 1f : 0.45f);
        if (hovered && hoverTip == null) {
            if (overToggle || (auto.member() && state != AutoCombineRows.State.ON)) {
                hoverTip = auto.hoverReason();
            } else if (row.truncated) {
                hoverTip = auto.description();
            }
        }
    }

    // Dev controls
    private static int devCellX(Row row, int index, int x, int width) {
        return x + index * (devCellW(row, width) + CARD_GAP);
    }

    private static int devCellW(Row row, int width) {
        return (width - CARD_GAP * (row.columns - 1)) / row.columns;
    }

    private void renderDevRow(GuiGraphics g, Row row, int x, int y, int width, int mouseX, int mouseY,
            boolean overList, float delta) {
        int cellW = devCellW(row, width);
        for (int i = 0; i < row.dev.size(); i++) {
            renderDevCell(g, row.dev.get(i), devCellX(row, i, x, width), y, cellW, mouseX, mouseY, overList, delta);
        }
    }

    private void renderDevCell(GuiGraphics g, DevPage.Item item, int x, int y, int width, int mouseX, int mouseY,
            boolean overList, float delta) {
        String reason = item.blocked();
        boolean over = overList && inside(mouseX, mouseY, x, y, width, DEV_CELL_H);
        boolean hovered = over && reason == null;
        int color = reason == null ? titleTextColor() : GlassSkin.disabledTextColor();
        int textY = y + (DEV_CELL_H - 8) / 2;
        if (over && reason != null) {
            hoverTip = Component.literal(reason);
        }

        if (item.kind == DevPage.Kind.ACTION) {
            if (reason == null) {
                widgetBox(g, x, y, width, DEV_CELL_H, hovered);
            } else {
                GlassSkin.disabledBox(g, x, y, width, DEV_CELL_H, 1f);
            }
            g.drawString(this.font, item.label, x + (width - this.font.width(item.label)) / 2, textY, color, shadow());
            return;
        }

        g.fill(x, y, x + width, y + DEV_CELL_H, cardColor(hovered));
        outline(g, x, y, width, DEV_CELL_H, cardBorder(hovered));
        g.drawString(this.font, item.label, x + CARD_PAD_X, textY, color, shadow());
        int right = x + width - CARD_PAD_X;
        if (item.kind == DevPage.Kind.TOGGLE) {
            toggle(g, right - TOGGLE_W, y + (DEV_CELL_H - TOGGLE_H) / 2, advanceToggle(item.key, item.on(), delta),
                    hovered, reason == null ? 1f : 0.45f);
        } else {
            int boxW = devChoiceWidth(item);
            GlassDropdown.box(g, this.font, right - boxW, y + (DEV_CELL_H - CHOICE_H) / 2, boxW, CHOICE_H,
                    Component.literal(devChoiceLabel(item.picked())), hovered, openDev == item);
        }
    }

    private boolean clickDev(Row row, int y, double mouseX, double mouseY) {
        int width = cardWidth();
        int cellW = devCellW(row, width);
        for (int i = 0; i < row.dev.size(); i++) {
            DevPage.Item item = row.dev.get(i);
            int x = devCellX(row, i, contentX + 8, width);
            if (!inside(mouseX, mouseY, x, y, cellW, DEV_CELL_H)) {
                continue;
            }
            if (item.blocked() != null) {
                return false;
            }
            Feedback.click();
            if (item.kind != DevPage.Kind.CHOICE) {
                item.press();
                return true;
            }
            openDev = item;
            choiceW = devChoiceWidth(item);
            choiceX = x + cellW - CARD_PAD_X - choiceW;
            choiceY = y + (DEV_CELL_H - CHOICE_H) / 2;
            choiceH = CHOICE_H;
            return true;
        }
        return false;
    }

    // Control drawing by option kind
    private void renderControl(GuiGraphics g, Row row, SettingsCatalog.Option option, int right, int middle,
            int mouseX, int mouseY, float delta) {
        switch (option.kind()) {
            case TOGGLE -> {
                int x = right - TOGGLE_W;
                int y = middle - TOGGLE_H / 2;
                boolean on = Boolean.TRUE.equals(option.current());
                boolean live = !SettingsCatalog.dormant(option);
                toggle(g, x, y, advanceToggle(option.key(), on, delta),
                        live && inside(mouseX, mouseY, x, y, TOGGLE_W, TOGGLE_H), live ? 1f : 0.45f);
            }

            case CHOICE -> {
                int width = choiceWidth(option);
                int x = right - width;
                int y = middle - CHOICE_H / 2;
                boolean hovered = inside(mouseX, mouseY, x, y, width, CHOICE_H);
                Object current = option.current();
                String label = current instanceof Enum<?> value ? choiceLabel(value) : String.valueOf(current);
                GlassDropdown.box(g, this.font, x, y, width, CHOICE_H, Component.literal(label), hovered,
                        openChoice == option);
            }

            case SLIDER -> {
                String label = sliderLabel(option);
                int labelWidth = this.font.width(label);
                int x = right - SLIDER_W;
                int y = middle - SLIDER_H / 2;
                if (sliderEditOption == option && sliderEditBox != null) {
                    int boxX = x - 6 - labelWidth;
                    int boxW = right - boxX;
                    int boxY = middle - BOX_H / 2;
                    g.blitSprite(VANILLA_FIELD_FOCUS, boxX, boxY, boxW, BOX_H);
                    sliderEditBox.setX(boxX + 4);
                    sliderEditBox.setY(boxY + (BOX_H - 8) / 2);
                    sliderEditBox.setWidth(boxW - 8);
                    boolean valid = parseSliderValue(option, sliderEditBox.getValue()) != null;
                    sliderEditBox.setTextColor(valid ? titleTextColor() : 0xFFD85B5B);
                    if (!valid && inside(mouseX, mouseY, boxX, boxY, boxW, BOX_H)) {
                        hoverTip = SettingsCatalog.invalidValue(option);
                    }
                    sliderEditBox.render(g, mouseX, mouseY, 0f);
                    return;
                }
                g.drawString(this.font, label, x - 6 - labelWidth, middle - 4, bodyTextColor(), shadow());
                boolean overSlider = inside(mouseX, mouseY, x, y, SLIDER_W, SLIDER_H);
                slider(g, x, y, glide(option).frame(sliderFraction(option)), overSlider || dragging == option);
                if (overSlider && hoverTip == null) {
                    hoverTip = Component.translatable("creativeretabbed.settings.slider.typeHint");
                }
            }

            case NUMBER, TEXT -> positionBox(g, row, right - boxFrameWidth(row), middle - BOX_H / 2,
                    mouseX, mouseY);

            case COLOR -> {
                int boxX = right - COLOR_BOX_W;
                positionBox(g, row, boxX, middle - BOX_H / 2, mouseX, mouseY);
                int swatchX = boxX - SWATCH_W - 4;
                int argb = option.current() instanceof Integer value ? value : 0;
                g.fill(swatchX, middle - SWATCH_W / 2, swatchX + SWATCH_W, middle + SWATCH_W / 2, 0xFF000000);
                g.fill(swatchX + 1, middle - SWATCH_W / 2 + 1, swatchX + SWATCH_W - 1, middle + SWATCH_W / 2 - 1,
                        0xFF000000 | (argb & 0x00FFFFFF));
            }

            case LIST -> {
                int x = right - LIST_BUTTON_W;
                int y = middle - CHOICE_H / 2;
                boolean hovered = inside(mouseX, mouseY, x, y, LIST_BUTTON_W, CHOICE_H);
                widgetBox(g, x, y, LIST_BUTTON_W, CHOICE_H, hovered);
                Component label = Component.translatable("creativeretabbed.settings.entries",
                        SettingsCatalog.listValue(option).size());
                g.drawString(this.font, label, x + (LIST_BUTTON_W - this.font.width(label)) / 2, y + 3,
                        titleTextColor(), shadow());
            }
        }
    }

    // Value box placement
    private void positionBox(GuiGraphics g, Row row, int x, int y, int mouseX, int mouseY) {
        if (row.box == null) {
            return;
        }
        row.box.visible = true;
        row.box.setX(x + 4);
        row.box.setY(y + (BOX_H - 8) / 2);
        row.box.frameX = x;
        row.box.frameY = y;
        if (!row.box.valid && inside(mouseX, mouseY, x, y, boxFrameWidth(row), BOX_H)) {
            hoverTip = SettingsCatalog.invalidValue(row.option);
        }
        row.box.render(g, mouseX, mouseY, 0f);
    }

    private static int boxFrameWidth(Row row) {
        return row.box == null ? 0 : row.box.getWidth() + 8;
    }

    // Slider values
    private double sliderFraction(SettingsCatalog.Option option) {
        return SettingsCatalog.sliderFraction(option);
    }

    private SliderGlide glide(SettingsCatalog.Option option) {
        return sliderGlides.computeIfAbsent(option.key(), k -> new SliderGlide());
    }

    private void dragSlider(SettingsCatalog.Option option, double fraction) {
        glide(option).hold(fraction);
        applySlider(option, fraction, false);
    }

    private void applySlider(SettingsCatalog.Option option, double fraction, boolean commit) {
        Object value = SettingsCatalog.sliderValue(option, fraction);
        if (value == null) {
            return;
        }
        if (commit) {
            SettingsCatalog.apply(option, value);
        } else {
            SettingsCatalog.stage(option, value);
        }
    }

    // Typing a slider value
    private void openSliderEdit(SettingsCatalog.Option option) {
        closeSliderEdit(false);
        sliderEditOption = option;
        sliderEditBox = new EditBox(this.font, 0, 0, SLIDER_W, BOX_H, option.title());
        sliderEditBox.setBordered(false);
        sliderEditBox.setMaxLength(24);
        sliderEditBox.setValue(sliderLabel(option));
        sliderEditBox.setTextColor(titleTextColor());
        sliderEditBox.moveCursorToEnd(false);
        sliderEditBox.setHighlightPos(0);
        addWidget(sliderEditBox);
        setFocused(sliderEditBox);
        sliderEditBox.setFocused(true);
    }

    private void closeSliderEdit(boolean commit) {
        if (sliderEditOption == null) {
            return;
        }
        SettingsCatalog.Option option = sliderEditOption;
        EditBox box = sliderEditBox;
        sliderEditOption = null;
        sliderEditBox = null;
        if (box != null) {
            removeWidget(box);
            if (getFocused() == box) {
                setFocused(null);
            }
        }
        if (!commit || box == null) {
            return;
        }
        Object parsed = parseSliderValue(option, box.getValue());
        if (parsed != null) {
            SettingsCatalog.apply(option, parsed);
            layoutRows();
        } else {
            Feedback.error(SettingsCatalog.invalidValue(option));
        }
    }

    private static Object parseSliderValue(SettingsCatalog.Option option, String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            double input = Double.parseDouble(trimmed);
            if (!Double.isFinite(input)) return null;
            if (option.current() instanceof Integer) {
                if (input < Integer.MIN_VALUE || input > Integer.MAX_VALUE) return null;
                int value = (int) Math.round(input);
                return SettingsCatalog.accepts(option, value) ? value : null;
            }
            double value = Math.round(input * 100d) / 100d;
            return SettingsCatalog.accepts(option, value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Toggle and slider drawing
    private float advanceToggle(String key, boolean on, float delta) {
        float target = on ? 1f : 0f;
        if (!Config.ANIM_ENABLED.get()) {
            toggleAnim.put(key, target);
            return target;
        }
        float current = toggleAnim.getOrDefault(key, target);
        float step = delta / TOGGLE_SECONDS;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        toggleAnim.put(key, current);
        return current;
    }

    private void toggle(GuiGraphics g, int x, int y, float progress, boolean hovered, float alpha) {
        GlassToggle.drawTrack(g, x, y, progress * progress * (3f - 2f * progress), hovered, alpha);
    }

    private void slider(GuiGraphics g, int x, int y, double fraction, boolean hovered) {
        int trackY = y + SLIDER_H / 2 - 2;
        g.fill(x, trackY, x + SLIDER_W, trackY + 3, 0xFF3A3A3A);
        int filled = (int) Math.round(Mth.clamp(fraction, 0, 1) * (SLIDER_W - 4));
        g.fill(x, trackY, x + filled + 4, trackY + 3, accent());
        int knobX = x + filled;
        g.fill(knobX, y, knobX + 4, y + SLIDER_H, hovered ? 0xFFFFFFFF : 0xFFDCDCDC);
    }

    // Choice and picker popups
    private int popupTop(int height) {
        int below = choiceY + choiceH + 1;
        if (below + height <= listBottom) {
            return below;
        }
        return Math.max(panelY + 2, choiceY - height - 1);
    }

    private void renderChoicePopup(GuiGraphics g, int mouseX, int mouseY) {
        if (openPicker != null) {
            renderListPopup(g, openPicker.choices(), openPicker.picked(), AutoCombineRows::tabTitle, mouseX, mouseY);
            return;
        }
        if (openDev != null) {
            renderListPopup(g, openDev.choices(), openDev.picked(), AllSettingsScreen::devChoiceLabel, mouseX, mouseY);
            return;
        }
        if (openChoice == null) {
            return;
        }
        Enum<?>[] values = SettingsCatalog.choices(openChoice);
        int height = values.length * CHOICE_H + 2;
        int y = popupTop(height);
        GlassDropdown.begin(g);
        GlassDropdown.panel(g, choiceX, y, choiceW, height);
        for (int i = 0; i < values.length; i++) {
            int rowY = y + 1 + i * CHOICE_H;
            boolean hovered = inside(mouseX, mouseY, choiceX, rowY, choiceW, CHOICE_H);
            boolean current = values[i].equals(openChoice.current());
            GlassDropdown.row(g, choiceX, rowY, choiceW, CHOICE_H, hovered);
            g.drawString(this.font, this.font.plainSubstrByWidth(choiceLabel(values[i]), choiceW - 10),
                    choiceX + 5, rowY + 3, GlassDropdown.rowText(current, true), shadow());
        }
        GlassDropdown.end(g);
    }

    private void renderListPopup(GuiGraphics g, List<String> choices, String picked, UnaryOperator<String> labels,
            int mouseX, int mouseY) {
        int height = choices.size() * CHOICE_H + 2;
        int y = popupTop(height);
        GlassDropdown.begin(g);
        GlassDropdown.panel(g, choiceX, y, choiceW, height);
        for (int i = 0; i < choices.size(); i++) {
            int rowY = y + 1 + i * CHOICE_H;
            boolean hovered = inside(mouseX, mouseY, choiceX, rowY, choiceW, CHOICE_H);
            GlassDropdown.row(g, choiceX, rowY, choiceW, CHOICE_H, hovered);
            String label = labels.apply(choices.get(i));
            g.drawString(this.font, this.font.plainSubstrByWidth(label, choiceW - 10), choiceX + 5, rowY + 3,
                    GlassDropdown.rowText(choices.get(i).equals(picked), true), shadow());
        }
        GlassDropdown.end(g);
    }

    private void handleListClick(List<String> choices, Consumer<String> pick, double mouseX, double mouseY) {
        int y = popupTop(choices.size() * CHOICE_H + 2);
        for (int i = 0; i < choices.size(); i++) {
            if (inside(mouseX, mouseY, choiceX, y + 1 + i * CHOICE_H, choiceW, CHOICE_H)) {
                pick.accept(choices.get(i));
                Feedback.click();
                break;
            }
        }
        openPicker = null;
        openDev = null;
        layoutRows();
    }

    // Mouse input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (LoadingSpinner.closePreview() || popup.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (sliderEditOption != null && sliderEditBox != null
                && !sliderEditBox.isMouseOver(mouseX, mouseY)) {
            closeSliderEdit(true);
        }
        if (openPicker != null) {
            handleListClick(openPicker.choices(), openPicker::pick, mouseX, mouseY);
            return true;
        }
        if (openDev != null) {
            handleListClick(openDev.choices(), openDev::pick, mouseX, mouseY);
            return true;
        }
        if (openChoice != null) {
            handleChoiceClick(mouseX, mouseY);
            return true;
        }

        if (page == Page.SETTINGS && bar.mouseClicked(mouseX, mouseY)) {
            setFocused(null);
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        setFocused(null);
        sidebar.layout();

        if (GlassArrow.containsEdge(mouseX, mouseY, true, this.width, this.height)) {
            Feedback.click();
            onClose();
            return true;
        }

        if (sidebar.mouseClicked(mouseX, mouseY)) {
            return true;
        }

        int resetX = resetX();
        if (page == Page.SETTINGS && inside(mouseX, mouseY, resetX, panelY + MenuLayout.SPACE_WIDE, RESET_W, SEARCH_H)) {
            Feedback.click();
            confirmReset();
            return true;
        }

        if (mouseX >= contentX && mouseX < contentX + contentW && mouseY >= listTop && mouseY < listBottom) {
            return clickRow(mouseX, mouseY);
        }
        return false;
    }

    private void handleChoiceClick(double mouseX, double mouseY) {
        Enum<?>[] values = SettingsCatalog.choices(openChoice);
        int height = values.length * CHOICE_H + 2;
        int y = popupTop(height);
        for (int i = 0; i < values.length; i++) {
            int rowY = y + 1 + i * CHOICE_H;
            if (inside(mouseX, mouseY, choiceX, rowY, choiceW, CHOICE_H)) {
                SettingsCatalog.apply(openChoice, values[i]);
                Feedback.click();
                break;
            }
        }
        openChoice = null;
        layoutRows();
    }

    // Click handling
    private void clearSearch() {
        if (query.isEmpty()) {
            return;
        }
        query = "";
        lastQuery = "";
        searchBox.setValue("");
    }

    private boolean clickRow(double mouseX, double mouseY) {
        if (page != Page.SETTINGS) {
            return infoPane.mouseClicked(mouseX, mouseY);
        }
        int offset = bar.displayed();
        for (Row row : rows) {
            int y = listTop + row.y - offset;
            if (mouseY < y || mouseY >= y + row.height) {
                continue;
            }
            if (row.kind == RowKind.DEV) {
                return clickDev(row, y, mouseX, mouseY);
            }
            if (row.kind == RowKind.AUTO) {
                return clickAuto(row, mouseX, mouseY);
            }
            if (row.kind == RowKind.CLEAR_CACHE) {
                return clickClearCache(row, mouseX, mouseY);
            }
            if (row.kind != RowKind.CARD) {
                return false;
            }
            return clickControl(row, mouseX, mouseY);
        }
        return false;
    }

    // Click on auto rows and controls
    private int pickerWidth(AutoCombineRows.Row auto) {
        int widest = 0;
        for (String choice : auto.choices()) {
            widest = Math.max(widest, this.font.width(AutoCombineRows.tabTitle(choice)));
        }
        return Mth.clamp(widest + 20, CHOICE_MIN_W, CHOICE_MAX_W);
    }

    private boolean clickAuto(Row row, double mouseX, double mouseY) {
        AutoCombineRows.Row auto = row.auto;
        if (auto.isPicker()) {
            int width = pickerWidth(auto);
            int x = row.controlRight - width;
            if (!inside(mouseX, mouseY, x, row.controlMiddle - CHOICE_H / 2, width, CHOICE_H)) {
                return false;
            }
            openPicker = auto;
            choiceX = x;
            choiceY = row.controlMiddle - CHOICE_H / 2;
            choiceH = CHOICE_H;
            choiceW = width;
            Feedback.click();
            return true;
        }
        int x = row.controlRight - TOGGLE_W;
        if (!inside(mouseX, mouseY, x, row.controlMiddle - TOGGLE_H / 2, TOGGLE_W, TOGGLE_H)
                || auto.state() == AutoCombineRows.State.NOT_POSSIBLE || !auto.clickable()) {
            return false;
        }
        auto.toggle();
        Feedback.click();
        layoutRows();
        return true;
    }

    private boolean clickControl(Row row, double mouseX, double mouseY) {
        SettingsCatalog.Option option = row.option;
        if (SettingsCatalog.dormant(option)) {
            return false;
        }
        int right = row.controlRight;
        int middle = row.controlMiddle;
        switch (option.kind()) {
            case TOGGLE -> {
                int x = right - TOGGLE_W;
                if (inside(mouseX, mouseY, x, middle - TOGGLE_H / 2, TOGGLE_W, TOGGLE_H)) {
                    SettingsCatalog.apply(option, !Boolean.TRUE.equals(option.current()));
                    Feedback.click();
                    return true;
                }
            }

            case CHOICE -> {
                int width = choiceWidth(option);
                int x = right - width;
                if (inside(mouseX, mouseY, x, middle - CHOICE_H / 2, width, CHOICE_H)) {
                    openChoice = option;
                    choiceX = x;
                    choiceY = middle - CHOICE_H / 2;
                    choiceH = CHOICE_H;
                    choiceW = width;
                    Feedback.click();
                    return true;
                }
            }

            case SLIDER -> {
                int x = right - SLIDER_W;
                int labelWidth = this.font.width(sliderLabel(option));
                if (hasControlDown()
                        && inside(mouseX, mouseY, x - 6 - labelWidth, middle - BOX_H / 2,
                                SLIDER_W + 6 + labelWidth, BOX_H)) {
                    Feedback.click();
                    openSliderEdit(option);
                    return true;
                }
                if (inside(mouseX, mouseY, x, middle - SLIDER_H / 2, SLIDER_W, SLIDER_H)) {
                    dragging = option;
                    dragSlider(option, (mouseX - x - 2) / (SLIDER_W - 4d));
                    return true;
                }
            }

            case LIST -> {
                int x = right - LIST_BUTTON_W;
                if (inside(mouseX, mouseY, x, middle - CHOICE_H / 2, LIST_BUTTON_W, CHOICE_H)) {
                    Feedback.click();
                    ScreenNav.push(this, () -> new SettingsListScreen(option));
                    return true;
                }
            }
            default -> {
                return false;
            }
        }
        return false;
    }

    // Reset to defaults
    private Component scopeLabel() {
        if (!query.trim().isEmpty()) {
            return Component.translatable("creativeretabbed.settings.reset.searchScope");
        }
        return selected >= 0 && selected < categories.size()
                ? categories.get(selected).label()
                : Component.empty();
    }

    private void confirmReset() {
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                resetVisible();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("creativeretabbed.settings.reset.title"),
                Component.translatable("creativeretabbed.settings.reset.message", scopeLabel())));
    }

    private void resetVisible() {
        boolean searching = !query.trim().isEmpty();
        for (Row row : rows) {
            if (row.option != null) {
                SettingsCatalog.stage(row.option, row.option.spec().correct(null));
            }
            row.dev.forEach(DevPage.Item::reset);
        }
        if (!searching) {
            AutoCombineRows.reset(rows.stream().map(row -> row.auto).filter(Objects::nonNull).toList());
        }
        Config.save();
        for (ValueBox box : boxes) {
            box.refresh();
        }
        layoutRows();
    }

    // Drag, release, scroll and keys
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (popup.mouseDragged(mouseY)) {
            return true;
        }
        if (page != Page.SETTINGS) {
            return infoPane.mouseDragged(mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (bar.mouseDragged(mouseY)) {
            return true;
        }
        if (dragging != null) {
            int right = 0;
            for (Row row : rows) {
                if (row.option == dragging) {
                    right = row.controlRight;
                }
            }
            dragSlider(dragging, (mouseX - (right - SLIDER_W) - 2) / (SLIDER_W - 4d));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        popup.mouseReleased();
        bar.mouseReleased();
        infoPane.mouseReleased();
        if (dragging != null) {
            glide(dragging).release();
            Config.save();
            dragging = null;
            layoutRows();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (popup.mouseScrolled(scrollY) || openChoice != null || openPicker != null || openDev != null) {
            return true;
        }
        if (sidebar.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (page != Page.SETTINGS) {
            return infoPane.mouseScrolled(mouseX, mouseY, scrollY)
                    || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (mouseY >= listTop && mouseY < listBottom && mouseX >= contentX) {
            return bar.wheel(scrollY);
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return !popup.isOpen() && super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (LoadingSpinner.closePreview() || popup.keyPressed(keyCode)) {
            return true;
        }
        if ((openChoice != null || openPicker != null || openDev != null) && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            openChoice = null;
            openPicker = null;
            openDev = null;
            return true;
        }
        if (sliderEditOption != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                closeSliderEdit(true);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closeSliderEdit(false);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Helpers
    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void magnifier(GuiGraphics g, int x, int y, int color) {
        GlassSidebar.magnifier(g, x, y, color);
    }

    // Closing and saving
    @Override
    public void onClose() {
        closeSliderEdit(true);
        for (ValueBox box : boxes) {
            box.commit();
        }
        Config.save();
        if (menuContentChanged()) {
            Presets.applyLive();
        }
        ScreenSwoosh.push(() -> parent, parent instanceof SwooshPanels);
    }

    private boolean menuContentChanged() {
        if (!autoOpenedWith.equals(AutoCombineRows.savedChoices())) {
            return true;
        }
        for (Map.Entry<ModConfigSpec.ConfigValue<?>, Object> entry : openedWith.entrySet()) {
            if (SettingsCatalog.affectsMenu(entry.getKey())
                    && !Objects.equals(entry.getKey().get(), entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    private static final class Row {

        // State
        final RowKind kind;
        final Component header;
        final SettingsCatalog.Option option;
        AutoCombineRows.Row auto;
        List<DevPage.Item> dev = List.of();
        int columns = 1;
        int color;
        List<FormattedCharSequence> title = List.of();
        List<FormattedCharSequence> description = List.of();
        String emptyTitleKey;
        String emptyDescKey;
        int textH;
        boolean truncated;
        ValueBox box;
        int y;
        int height;
        int controlRight;
        int controlMiddle;

        // Construction
        private Row(RowKind kind, Component header, SettingsCatalog.Option option) {
            this.kind = kind;
            this.header = header;
            this.option = option;
        }

        // Factories
        static Row header(Component title, int color) {
            Row row = new Row(RowKind.HEADER, title, null);
            row.color = color;
            return row;
        }

        static Row card(SettingsCatalog.Option option) {
            return new Row(RowKind.CARD, null, option);
        }

        static Row dev(List<DevPage.Item> items, int columns) {
            Row row = new Row(RowKind.DEV, null, null);
            row.dev = items;
            row.columns = columns;
            return row;
        }

        static Row auto(AutoCombineRows.Row auto) {
            Row row = new Row(RowKind.AUTO, null, null);
            row.auto = auto;
            return row;
        }
    }

    private final class ValueBox extends EditBox {

        // State
        private final SettingsCatalog.Option option;
        private boolean valid = true;
        int frameX;
        int frameY;

        // Construction
        ValueBox(SettingsCatalog.Option option, int width) {
            super(AllSettingsScreen.this.font, 0, 0, width - 8, BOX_H, option.title());
            this.option = option;
            setBordered(false);
            setMaxLength(256);
            setValue(display(option));
            setResponder(text -> valid = parse(text) != null);
        }

        // Value handling
        void refresh() {
            setValue(display(option));
            valid = true;
        }

        private String display(SettingsCatalog.Option target) {
            return SettingsCatalog.display(target);
        }

        private Object parse(String text) {
            return SettingsCatalog.parse(option, text);
        }

        void commit() {
            Object parsed = parse(getValue());
            if (parsed != null) {
                SettingsCatalog.stage(option, parsed);
            } else {
                Feedback.error(SettingsCatalog.invalidValue(option));
                refresh();
            }
        }

        // Focus and keys
        @Override
        public void setFocused(boolean focused) {
            boolean was = isFocused();
            super.setFocused(focused);
            if (was && !focused) {
                commit();
                Config.save();
            }
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
                commit();
                Config.save();
                setFocused(false);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        // Drawing
        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int width = getWidth() + 8;
            g.blitSprite(isFocused() ? VANILLA_FIELD_FOCUS : VANILLA_FIELD, frameX, frameY, width, BOX_H);
            if (!valid) {
                outline(g, frameX, frameY, width, BOX_H, 0xFFD85B5B);
            }
            setTextColor(valid ? titleTextColor() : 0xFFD85B5B);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }
    }
}
