package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.systems.RenderSystem;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ScreenEvent;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

public final class CreativeTabTools extends AbstractWidget {

    // Sizes
    private static final int CELL_W = 9;
    private static final int CELL_H = 10;
    private static final int OFFSET_Y = 4;
    private static final int FIELD_H = 12;
    private static final int FIELD_W = 90;
    private static final int FIELD_LEFT = 80;
    private static final int CLASSIC_SLOT_X = 160;
    private static final int SLOT_STEP = CELL_W + 2;
    private static final int BUTTON_Y = OFFSET_Y + 1;
    private static final long EXPAND_MS = 180;
    private static final float FIELD_FADE = 0.3f;

    // Button textures
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/creative_tab_tools.png");
    private static final int SHEET_W = 36;
    private static final int SHEET_H = 10;
    private static final ToolButtonArt SPRITE = new ToolButtonArt(TEXTURE, "dynamic/creative_tab_tools", SHEET_W,
            SHEET_H, CELL_W, ToolButtonArt.Cell.BUTTON, ToolButtonArt.Cell.BUTTON_HOVER, ToolButtonArt.Cell.GLYPH,
            ToolButtonArt.Cell.GLYPH_HOVER);
    private static final ResourceLocation EDIT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/creative_edit_button.png");
    private static final ToolButtonArt EDIT_SPRITE = new ToolButtonArt(EDIT_TEXTURE, "dynamic/creative_edit_button",
            SHEET_W, SHEET_H, CELL_W, ToolButtonArt.Cell.BUTTON, ToolButtonArt.Cell.BUTTON_HOVER,
            ToolButtonArt.Cell.GLYPH, ToolButtonArt.Cell.GLYPH_HOVER);

    // Search field textures
    private static final ResourceLocation FIELD_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/creative_search_field.png");
    private static final int FIELD_TEXTURE_W = 90;
    private static final ResourceLocation SEARCH_BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tab_item_search.png");
    private static final int SEARCH_BACKGROUND_U = 80;
    private static final int SEARCH_BACKGROUND_W = 90;
    private static final int FIELD_CAP = 2;

    // Field source
    private enum FieldSource { OWN, SEARCH_TAB, FILLS }

    private static FieldSource fieldSource;
    private static int fieldFill;

    // Sprite offsets
    private static final int MERGED_U = 18;
    private static final int HOVER_SHIFT = 9;

    // Hit regions
    private enum Region { NONE, SEARCH, CLOSE, EDIT }

    // State
    private static boolean open;
    private static String query = "";
    private static float animFrom;
    private static float animTo;
    private static long animStart = -1L;
    private static CreativeModeTab lastTab;
    private static CreativeTabTools live;

    // Instance state
    private final CreativeModeInventoryScreen screen;
    private final EditBox box;
    private boolean focusBoxPending;
    private Region tooltipRegion = Region.NONE;
    private Tooltip tooltip;

    // Construction
    private CreativeTabTools(CreativeModeInventoryScreen screen, EditBox box) {
        super(0, 0, CELL_W, CELL_H, Component.translatable("creativeretabbed.creative.tools.search"));
        this.screen = screen;
        this.box = box;
    }

    // Installing
    public static void install(ScreenEvent.Init.Post event, CreativeModeInventoryScreen screen) {
        live = null;
        if (!Config.creativeSearchButton() && !Config.creativeEditButton()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        EditBox box = new EditBox(mc.font, 0, 0, FIELD_W - 4, mc.font.lineHeight,
                Component.translatable("creativeretabbed.creative.tools.search"));
        box.setBordered(false);
        box.setMaxLength(50);
        box.setTextColor(0xFFFFFF);
        box.setVisible(false);
        box.setValue(query);
        CreativeTabTools tools = new CreativeTabTools(screen, box);
        box.setResponder(tools::onQueryChanged);
        live = tools;
        event.addListener(tools);
        event.addListener(box);
        if (open) {
            tools.focusBoxPending = true;
        }
    }

    // Lifecycle
    public static void invalidate() {
        SPRITE.invalidate();
        EDIT_SPRITE.invalidate();
        fieldSource = null;
    }

    public static void onMenuClosed() {
        CreativeHint.closeChooser();
        reset();
        lastTab = null;
        live = null;
    }

    public static void onSelectTab(CreativeModeTab tab) {
        if (tab == lastTab) {
            return;
        }
        lastTab = tab;
        CreativeHint.closeChooser();
        if (open || !query.isEmpty()) {
            reset();
            if (live != null) {
                live.box.setResponder(text -> {});
                live.box.setValue("");
                live.box.setVisible(false);
                live.box.setFocused(false);
                live.box.setResponder(live::onQueryChanged);
            }
        }
    }

    // Reset
    private static void reset() {
        open = false;
        query = "";
        animFrom = 0f;
        animTo = 0f;
        animStart = -1L;
    }

    // Visibility and query
    private static CreativeModeTab selectedTab() {
        return CreativeModeInventoryScreenAccessor.getSelectedTab();
    }

    private static boolean shownFor(CreativeModeTab tab) {
        return (Config.creativeSearchButton() || Config.creativeEditButton()) && tab != null
                && tab.getType() == CreativeModeTab.Type.CATEGORY;
    }

    private static boolean searchShownFor(CreativeModeTab tab) {
        return Config.creativeSearchButton() && shownFor(tab);
    }

    public static boolean filtering() {
        return open && !query.isBlank() && searchShownFor(selectedTab());
    }

    public static String indexQuery() {
        return open && searchShownFor(selectedTab()) ? normalized(query) : "";
    }

    // Animation math
    private static float fieldAlpha(float progress) {
        return Mth.clamp(progress / FIELD_FADE, 0f, 1f);
    }

    private static float mergedAt(float progress) {
        return Mth.clamp((progress - 0.2f) / 0.5f, 0f, 1f);
    }

    static int fieldFillColor() {
        return fieldFill();
    }

    // Filtering
    private static String normalized(String text) {
        return text.trim().toLowerCase(Locale.ROOT);
    }

    static boolean matchesItem(ItemStack stack, String needle) {
        return stack != null && !stack.isEmpty() && normalized(stack.getHoverName().getString()).contains(needle);
    }

    public static Collection<ItemStack> filter(Collection<ItemStack> items) {
        if (!filtering() || items == null) {
            return items;
        }
        String needle = normalized(query);
        var tabId = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selectedTab());
        var sections = FancyTabSections.REGISTERED_TABS.get(tabId);
        var byTitle = ItemStackLinkedSet.createTypeAndComponentsSet();
        if (sections != null) {
            for (var section : sections) {
                if (normalized(CrtSection.titleOf(section).getString()).contains(needle)) {
                    byTitle.addAll(section.items().getStacks());
                }
            }
        }
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : items) {
            if (matchesItem(stack, needle) || (stack != null && !stack.isEmpty() && byTitle.contains(stack))) {
                out.add(stack);
            }
        }
        return out;
    }

    // Lookups for the creative screen
    static IndexPanelSkin.Rect editButton(CreativeModeInventoryScreen screen) {
        if (live == null || live.screen != screen || !Config.creativeEditButton() || !shownFor(selectedTab())) {
            return null;
        }
        return new IndexPanelSkin.Rect(live.editX(), screen.getGuiTop() + BUTTON_Y, CELL_W, CELL_H);
    }

    public static int titleLimit(CreativeModeInventoryScreen screen) {
        if (live == null || live.screen != screen || !shownFor(selectedTab())) {
            return Integer.MAX_VALUE;
        }
        return live.leftEdge() - screen.getGuiLeft() - 2;
    }

    // Keyboard input
    public static boolean keyPressed(CreativeModeInventoryScreen screen, int keyCode, int scanCode, int modifiers) {
        if (live == null || live.screen != screen || !open || !searchShownFor(selectedTab())) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            live.close();
            return true;
        }
        if (!live.box.isFocused()) {
            return false;
        }
        live.box.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    public static boolean charTyped(CreativeModeInventoryScreen screen, char codePoint, int modifiers) {
        if (live == null || live.screen != screen || !open || !live.box.isFocused()) {
            return false;
        }
        live.box.charTyped(codePoint, modifiers);
        return true;
    }

    public static boolean closeForJump(CreativeModeInventoryScreen screen) {
        if (live == null || live.screen != screen || !filtering()) {
            return false;
        }
        live.close();
        return true;
    }

    // Search field actions
    private void onQueryChanged(String text) {
        if (text.equals(query)) {
            return;
        }
        query = text;
        refreshGrid();
    }

    private void refreshGrid() {
        CreativeModeTab tab = selectedTab();
        if (tab == null || tab.getType() != CreativeModeTab.Type.CATEGORY) {
            return;
        }
        CreativeModeInventoryScreenAccessor accessor = (CreativeModeInventoryScreenAccessor) screen;
        accessor.invokeRefreshCurrentTabContents(tab.getDisplayItems());
        accessor.setScrollOffs(0f);
        screen.getMenu().scrollTo(0f);
    }

    private void openSearch() {
        open = true;
        animate(1f);
        focusBoxPending = true;
    }


    private void close() {
        open = false;
        animate(0f);
        box.setFocused(false);
        box.setVisible(false);
        if (screen.getFocused() == box) {
            screen.setFocused(null);
        }
        box.setValue("");
        if (!query.isEmpty()) {
            query = "";
            refreshGrid();
        }
    }

    // Animation
    private static void animate(float to) {
        float now = progress();
        animFrom = now;
        animTo = to;
        animStart = Config.ANIM_ENABLED.get() ? System.currentTimeMillis() : -1L;
    }

    private static float progress() {
        if (animStart < 0L) {
            return animTo;
        }
        float t = Mth.clamp((System.currentTimeMillis() - animStart) / (float) EXPAND_MS, 0f, 1f);
        if (t >= 1f) {
            animStart = -1L;
            return animTo;
        }
        float inv = 1f - t;
        return Mth.lerp(1f - inv * inv * inv, animFrom, animTo);
    }

    // Positions
    private static int slotX(CreativeModeInventoryScreen screen, int slot) {
        if (SectionRail.wide(screen)) {
            return SectionRail.toolSlotX(screen, slot);
        }
        return CLASSIC_SLOT_X - slot * SLOT_STEP;
    }

    private static int sectionSlots(CreativeModeInventoryScreen screen) {
        return SectionRail.sectionButtonShown(screen) ? 1 : 0;
    }

    private int editX() {
        return screen.getGuiLeft() + slotX(screen, sectionSlots(screen));
    }

    private int searchX() {
        int slot = sectionSlots(screen) + (Config.creativeEditButton() ? 1 : 0);
        return screen.getGuiLeft() + slotX(screen, slot);
    }

    private int openLeft() {
        return screen.getGuiLeft() + FIELD_LEFT;
    }

    private int fieldRight() {
        return searchX() + CELL_W + 1;
    }

    private int fieldLeft() {
        float progress = Mth.clamp(progress(), 0f, 1f);
        int search = searchX();
        return search - Math.round((search - openLeft()) * progress);
    }

    private int leftEdge() {
        return Config.creativeSearchButton() ? Math.min(fieldLeft(), searchX()) : editX();
    }

    // Region hit testing
    private Region regionAt(double mouseX, double mouseY) {
        int y = screen.getGuiTop() + BUTTON_Y;
        if (mouseY < y || mouseY >= y + CELL_H) {
            return Region.NONE;
        }
        int search = searchX();
        if (Config.creativeSearchButton() && mouseX >= search && mouseX < search + CELL_W) {
            if (open) {
                return Region.CLOSE;
            }
            return progress() <= 0f ? Region.SEARCH : Region.NONE;
        }
        int edit = editX();
        if (Config.creativeEditButton() && mouseX >= edit && mouseX < edit + CELL_W) {
            return Region.EDIT;
        }
        return Region.NONE;
    }

    // Layout update
    private boolean layout() {
        boolean shown = shownFor(selectedTab());
        boolean searchShown = searchShownFor(selectedTab());
        float progress = Mth.clamp(progress(), 0f, 1f);
        box.setVisible(searchShown && open && progress > 0.8f);
        if (focusBoxPending && searchShown && open) {
            focusBoxPending = false;
            screen.setFocused(box);
            box.setFocused(true);
        }
        if (!shown) {
            CreativePageButton.trackCursor(this, false, false);
            refreshTooltip(Region.NONE);
            return false;
        }
        int search = searchX();
        int left = Config.creativeSearchButton() ? search : editX();
        int right = Config.creativeEditButton() ? editX() + CELL_W : search + CELL_W;
        setX(left);
        setY(screen.getGuiTop() + BUTTON_Y);
        setWidth(right - left);
        int textX = fieldLeft() + 2;
        box.setX(textX);
        box.setY(screen.getGuiTop() + OFFSET_Y + 2);
        box.setWidth(Math.max(1, search - 2 - textX));
        return true;
    }

    // Rendering
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!layout()) {
            return;
        }
        Region hover = regionAt(mouseX, mouseY);
        refreshTooltip(hover);
        if (tooltip != null) {
            int cellX = hover == Region.EDIT ? editX() : searchX();
            screen.setTooltipForNextRenderPass(tooltip,
                    WhiteTooltip.positioner(new ScreenRectangle(cellX, screen.getGuiTop() + BUTTON_Y, CELL_W, CELL_H)),
                    true);
        }
        CreativePageButton.trackCursor(this, hover != Region.NONE, true);

        float progress = Mth.clamp(progress(), 0f, 1f);
        int y = screen.getGuiTop() + OFFSET_Y;
        RenderSystem.enableBlend();

        // Draw the search field
        if (progress > 0f) {
            drawField(g, fieldLeft(), fieldRight(), y, fieldAlpha(progress));
        }

        // Draw the buttons
        int buttonY = screen.getGuiTop() + BUTTON_Y;
        if (Config.creativeSearchButton()) {
            ResourceLocation texture = SPRITE.texture(fieldFill());
            int search = searchX();
            int shift = hover == Region.SEARCH || hover == Region.CLOSE ? HOVER_SHIFT : 0;
            float merged = mergedAt(progress);
            if (merged < 1f) {
                g.setColor(1f, 1f, 1f, 1f - merged);
                cell(g, texture, search, buttonY, shift);
            }
            if (merged > 0f) {
                g.setColor(1f, 1f, 1f, merged);
                cell(g, texture, search, buttonY, MERGED_U + shift);
            }
            g.setColor(1f, 1f, 1f, 1f);
        }
        if (Config.creativeEditButton()) {
            boolean lit = hover == Region.EDIT || CreativeHint.lights(editButton(screen));
            cell(g, EDIT_SPRITE.texture(fieldFill()), editX(), buttonY, lit ? HOVER_SHIFT : 0);
        }
    }

    // Field drawing
    private static void drawField(GuiGraphics g, int left, int right, int y, float alpha) {
        g.setColor(1f, 1f, 1f, alpha);
        switch (fieldSource()) {
            case OWN -> drawFieldSprite(g, FIELD_TEXTURE, 0, FIELD_TEXTURE_W, FIELD_TEXTURE_W, FIELD_H, left, right, y);
            case SEARCH_TAB -> drawFieldSprite(g, SEARCH_BACKGROUND, SEARCH_BACKGROUND_U, SEARCH_BACKGROUND_W, 256,
                    256, left, right, y);
            case FILLS -> drawFieldFills(g, left, right, y, alpha);
        }
        g.setColor(1f, 1f, 1f, 1f);
    }

    private static FieldSource fieldSource() {
        if (fieldSource == null) {
            if (PackArt.fromPack(FIELD_TEXTURE)) {
                fieldSource = FieldSource.OWN;
                fieldFill = PackArt.sample(FIELD_TEXTURE, FIELD_TEXTURE_W, FIELD_TEXTURE_W / 2, FIELD_H / 2,
                        MenuPixels.palette().slot());
            } else if (PackArt.fromPack(SEARCH_BACKGROUND)) {
                fieldSource = FieldSource.SEARCH_TAB;
                fieldFill = PackArt.sample(SEARCH_BACKGROUND, 256, SEARCH_BACKGROUND_U + SEARCH_BACKGROUND_W / 2,
                        OFFSET_Y + FIELD_H / 2, MenuPixels.palette().slot());
            } else {
                fieldSource = FieldSource.FILLS;
            }
        }
        return fieldSource;
    }

    private static int fieldFill() {
        return fieldSource() == FieldSource.FILLS ? MenuPixels.palette().slot() : fieldFill;
    }

    private static void drawFieldSprite(GuiGraphics g, ResourceLocation texture, int u, int sourceW, int texW,
            int texH, int left, int right, int y) {
        int width = right - left;
        int cap = Math.min(FIELD_CAP, width / 2);
        int v = texture == SEARCH_BACKGROUND ? OFFSET_Y : 0;
        g.blit(texture, left, y, cap, FIELD_H, u, v, cap, FIELD_H, texW, texH);
        g.blit(texture, right - cap, y, cap, FIELD_H, u + sourceW - cap, v, cap, FIELD_H, texW, texH);
        if (width > cap * 2) {
            g.blit(texture, left + cap, y, width - cap * 2, FIELD_H, u + FIELD_CAP, v, sourceW - FIELD_CAP * 2,
                    FIELD_H, texW, texH);
        }
    }

    private static void drawFieldFills(GuiGraphics g, int left, int right, int y, float alpha) {
        MenuPixels.Palette colors = MenuPixels.palette();
        int slot = faded(colors.slot(), alpha);
        int edge = faded(MenuSkin.mixColor(colors.shadow(), colors.slot(), 0.36f), alpha);
        int highlight = faded(colors.highlight(), alpha);
        g.fill(left + 1, y + 1, right - 1, y + FIELD_H - 1, slot);
        g.fill(right - 1, y, right, y + 1, slot);
        g.fill(left, y, right - 1, y + 1, edge);
        g.fill(left, y + 1, left + 1, y + FIELD_H - 1, edge);
        g.fill(left, y + FIELD_H - 1, left + 1, y + FIELD_H, slot);
        g.fill(left + 1, y + FIELD_H - 1, right, y + FIELD_H, highlight);
        g.fill(right - 1, y + 1, right, y + FIELD_H - 1, highlight);
    }

    private static int faded(int color, float alpha) {
        return (Math.round((color >>> 24) * alpha) << 24) | (color & 0xFFFFFF);
    }

    // Button cells
    private static void cell(GuiGraphics g, ResourceLocation texture, int x, int y, int u) {
        blit(g, texture, x, y, CELL_W, CELL_H, u, 0, CELL_W, CELL_H);
    }

    private static void blit(GuiGraphics g, ResourceLocation texture, int x, int y, int width, int height,
            int u, int v, int uWidth, int vHeight) {
        g.blit(texture, x, y, width, height, u, v, uWidth, vHeight, SHEET_W, SHEET_H);
    }

    // Tooltip
    private void refreshTooltip(Region hover) {
        if (hover == tooltipRegion) {
            return;
        }
        tooltipRegion = hover;
        tooltip = switch (hover) {
            case SEARCH -> Tooltip.create(Component.translatable("creativeretabbed.creative.tools.search"));
            case CLOSE -> Tooltip.create(Component.translatable("creativeretabbed.creative.tools.close"));
            case EDIT -> Tooltip.create(Component.translatable("creativeretabbed.creative.tools.edit"));
            case NONE -> null;
        };
    }

    // Mouse input
    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return shownFor(selectedTab()) && regionAt(mouseX, mouseY) != Region.NONE;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!shownFor(selectedTab()) || !this.active || button != 0) {
            return false;
        }
        Region region = regionAt(mouseX, mouseY);
        if (region == Region.NONE) {
            return false;
        }
        playDownSound(Minecraft.getInstance().getSoundManager());
        switch (region) {
            case SEARCH -> openSearch();
            case CLOSE -> close();
            case EDIT -> CreativeHint.toggleChooser();
            case NONE -> {}
        }
        return true;
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
