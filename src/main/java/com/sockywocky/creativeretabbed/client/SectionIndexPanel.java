package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.mojang.blaze3d.systems.RenderSystem;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSource;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

public final class SectionIndexPanel {

    // Construction
    private SectionIndexPanel() {}

    // Constants
    private static final long ANIM_MS = 250;

    private static final ResourceLocation TOGGLE_TEXTURE_COLLAPSED =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/sidebar_toggle_collapsed.png");
    private static final ResourceLocation TOGGLE_TEXTURE_EXPANDED =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/sidebar_toggle_expanded.png");
    private static final int TOGGLE_LEFT = 6;
    private static final int TOGGLE_SIZE = 8;
    private static final int TOGGLE_HIT_PAD = 3;
    private static final int TOGGLE_HOVER = 0x50FFFFFF;

    private static final int TOGGLE_TEXT_GAP = 3;
    private static final ClassicPanelSkin SKIN = ClassicPanelSkin.INSTANCE;

    private static final ResourceLocation RAIL_BUTTON_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/section_rail_toggle.png");
    private static final int RAIL_BUTTON_SHEET_W = 36;
    private static final ToolButtonArt RAIL_BUTTON_SPRITE = new ToolButtonArt(RAIL_BUTTON_TEXTURE,
            "dynamic/section_rail_toggle", RAIL_BUTTON_SHEET_W, SectionRail.BUTTON_H, SectionRail.BUTTON_W,
            ToolButtonArt.Cell.BUTTON, ToolButtonArt.Cell.BUTTON_HOVER, ToolButtonArt.Cell.GLYPH,
            ToolButtonArt.Cell.GLYPH_HOVER);
    private static final int RAIL_HOVER = 0x80FFFFFF;
    private static final Object RAIL_CURSOR = new Object();
    private static final HoverFade HOVER = new HoverFade();


    // State
    private static boolean expanded = false;

    private static final SmoothScroll panelScroll = new SmoothScroll();

    private static long animStart = -1;
    private static int followed = -1;
    private static ResourceLocation pinnedId = null;
    private static float animFrom;
    private static float animTo;

    // Tab tracking
    private static ResourceLocation lastTabId = null;
    private static boolean ftsTab = false;
    private static List<Section<?>> ftsSections = null;
    private static List<Section<?>> visibleSections = List.of();

    // Visible sections after the search filter
    private static List<ResourceLocation> ids = null;
    private static List<Component> titles = List.of();
    private static List<ItemStack> icons = List.of();

    // All sections for the current tab
    private static List<ResourceLocation> allIds = List.of();
    private static List<Component> allTitles = List.of();
    private static List<ItemStack> allIcons = List.of();
    private static String appliedQuery = "";

    // Panel geometry
    private static IndexPanelSkin.View view(CreativeModeInventoryScreen screen, boolean withSelection) {
        return new IndexPanelSkin.View(ids == null ? 0 : ids.size(), icons, expanded,
                (float) panelScroll.displayed(), withSelection ? selectedIndex(screen) : -1);
    }

    private static IndexPanelSkin.Rect toggleRect(CreativeModeInventoryScreen screen) {
        return new IndexPanelSkin.Rect(screen.getGuiLeft() + TOGGLE_LEFT, screen.getGuiTop() + TOGGLE_LEFT,
                TOGGLE_SIZE, TOGGLE_SIZE);
    }

    private static IndexPanelSkin.Rect toggleHitRect(CreativeModeInventoryScreen screen) {
        IndexPanelSkin.Rect r = toggleRect(screen);
        return new IndexPanelSkin.Rect(r.x() - TOGGLE_HIT_PAD, r.y() - TOGGLE_HIT_PAD,
                r.w() + 2 * TOGGLE_HIT_PAD, r.h() + 2 * TOGGLE_HIT_PAD);
    }

    // Hover highlight
    static int hoverTint(int color, int index) {
        return HOVER.tint(color, index);
    }

    static float hoverStrength(int index) {
        return HOVER.strength(index);
    }

    public static void resetHover() {
        HOVER.reset();
    }

    public static void invalidate() {
        RAIL_BUTTON_SPRITE.invalidate();
        ftsSections = null;
        visibleSections = List.of();
        allIcons = List.of();
        icons = List.of();
    }

    // Toggle button
    private static void renderToggle(GuiGraphics gg, IndexPanelSkin.Rect rect, boolean hovered) {
        ResourceLocation texture = expanded ? TOGGLE_TEXTURE_EXPANDED : TOGGLE_TEXTURE_COLLAPSED;
        gg.blit(texture, rect.x(), rect.y(), 0f, 0f, rect.w(), rect.h(), rect.w(), rect.h());
        if (hovered) {
            gg.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + rect.h(), TOGGLE_HOVER);
        }
    }

    // Rendering
    public static void render(CreativeModeInventoryScreen screen, GuiGraphics gg, int mouseX, int mouseY) {
        refresh();
        if (ids == null) {
            CreativePageButton.trackCursor(RAIL_CURSOR, false, true);
            return;
        }
        tickAnimation(screen);
        if (SectionRail.wide(screen)) {
            if (railButtonOff()) {
                CreativePageButton.trackCursor(RAIL_CURSOR, false, true);
                return;
            }
            renderRailForeground(screen, gg, mouseX, mouseY);
            return;
        }
        // Follow the selected section
        int sel = selectedIndex(screen);
        if (expanded && sel != followed) {
            followed = sel;
            if (sel >= 0) {
                moveListTo(SKIN.followTarget(screen, ids.size(), sel, (float) panelScroll.target()));
            }
        }
        panelScroll.setTarget(Mth.clamp((float) panelScroll.target(), 0f, SKIN.maxScroll(screen, ids.size())));
        panelScroll.advance();

        IndexPanelSkin.View view = view(screen, true);
        IndexPanelSkin.Hit hit = SKIN.hitTest(screen, view, mouseX, mouseY);
        HOVER.frame(hit instanceof IndexPanelSkin.Hit.Entry entry ? entry.sectionIndex() : null);
        SKIN.render(screen, gg, view, mouseX, mouseY);

        boolean toggleHovered = toggleHitRect(screen).contains(mouseX, mouseY);
        renderToggle(gg, toggleRect(screen), toggleHovered);
        CreativePageButton.trackCursor(RAIL_CURSOR, toggleHovered || hit instanceof IndexPanelSkin.Hit.Entry, true);

        var font = Minecraft.getInstance().font;
        if (toggleHovered) {
            WhiteTooltip.Palette was = WhiteTooltip.arm();
            gg.renderTooltip(font, Component.translatable("creativeretabbed.index.toggle"), mouseX, mouseY);
            WhiteTooltip.restore(was);
            return;
        }
        if (hit instanceof IndexPanelSkin.Hit.Entry entry) {
            int i = entry.sectionIndex();
            SectionTooltip.render(gg, font, ids.get(i), titles.get(i), mouseX, mouseY);
        }
    }

    // Input
    public static boolean mouseClicked(CreativeModeInventoryScreen screen, double mouseX, double mouseY, int button) {
        refresh();
        if (ids == null) {
            return false;
        }
        if (SectionRail.wide(screen)) {
            return !railButtonOff() && railClicked(screen, mouseX, mouseY, button);
        }
        if (toggleHitRect(screen).contains(mouseX, mouseY)) {
            if (button == 0) {
                toggle(screen);
                Feedback.click();
            }
            return true;
        }
        switch (SKIN.hitTest(screen, view(screen, false), mouseX, mouseY)) {
            case IndexPanelSkin.Hit.Entry entry -> {
                if (button == 0) {
                    ResourceLocation target = ids.get(entry.sectionIndex());
                    CreativeTabTools.closeForJump(screen);
                    jumpTo(screen, target);
                    Feedback.click();
                }
            }
            case IndexPanelSkin.Hit.PanelBody ignored -> {

            }
            case IndexPanelSkin.Hit.None ignored -> {
                cancelAnimation();
                return false;
            }
        }
        return true;
    }

    public static boolean mouseReleased(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        refresh();
        if (ids == null) {
            return false;
        }
        if (SectionRail.wide(screen)) {
            return !railButtonOff() && railButton(screen).contains(mouseX, mouseY)
                    || (expanded && SectionRail.overTrack(screen, mouseX, mouseY));
        }
        if (toggleHitRect(screen).contains(mouseX, mouseY)) {
            return true;
        }
        return !(SKIN.hitTest(screen, view(screen, false), mouseX, mouseY) instanceof IndexPanelSkin.Hit.None);
    }

    public static boolean mouseScrolled(CreativeModeInventoryScreen screen, double mouseX, double mouseY, double scrollY) {
        refresh();
        if (ids == null || !expanded) {
            return false;
        }
        if (SectionRail.wide(screen)) {
            return railScrolled(screen, mouseX, mouseY, scrollY);
        }
        if (!SKIN.wheelOver(screen, view(screen, false), mouseX, mouseY)) {
            cancelAnimation();
            return false;
        }
        float max = SKIN.maxScroll(screen, ids.size());
        float wanted = Mth.clamp((float) (panelScroll.target() - scrollY * SKIN.wheelStep()), 0f, max);
        panelScroll.setTarget(wanted);
        return true;
    }

    // Scrolling to sections
    private static Integer rowOf(ResourceLocation id) {
        if (ftsTab && ftsSections != null) {
            for (Section<?> section : ftsSections) {
                if (section.id().equals(id)) {
                    int row = FTSInternal.getRowForSection(section);
                    return row < 0 ? null : row;
                }
            }
        }
        return null;
    }

    private static int selectedIndex(CreativeModeInventoryScreen screen) {
        int rows = Mth.positiveCeilDiv(screen.getMenu().items.size(), 9) - 5;
        int topRow = rows <= 0 ? 0
                : Math.round(((CreativeModeInventoryScreenAccessor) screen).getScrollOffs() * rows);
        if (pinnedId != null) {
            float offs = ((CreativeModeInventoryScreenAccessor) screen).getScrollOffs();
            int pinned = ids.indexOf(pinnedId);
            if (pinned >= 0 && (animStart >= 0 || Math.abs(offs - animTo) < 1.0E-4f)) {
                return pinned;
            }
            pinnedId = null;
        }
        if (CreativeTabTools.filtering()) {
            return -1;
        }
        int sel = -1;
        for (int i = 0; i < visibleSections.size(); i++) {
            int row = FTSInternal.getRowForSection(visibleSections.get(i));
            if (row < 0) {
                continue;
            }
            if (row <= topRow) {
                sel = i;
            } else {
                break;
            }
        }
        return sel;
    }

    private static void jumpTo(CreativeModeInventoryScreen screen, ResourceLocation id) {
        Integer row = rowOf(id);
        if (row == null) {
            return;
        }

        int rows = Mth.positiveCeilDiv(screen.getMenu().items.size(), 9) - 5;
        if (rows <= 0) {
            return;
        }
        animFrom = ((CreativeModeInventoryScreenAccessor) screen).getScrollOffs();
        animTo = Mth.clamp(row / (float) rows, 0f, 1f);
        animStart = System.currentTimeMillis();
        pinnedId = id;
    }

    private static void tickAnimation(CreativeModeInventoryScreen screen) {
        if (animStart < 0) {
            return;
        }
        float t = Mth.clamp((System.currentTimeMillis() - animStart) / (float) ANIM_MS, 0f, 1f);
        float inv = 1f - t;
        float eased = 1f - inv * inv * inv;
        float s = Mth.lerp(eased, animFrom, animTo);
        Runnable scroll = () -> {
            ((CreativeModeInventoryScreenAccessor) screen).setScrollOffs(s);
            screen.getMenu().scrollTo(s);
        };
        if (SimulatedSupport.isLoaded()) {
            SimulatedSource.scrollKeepingPark(scroll);
        } else {
            scroll.run();
        }
        if (t >= 1f) {
            animStart = -1;
        }
    }

    private static void cancelAnimation() {
        animStart = -1;
    }

    // Queries for the creative screen layout
    public static boolean active() {
        ResourceLocation tabId = selectedTabId();
        if (tabId == null) {
            return false;
        }
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tabId);
        return sections != null && !sections.isEmpty();
    }

    public static boolean shiftsTitle(CreativeModeInventoryScreen screen) {
        return !SectionRail.wide(screen) && active();
    }

    public static int titleLimit(CreativeModeInventoryScreen screen) {
        if (!SectionRail.sectionButtonShown(screen)) {
            return Integer.MAX_VALUE;
        }
        return SectionRail.buttonX(screen) - 2;
    }

    public static boolean railShowsSections(CreativeModeInventoryScreen screen) {
        if (!SectionRail.wide(screen)) {
            return false;
        }
        refresh();
        return ids != null && !railButtonOff() && expanded;
    }

    // Section rail
    private static boolean railButtonOff() {
        if (Config.creativeSectionButton()) {
            return false;
        }
        expanded = false;
        return true;
    }

    static IndexPanelSkin.Rect sectionButton(CreativeModeInventoryScreen screen) {
        refresh();
        if (ids == null) {
            return null;
        }
        if (SectionRail.wide(screen)) {
            return SectionRail.sectionButtonShown(screen) ? railButton(screen) : null;
        }
        return toggleRect(screen);
    }

    private static IndexPanelSkin.Rect railButton(CreativeModeInventoryScreen screen) {
        return new IndexPanelSkin.Rect(screen.getGuiLeft() + SectionRail.buttonX(screen),
                screen.getGuiTop() + SectionRail.BUTTON_Y, SectionRail.BUTTON_W, SectionRail.BUTTON_H);
    }

    private static float railMaxScroll() {
        return Math.max(0, ids.size() * SectionRail.CELL - SectionRail.TRACK_H);
    }

    private static int railCellAt(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        if (ids == null || !expanded) {
            return -1;
        }
        int x = screen.getGuiLeft() + SectionRail.TRACK_X;
        int y = screen.getGuiTop() + SectionRail.INNER_Y;
        if (mouseX < x || mouseX >= x + SectionRail.RAIL_W || mouseY < y || mouseY >= y + SectionRail.INNER_H) {
            return -1;
        }
        int origin = screen.getGuiTop() + SectionRail.TRACK_Y;
        int i = (int) Math.floor((mouseY - origin + panelScroll.displayed()) / SectionRail.CELL);
        return i >= 0 && i < ids.size() ? i : -1;
    }

    private static float railFollowTarget(int index, float current, float max) {
        float top = index * SectionRail.CELL;
        float wanted = current;
        if (top < wanted) {
            wanted = top;
        }
        if (top + SectionRail.CELL > wanted + SectionRail.TRACK_H) {
            wanted = top + SectionRail.CELL - SectionRail.TRACK_H;
        }
        return Mth.clamp(wanted, 0f, max);
    }

    // Expanding and scrolling helpers
    private static void moveListTo(float target) {
        if (Config.animOn(Config.ANIM_SMOOTH_SCROLL)) {
            panelScroll.setTarget(target);
        } else {
            panelScroll.jumpTo(target);
        }
    }

    private static void toggle(CreativeModeInventoryScreen screen) {
        expanded = !expanded;
        if (!expanded) {
            return;
        }
        int sel = selectedIndex(screen);
        followed = sel;
        if (sel < 0) {
            return;
        }
        float current = (float) panelScroll.target();
        panelScroll.jumpTo(SectionRail.wide(screen) ? railFollowTarget(sel, current, railMaxScroll())
                : SKIN.followTarget(screen, ids.size(), sel, current));
    }

    // Rail input
    private static boolean railClicked(CreativeModeInventoryScreen screen, double mouseX, double mouseY, int button) {
        if (railButton(screen).contains(mouseX, mouseY)) {
            if (button == 0) {
                toggle(screen);
                Feedback.click();
            }
            return true;
        }
        if (!expanded || !SectionRail.overTrack(screen, mouseX, mouseY)) {
            cancelAnimation();
            return false;
        }
        int index = railCellAt(screen, mouseX, mouseY);
        if (index >= 0 && button == 0) {
            ResourceLocation target = ids.get(index);
            CreativeTabTools.closeForJump(screen);
            jumpTo(screen, target);
            Feedback.click();
        }
        return true;
    }

    private static boolean railScrolled(CreativeModeInventoryScreen screen, double mouseX, double mouseY,
            double scrollY) {
        float max = railMaxScroll();
        if (max <= 0 || !SectionRail.overTrack(screen, mouseX, mouseY)) {
            cancelAnimation();
            return false;
        }
        moveListTo(Mth.clamp((float) (panelScroll.target() - scrollY * SectionRail.CELL), 0f, max));
        return true;
    }

    // Rail drawing
    public static void renderRailBackground(CreativeModeInventoryScreen screen, GuiGraphics gg, int mouseX,
            int mouseY) {
        if (!railShowsSections(screen)) {
            return;
        }
        float max = railMaxScroll();
        int sel = selectedIndex(screen);
        if (sel != followed) {
            followed = sel;
            if (sel >= 0) {
                moveListTo(railFollowTarget(sel, (float) panelScroll.target(), max));
            }
        }
        panelScroll.setTarget(Mth.clamp((float) panelScroll.target(), 0f, max));
        panelScroll.advance();

        float scroll = (float) panelScroll.displayed();
        int x = screen.getGuiLeft() + SectionRail.TRACK_X;
        int origin = screen.getGuiTop() + SectionRail.TRACK_Y;
        int top = screen.getGuiTop() + SectionRail.INNER_Y;
        int cell = SectionRail.CELL;
        MenuPixels.Palette colors = MenuPixels.palette();
        int activeFill = MenuSkin.mixColor(colors.shadow(), colors.slot(), 0.5f);
        int hover = railCellAt(screen, mouseX, mouseY);
        HOVER.frame(hover >= 0 ? hover : null);
        int first = Math.max(0, (int) (scroll / cell));

        gg.enableScissor(x, top, x + SectionRail.RAIL_W, top + SectionRail.INNER_H);
        for (int i = first; i < ids.size(); i++) {
            int y = origin + i * cell - Math.round(scroll);
            if (y >= top + SectionRail.INNER_H) {
                break;
            }
            gg.blit(MenuPixels.TAB_ITEMS, x, y, 8, 17, cell, cell);
            if (i == sel) {
                gg.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, activeFill);
            }
            gg.renderItem(icons.get(i), x + 1, y + 1);
            int wash = HOVER.tint(RAIL_HOVER, i);
            if (wash != 0) {
                gg.pose().pushPose();
                gg.pose().translate(0f, 0f, 300f);
                gg.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, wash);
                gg.pose().popPose();
            }
        }
        gg.disableScissor();
    }

    private static void renderRailForeground(CreativeModeInventoryScreen screen, GuiGraphics gg, int mouseX,
            int mouseY) {
        IndexPanelSkin.Rect button = railButton(screen);
        boolean hovered = button.contains(mouseX, mouseY);
        ResourceLocation texture = RAIL_BUTTON_SPRITE.texture(CreativeTabTools.fieldFillColor());
        RenderSystem.enableBlend();
        gg.blit(texture, button.x(), button.y(), hovered ? SectionRail.BUTTON_W : 0, 0, button.w(), button.h(),
                RAIL_BUTTON_SHEET_W, SectionRail.BUTTON_H);

        int index = railCellAt(screen, mouseX, mouseY);
        CreativePageButton.trackCursor(RAIL_CURSOR, hovered || index >= 0, true);
        var font = Minecraft.getInstance().font;
        if (hovered) {
            WhiteTooltip.Palette was = WhiteTooltip.arm();
            gg.renderTooltip(font, Component.translatable(expanded
                    ? "creativeretabbed.index.rail.hide" : "creativeretabbed.index.rail.show"),
                    mouseX, mouseY);
            WhiteTooltip.restore(was);
            return;
        }
        if (index >= 0) {
            SectionTooltip.render(gg, font, ids.get(index), titles.get(index), mouseX, mouseY);
        }
    }

    // Title position
    public static int titleX() {
        return TOGGLE_LEFT + TOGGLE_SIZE + TOGGLE_TEXT_GAP;
    }

    // Refreshing section data
    private static ResourceLocation selectedTabId() {
        CreativeModeTab tab = CreativeModeInventoryScreenAccessor.getSelectedTab();
        return tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
    }

    private static void refresh() {
        ResourceLocation tabId = selectedTabId();
        List<Section<?>> sections = tabId == null ? null : FancyTabSections.REGISTERED_TABS.get(tabId);
        boolean isFtsTab = sections != null && !sections.isEmpty();

        if (!isFtsTab) {
            ftsTab = false;
            ftsSections = null;
            visibleSections = List.of();
            if (!Objects.equals(tabId, lastTabId)) {
                lastTabId = tabId;
                cancelAnimation();
                panelScroll.jumpTo(0);
            }
            ids = null;
            titles = List.of();
            icons = List.of();
            allIds = List.of();
            allTitles = List.of();
            allIcons = List.of();
            appliedQuery = "";
            return;
        }

        boolean tabChanged = !Objects.equals(tabId, lastTabId);
        boolean sectionsChanged = FastSectionRows.changed(sections) || sections != ftsSections;
        ftsTab = true;
        lastTabId = tabId;
        if (tabChanged) {
            cancelAnimation();
            panelScroll.jumpTo(0);
            followed = -1;
            pinnedId = null;
        }
        String query = CreativeTabTools.indexQuery();
        boolean queryChanged = !query.equals(appliedQuery);
        if (!sectionsChanged && !queryChanged && ids != null) {
            return;
        }
        if (sectionsChanged || ids == null) {
            ftsSections = sections;
            List<ResourceLocation> newIds = new ArrayList<>(sections.size());
            List<Component> newTitles = new ArrayList<>(sections.size());
            List<ItemStack> newIcons = new ArrayList<>(sections.size());
            for (Section<?> section : sections) {
                newIds.add(section.id());
                newTitles.add(CrtSection.titleOf(section));
                newIcons.add(section.icon());
            }
            allIds = newIds;
            allTitles = newTitles;
            allIcons = newIcons;
        }
        if (queryChanged) {
            panelScroll.jumpTo(0);
            followed = -1;
        }
        appliedQuery = query;
        if (query.isEmpty()) {
            visibleSections = ftsSections;
            ids = allIds;
            titles = allTitles;
            icons = allIcons;
            return;
        }
        List<Section<?>> keptSections = new ArrayList<>();
        List<ResourceLocation> keptIds = new ArrayList<>();
        List<Component> keptTitles = new ArrayList<>();
        List<ItemStack> keptIcons = new ArrayList<>();
        for (int i = 0; i < allIds.size(); i++) {
            if (allTitles.get(i).getString().toLowerCase(Locale.ROOT).contains(query)
                    || ftsSections.get(i).items().getStacks().stream()
                            .anyMatch(stack -> CreativeTabTools.matchesItem(stack, query))) {
                keptSections.add(ftsSections.get(i));
                keptIds.add(allIds.get(i));
                keptTitles.add(allTitles.get(i));
                keptIcons.add(allIcons.get(i));
            }
        }
        visibleSections = keptSections;
        ids = keptIds;
        titles = keptTitles;
        icons = keptIcons;
    }
}
