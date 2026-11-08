package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;

import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

public final class CreativeHint {

    // Timing
    private static final long LIFETIME_MS = 14_000L;
    private static final long FADE_MS = 700L;

    // Layout
    private static final int CLEARANCE = 6;
    private static final int EDGE = 2;

    private static final int LINE_H = 10;

    private static final int BUBBLE_PAD = 5;
    private static final int BUBBLE_ROW_GAP = 1;
    private static final int BUBBLE_TITLE_GAP = 2;
    private static final int BUBBLE_LAST_LINE = 8;
    private static final int BUBBLE_MARKER_W = 10;
    private static final int BUBBLE_CLOSE_W = 7;
    private static final int BUBBLE_CLOSE_GAP = 4;
    private static final int BUBBLE_MAX_W = 186;
    private static final int AUTO_MAX_W = 240;
    // Window frame and tails
    private static final int FRAME_EDGE = 4;
    private static final int WINDOW_W = 195;
    private static final int WINDOW_H = 136;
    private static final int SHEET = 256;
    private static final int TAIL_H = 4;
    private static final int TAIL_HALF = 4;
    private static final int TAIL_INSET = 7;
    private static final int FRAME_BAND = 2;
    private static final int WINDOW_SLACK = 2;
    // Tab and title targets
    private static final int TAB_W = 26;
    private static final int TAB_SHOWN_H = 28;
    private static final int TITLE_BUTTON_Y = 5;
    private static final int TITLE_BUTTON_H = 10;

    // Colors
    private static final int LIGHT_PANEL_LUMA = 128;
    private static final int DARK_TEXT = 0xFF404040;
    private static final int LIGHT_TEXT = 0xFFE0E0E0;
    private static final int HOVER_TEXT = 0xFFFFFFFF;
    private static final float ROW_HOVER_MIX = 0.3f;

    // Animation
    private static final float BUBBLE_Z = 320f;
    private static final long SLIDE_MS = 320L;
    private static final int SLIDE_PX = 10;

    // Dev buttons
    private static final int DEV_X = 4;
    private static final int DEV_Y = 4;
    private static final int DEV_W = 96;
    private static final int DEV_H = 16;
    private static final int DEV_GAP = 2;

    // Types
    public enum Kind { EDIT_TAB, EDIT_SECTIONS, REVIEW_AUTO, REARRANGE }

    // Records
    private record Row(Component label, Kind kind) {}

    private record Rect(int x, int y, int w, int h) {
        boolean inside(int screenW, int screenH) {
            return x >= EDGE && y >= EDGE && x + w <= screenW - EDGE && y + h <= screenH - EDGE;
        }

        boolean overlaps(Rect other) {
            return x < other.x + other.w && x + w > other.x
                    && y < other.y + other.h && y + h > other.y;
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Target(IndexPanelSkin.Rect rect, boolean fromAbove) {}

    private record Tail(int x, int tipY, boolean below) {
        Rect bounds() {
            int top = below ? tipY - TAIL_H : tipY;
            return new Rect(x - TAIL_HALF, top, TAIL_HALF * 2 + 1, TAIL_H + 1);
        }
    }

    private record BubbleRow(List<FormattedCharSequence> lines, int top, int height, ToolGlyph glyph,
            IndexPanelSkin.Rect target) {}

    private record Bubble(Rect rect, List<FormattedCharSequence> title, List<BubbleRow> rows, List<Tail> tails) {
        boolean covers(double px, double py) {
            if (rect.contains(px, py)) {
                return true;
            }
            for (Tail tail : tails) {
                if (tail.bounds().contains(px, py)) {
                    return true;
                }
            }
            return false;
        }
    }

    // State
    private static final List<Row> ROWS = new ArrayList<>();
    private static ResourceLocation tabId;
    private static long shownAt;
    private static ResourceLocation lastTab;
    private static boolean needsLatch;
    private static boolean latchSections;
    private static int hoveredRow = -1;
    private static boolean closeHovered;
    private static Bubble bubble;
    private static boolean autoNotice;
    private static CreativeModeInventoryScreen seenScreen;
    private static boolean forced;
    private static boolean pinned;
    private static boolean swallowRelease;
    private static Rect devColumn;
    private static boolean menu;
    private static IndexPanelSkin.Rect litTarget;

    // Construction
    private CreativeHint() {}

    // Visibility
    private static boolean showing() {
        if (ROWS.isEmpty()) {
            return false;
        }
        if (!pinned && !menu && System.currentTimeMillis() - shownAt >= LIFETIME_MS + FADE_MS) {
            dismiss();
            return false;
        }
        return true;
    }

    // Dismissal
    private static void dismiss() {
        ROWS.clear();
        autoNotice = false;
        forced = false;
        menu = false;
        bubble = null;
        hoveredRow = -1;
        closeHovered = false;
        litTarget = null;
    }

    // Replay
    public static void replay() {
        dismiss();
        needsLatch = false;
        lastTab = null;
        Config.setTabHintSeen(false);
        Config.setSectionHintSeen(false);
    }

    // Fade and slide
    private static float alpha() {
        long elapsed = System.currentTimeMillis() - shownAt;
        float in = Config.ANIM_ENABLED.get() ? Math.min(1f, elapsed * 1.6f / SLIDE_MS) : 1f;
        if (pinned || menu) {
            return in;
        }
        return in * (elapsed <= LIFETIME_MS ? 1f : 1f - (float) (elapsed - LIFETIME_MS) / FADE_MS);
    }

    private static Bubble animate(CreativeModeInventoryScreen screen, Bubble b) {
        if (!Config.ANIM_ENABLED.get()) {
            return b;
        }
        long age = System.currentTimeMillis() - shownAt;
        boolean aboveTarget = !b.tails().isEmpty() && b.tails().get(0).below();
        float slide = Mth.clamp(age / (float) SLIDE_MS, 0f, 1f);
        float eased = 1f - (1f - slide) * (1f - slide) * (1f - slide);
        float dy = (1f - eased) * SLIDE_PX * (aboveTarget ? -1 : 1);
        Rect r = b.rect();
        int oy = Mth.clamp(Math.round(dy), -r.y(), screen.height - r.y() - r.h());
        if (oy == 0) {
            return b;
        }
        List<Tail> tails = new ArrayList<>(b.tails().size());
        for (Tail tail : b.tails()) {
            tails.add(new Tail(tail.x(), tail.tipY() + oy, tail.below()));
        }
        return new Bubble(new Rect(r.x(), r.y() + oy, r.w(), r.h()), b.title(), b.rows(), tails);
    }

    // Triggers
    private static ResourceLocation selectedTabId() {
        var tab = CreativeModeInventoryScreenAccessor.getSelectedTab();
        return tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
    }

    private static boolean tabHasItems() {
        var tab = CreativeModeInventoryScreenAccessor.getSelectedTab();
        return tab != null && !tab.getDisplayItems().isEmpty();
    }

    private static void maybeTriggerAuto(CreativeModeInventoryScreen screen) {
        if (screen == seenScreen) {
            return;
        }
        seenScreen = screen;
        if (showing() || Config.autoNoticeShows() >= Config.AUTO_NOTICE_MAX) {
            return;
        }
        AutoPlan plan = AutoCombines.current();
        if (!plan.withLevel() || !plan.hasFold()) {
            return;
        }
        showAuto();
    }

    private static void showAuto() {
        ROWS.clear();
        ROWS.add(new Row(Component.translatable("creativeretabbed.hint.auto.open"), Kind.REVIEW_AUTO));
        autoNotice = true;
        tabId = null;
        shownAt = System.currentTimeMillis();
        needsLatch = true;
        hoveredRow = -1;
        closeHovered = false;
        bubble = null;
    }

    private static void maybeTrigger() {
        ResourceLocation selected = selectedTabId();
        if (Objects.equals(selected, lastTab)) {
            return;
        }
        lastTab = selected;
        if (selected == null || showing()) {
            return;
        }
        boolean sectioned = SectionIndexPanel.active();
        if (sectioned && !Config.sectionHintSeen()) {
            build(selected, true);
            return;
        }
        if (!sectioned && tabHasItems() && !Config.tabHintSeen()) {
            build(selected, false);
        }
    }

    private static void build(ResourceLocation selected, boolean sectioned) {
        ROWS.clear();
        ROWS.add(new Row(Component.translatable("creativeretabbed.hint.editTab"), Kind.EDIT_TAB));
        if (sectioned) {
            ROWS.add(new Row(Component.translatable("creativeretabbed.hint.editSections"), Kind.EDIT_SECTIONS));
        }
        tabId = selected;
        shownAt = System.currentTimeMillis();
        needsLatch = true;
        latchSections = sectioned;
        hoveredRow = -1;
        closeHovered = false;
        bubble = null;
    }

    private static void latch() {
        if (!needsLatch) {
            return;
        }
        needsLatch = false;
        if (forced) {
            return;
        }
        if (autoNotice) {
            Config.setAutoNoticeShows(Config.autoNoticeShows() + 1);
        } else if (latchSections) {
            Config.setSectionHintSeen(true);
        } else {
            Config.setTabHintSeen(true);
        }
    }

    // Opening
    private static void open(CreativeModeInventoryScreen screen, Row row) {
        Minecraft mc = Minecraft.getInstance();
        if (row.kind() == Kind.REVIEW_AUTO) {
            ModList.get().getModContainerById(ReTabbed.MODID).ifPresent(container -> {
                ScreenSwoosh.reveal();
                mc.setScreen(autoSettings(screen, container));
            });
            return;
        }
        if (row.kind() == Kind.EDIT_SECTIONS || row.kind() == Kind.REARRANGE) {
            ModList.get().getModContainerById(ReTabbed.MODID).ifPresent(container -> {
                ScreenSwoosh.reveal();
                SectionColorsScreen next = new SectionColorsScreen(screen, container);
                if (tabId != null) {
                    next.focusTab(tabId);
                }
                mc.setScreen(next);
            });
            return;
        }
        if (tabId != null) {
            TabEditorScreen.open(screen, tabId);
        }
    }

    private static Screen autoSettings(CreativeModeInventoryScreen screen, ModContainer container) {
        if (Config.classicOrganizerLayout()) {
            ClassicSettingsScreen root = new ClassicSettingsScreen(screen, container);
            for (SettingsCatalog.Category category : SettingsCatalog.build()) {
                if (AutoCombineRows.CATEGORY.equals(category.key())) {
                    return new ClassicSettingsScreen.CategoryScreen(root, category);
                }
            }
            return root;
        }
        return new AllSettingsScreen(screen, container).follow("sameModDetection");
    }

    // Title
    private static Component title() {
        if (menu) {
            return Component.translatable("creativeretabbed.creative.tools.edit");
        }
        if (autoNotice) {
            return Component.translatable("creativeretabbed.hint.auto.title");
        }
        return Component.translatable(ROWS.size() > 1
                ? "creativeretabbed.hint.title.sections"
                : "creativeretabbed.hint.title.tab");
    }

    // Rendering
    public static void render(CreativeModeInventoryScreen screen, GuiGraphics g, int mouseX, int mouseY) {
        if (swallowRelease && GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_RELEASE) {
            swallowRelease = false;
        }
        litTarget = null;
        maybeTriggerAuto(screen);
        maybeTrigger();
        if (!showing()) {
            return;
        }
        bubble = placeBubble(screen);
        if (bubble == null) {
            return;
        }
        bubble = animate(screen, bubble);
        latch();
        renderBubble(g, bubble, mouseX, mouseY);
    }

    // Glyph per row kind
    private static ToolGlyph glyphFor(Kind kind) {
        return switch (kind) {
            case EDIT_TAB -> ToolGlyph.PENCIL;
            case EDIT_SECTIONS -> ToolGlyph.GROUPS;
            case REVIEW_AUTO -> ToolGlyph.RIGHT;
            case REARRANGE -> ToolGlyph.GROUPS;
        };
    }

    private static IndexPanelSkin.Rect buttonFor(CreativeModeInventoryScreen screen, Kind kind) {
        return switch (kind) {
            case EDIT_TAB, EDIT_SECTIONS -> CreativeTabTools.editButton(screen);
            case REVIEW_AUTO, REARRANGE -> null;
        };
    }

    private static int bubbleWidth(Font font, int maxWidth) {
        int w = font.width(title()) + BUBBLE_CLOSE_GAP + BUBBLE_CLOSE_W;
        for (Row row : ROWS) {
            w = Math.max(w, font.width(row.label()) + BUBBLE_MARKER_W);
        }
        return Math.min(maxWidth, w + BUBBLE_PAD * 2);
    }

    private static Bubble placeBubble(CreativeModeInventoryScreen screen) {
        Font font = Minecraft.getInstance().font;
        List<Target> targets = new ArrayList<>();
        List<IndexPanelSkin.Rect> rowTargets = new ArrayList<>(ROWS.size());
        for (Row row : ROWS) {
            IndexPanelSkin.Rect button = buttonFor(screen, row.kind());
            rowTargets.add(button);
            if (button != null) {
                targets.add(new Target(button, true));
            }
        }
        if (autoNotice) {
            targets.addAll(hostTargets(screen));
        }
        boolean drawTails = !targets.isEmpty();
        if (!drawTails) {
            targets.add(new Target(new IndexPanelSkin.Rect(screen.getGuiLeft() + screen.getXSize() / 2,
                    screen.getGuiTop() + TITLE_BUTTON_Y, 0, TITLE_BUTTON_H), true));
        }

        List<Integer> tailXs = new ArrayList<>();
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (Target target : targets) {
            int cx = target.rect().x() + target.rect().w() / 2;
            if (!tailXs.contains(cx)) {
                tailXs.add(cx);
            }
            top = Math.min(top, target.rect().y());
            bottom = Math.max(bottom, target.rect().y() + target.rect().h());
        }
        Collections.sort(tailXs);
        int minX = tailXs.get(0);
        int maxX = tailXs.get(tailXs.size() - 1);

        // Width and wrapped text
        int width = bubbleWidth(font, autoNotice ? AUTO_MAX_W : BUBBLE_MAX_W);
        width = Math.max(width, maxX - minX + TAIL_INSET * 2 + 1);
        width = Math.min(width, screen.width - EDGE * 2);

        List<FormattedCharSequence> title = font.split(title(),
                width - BUBBLE_PAD * 2 - BUBBLE_CLOSE_GAP - BUBBLE_CLOSE_W);
        int cursor = BUBBLE_PAD + title.size() * LINE_H + BUBBLE_TITLE_GAP;
        List<BubbleRow> rows = new ArrayList<>(ROWS.size());
        for (int i = 0; i < ROWS.size(); i++) {
            Row row = ROWS.get(i);
            List<FormattedCharSequence> lines = font.split(row.label(), width - BUBBLE_PAD * 2 - BUBBLE_MARKER_W);
            int h = lines.size() * LINE_H;
            rows.add(new BubbleRow(lines, cursor, h, glyphFor(row.kind()), rowTargets.get(i)));
            cursor += h + BUBBLE_ROW_GAP;
        }
        int height = cursor - BUBBLE_ROW_GAP - (LINE_H - BUBBLE_LAST_LINE) + BUBBLE_PAD;

        // Place above or below the targets
        int x = bubbleX(screen, width, minX, maxX);
        boolean preferAbove = targets.get(0).fromAbove();
        for (int attempt = 0; attempt < 2; attempt++) {
            boolean above = (attempt == 0) == preferAbove;
            int tipY = above ? top - 1 : bottom;
            int y = above ? tipY - TAIL_H - height + 1 : tipY + TAIL_H;
            Rect rect = new Rect(x, y, width, height);
            if (!rect.inside(screen.width, screen.height) || (devColumn != null && !menu && rect.overlaps(devColumn))) {
                continue;
            }
            List<Tail> tails = new ArrayList<>();
            if (drawTails) {
                for (int tx : tailXs) {
                    tails.add(new Tail(tx, tipY, above));
                }
            }
            return new Bubble(rect, title, rows, tails);
        }
        return null;
    }

    // Horizontal placement
    private static int bubbleX(CreativeModeInventoryScreen screen, int width, int minX, int maxX) {
        int left = screen.getGuiLeft() - WINDOW_SLACK;
        int right = screen.getGuiLeft() + screen.getXSize() + WINDOW_SLACK - width;
        int x = (minX + maxX) / 2 - width / 2;
        if (right >= left) {
            x = Math.max(left, Math.min(right, x));
        } else {
            x = screen.getGuiLeft() + (screen.getXSize() - width) / 2;
        }
        x = Math.max(EDGE, Math.min(screen.width - EDGE - width, x));
        x = Math.min(x, minX - TAIL_INSET);
        return Math.max(x, maxX + TAIL_INSET + 1 - width);
    }

    // Host tab targets
    private static List<Target> hostTargets(CreativeModeInventoryScreen screen) {
        // Tabs that host folds
        AutoPlan plan = AutoCombines.current();
        Set<CreativeModeTab> hosts = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AutoPlan.Hub hub : plan.hubs()) {
            if (plan.foldMembers(hub.tabId()).isEmpty()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(hub.tabId());
            CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
            if (tab != null) {
                hosts.add(tab);
            }
        }
        CreativeTabsScreenPage page = screen.getCurrentPage();
        if (hosts.isEmpty() || page == null) {
            return List.of();
        }
        CreativeModeInventoryScreenAccessor accessor = (CreativeModeInventoryScreenAccessor) screen;
        // Top or bottom tab targets
        List<Target> top = new ArrayList<>();
        List<Target> bottom = new ArrayList<>();
        for (CreativeModeTab tab : page.getVisibleTabs()) {
            if (!hosts.contains(tab)) {
                continue;
            }
            int x = screen.getGuiLeft() + accessor.invokeGetTabX(tab);
            if (page.isTop(tab)) {
                top.add(new Target(new IndexPanelSkin.Rect(x, screen.getGuiTop() - TAB_SHOWN_H, TAB_W, TAB_SHOWN_H),
                        true));
            } else {
                bottom.add(new Target(new IndexPanelSkin.Rect(x, screen.getGuiTop() + screen.getYSize(), TAB_W,
                        TAB_SHOWN_H), false));
            }
        }
        if (!top.isEmpty()) {
            return top;
        }
        if (!bottom.isEmpty()) {
            return bottom;
        }
        // Nearest page with a host tab
        List<CreativeTabsScreenPage> pages = CreativePageButton.pages(screen);
        int current = pages.indexOf(page);
        for (int step = 1; step < pages.size(); step++) {
            for (int index : new int[] {current + step, current - step}) {
                if (index < 0 || index >= pages.size()) {
                    continue;
                }
                for (CreativeModeTab tab : pages.get(index).getVisibleTabs()) {
                    if (hosts.contains(tab)) {
                        return List.of(new Target(CreativePageButton.arrowRect(screen, index > current), true));
                    }
                }
            }
        }
        return List.of();
    }

    // Drawing
    private static int luma(int argb) {
        return (((argb >> 16) & 0xFF) * 299 + ((argb >> 8) & 0xFF) * 587 + (argb & 0xFF) * 114) / 1000;
    }

    private static void windowFrame(GuiGraphics g, int x, int y, int w, int h) {
        int right = WINDOW_W - FRAME_EDGE;
        int bottom = WINDOW_H - FRAME_EDGE;
        int spanU = right - FRAME_EDGE;
        int spanV = bottom - FRAME_EDGE;
        g.blit(MenuPixels.TAB_ITEMS, x, y, 0, 0, FRAME_EDGE, FRAME_EDGE, SHEET, SHEET);
        g.blit(MenuPixels.TAB_ITEMS, x + w - FRAME_EDGE, y, right, 0, FRAME_EDGE, FRAME_EDGE, SHEET, SHEET);
        g.blit(MenuPixels.TAB_ITEMS, x, y + h - FRAME_EDGE, 0, bottom, FRAME_EDGE, FRAME_EDGE, SHEET, SHEET);
        g.blit(MenuPixels.TAB_ITEMS, x + w - FRAME_EDGE, y + h - FRAME_EDGE, right, bottom, FRAME_EDGE, FRAME_EDGE,
                SHEET, SHEET);
        for (int dx = FRAME_EDGE; dx < w - FRAME_EDGE; dx += spanU) {
            int len = Math.min(spanU, w - FRAME_EDGE - dx);
            g.blit(MenuPixels.TAB_ITEMS, x + dx, y, FRAME_EDGE, 0, len, FRAME_EDGE, SHEET, SHEET);
            g.blit(MenuPixels.TAB_ITEMS, x + dx, y + h - FRAME_EDGE, FRAME_EDGE, bottom, len, FRAME_EDGE, SHEET, SHEET);
        }
        for (int dy = FRAME_EDGE; dy < h - FRAME_EDGE; dy += spanV) {
            int len = Math.min(spanV, h - FRAME_EDGE - dy);
            g.blit(MenuPixels.TAB_ITEMS, x, y + dy, 0, FRAME_EDGE, FRAME_EDGE, len, SHEET, SHEET);
            g.blit(MenuPixels.TAB_ITEMS, x + w - FRAME_EDGE, y + dy, right, FRAME_EDGE, FRAME_EDGE, len, SHEET, SHEET);
        }
    }

    private static void renderBubble(GuiGraphics g, Bubble b, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        MenuPixels.Frame frame = MenuPixels.frame();
        float a = alpha();
        Rect r = b.rect();
        int x = r.x();
        int y = r.y();
        int w = r.w();
        int text = luma(frame.panel()) >= LIGHT_PANEL_LUMA ? DARK_TEXT : LIGHT_TEXT;

        g.pose().pushPose();
        g.pose().translate(0f, 0f, BUBBLE_Z);
        RenderSystem.enableBlend();
        g.fill(x + FRAME_EDGE, y + FRAME_EDGE, x + w - FRAME_EDGE, y + r.h() - FRAME_EDGE,
                MenuSkin.fade(frame.panel(), a));
        g.setColor(1f, 1f, 1f, a);
        windowFrame(g, x, y, w, r.h());
        g.setColor(1f, 1f, 1f, 1f);
        for (Tail tail : b.tails()) {
            if (tail.below()) {
                drawTail(g, tail, y + r.h() - 1, 1, frame.dark(), frame, a);
            } else {
                drawTail(g, tail, y, -1, frame.light(), frame, a);
            }
        }

        // Title lines
        int titleY = y + BUBBLE_PAD;
        for (FormattedCharSequence line : b.title()) {
            g.drawString(font, line, x + BUBBLE_PAD, titleY, MenuSkin.fade(text, a), false);
            titleY += LINE_H;
        }

        // Close button
        int closeX = x + w - BUBBLE_PAD - BUBBLE_CLOSE_W;
        int closeY = y + BUBBLE_PAD;
        closeHovered = mouseX >= closeX - 2 && mouseX < closeX + BUBBLE_CLOSE_W + 2
                && mouseY >= closeY - 2 && mouseY < closeY + BUBBLE_LAST_LINE + 2;
        ToolGlyph.CROSS.drawCentered(g, closeX, closeY, BUBBLE_CLOSE_W, BUBBLE_LAST_LINE - 1,
                MenuSkin.fade(closeHovered ? HOVER_TEXT : text, a), false);

        // Rows with hover
        hoveredRow = -1;
        for (int i = 0; i < b.rows().size(); i++) {
            BubbleRow row = b.rows().get(i);
            int rowTop = y + row.top();
            boolean hovered = !closeHovered && mouseX >= x + 2 && mouseX < x + w - 2
                    && mouseY >= rowTop - 1 && mouseY < rowTop + row.height();
            int color = text;
            if (hovered) {
                hoveredRow = i;
                color = HOVER_TEXT;
                g.fill(x + FRAME_EDGE - 1, rowTop - 1, x + w - FRAME_EDGE + 1, rowTop + row.height() - 1,
                        MenuSkin.fade(MenuSkin.mixColor(frame.panel(), frame.dark(), ROW_HOVER_MIX), a));
                litTarget = row.target();
            }
            row.glyph().drawCentered(g, x + BUBBLE_PAD, rowTop, BUBBLE_MARKER_W - 3, BUBBLE_LAST_LINE - 1,
                    MenuSkin.fade(color, a), false);
            int lineY = rowTop;
            for (FormattedCharSequence line : row.lines()) {
                g.drawString(font, line, x + BUBBLE_PAD + BUBBLE_MARKER_W, lineY, MenuSkin.fade(color, a), false);
                lineY += LINE_H;
            }
        }
        g.pose().popPose();
    }

    // Tail helpers
    private static void dot(GuiGraphics g, int x, int y, int color, float a) {
        g.fill(x, y, x + 1, y + 1, MenuSkin.fade(color, a));
    }

    private static void drawTail(GuiGraphics g, Tail tail, int edgeY, int dir, int shade,
            MenuPixels.Frame frame, float a) {
        int tx = tail.x();
        for (int c = -TAIL_HALF; c <= TAIL_HALF; c++) {
            int outlineK = TAIL_HALF - Math.abs(c);
            for (int k = -FRAME_BAND; k <= outlineK; k++) {
                int color = k == outlineK ? frame.outline() : k >= outlineK - FRAME_BAND ? shade : frame.panel();
                dot(g, tx + c, edgeY + k * dir, color, a);
            }
        }
    }

    // Highlight and input
    static boolean lights(IndexPanelSkin.Rect target) {
        return litTarget != null && litTarget.equals(target);
    }

    public static boolean covers(double mouseX, double mouseY) {
        Bubble b = bubble;
        return b != null && !ROWS.isEmpty() && b.covers(mouseX, mouseY);
    }

    public static boolean mouseReleased(int button) {
        if (button != 0 || !swallowRelease) {
            return false;
        }
        swallowRelease = false;
        return true;
    }

    public static boolean mouseClicked(CreativeModeInventoryScreen screen, double mouseX, double mouseY, int button) {
        if (!showing()) {
            return false;
        }
        if (menu && (bubble == null || !bubble.covers(mouseX, mouseY))) {
            dismiss();
            IndexPanelSkin.Rect edit = CreativeTabTools.editButton(screen);
            return edit != null && mouseX >= edit.x() && mouseX < edit.x() + edit.w()
                    && mouseY >= edit.y() && mouseY < edit.y() + edit.h();
        }
        if (bubble != null) {
            return bubbleClicked(screen, mouseX, mouseY, button);
        }
        return false;
    }

    public static boolean keyPressed(int keyCode) {
        if (keyCode != GLFW.GLFW_KEY_ESCAPE || !menu || !showing()) {
            return false;
        }
        dismiss();
        return true;
    }

    // Chooser menu
    static void toggleChooser() {
        if (menu && showing()) {
            dismiss();
            return;
        }
        ResourceLocation selected = selectedTabId();
        if (selected == null) {
            return;
        }
        dismiss();
        ROWS.add(new Row(Component.translatable("creativeretabbed.hint.chooser.contents"), Kind.EDIT_TAB));
        ROWS.add(new Row(Component.translatable("creativeretabbed.hint.chooser.banners"), Kind.REARRANGE));
        tabId = selected;
        lastTab = selected;
        menu = true;
        needsLatch = false;
        shownAt = System.currentTimeMillis();
        if (!Config.tabHintSeen()) {
            Config.setTabHintSeen(true);
        }
    }

    static void closeChooser() {
        if (menu) {
            dismiss();
        }
    }

    // Bubble clicks
    private static boolean bubbleClicked(CreativeModeInventoryScreen screen, double mouseX, double mouseY,
            int button) {
        if (!bubble.covers(mouseX, mouseY)) {
            return false;
        }
        if (button == 0) {
            swallowRelease = true;
        }
        if (button != 0) {
            return true;
        }
        if (closeHovered) {
            Feedback.click();
            if (autoNotice && !forced) {
                Config.setAutoNoticeShows(Config.AUTO_NOTICE_MAX);
            }
            dismiss();
            return true;
        }
        if (hoveredRow >= 0 && hoveredRow < ROWS.size()) {
            Row row = ROWS.get(hoveredRow);
            Feedback.click();
            if (row.kind() == Kind.REVIEW_AUTO && !forced) {
                Config.setAutoNoticeShows(Config.AUTO_NOTICE_MAX);
            }
            dismiss();
            open(screen, row);
        }
        return true;
    }

    // Dev buttons
    public static void installDevButtons(ScreenEvent.Init.Post event, CreativeModeInventoryScreen screen) {
        devColumn = null;
        if (!DevMode.showsTools()) {
            return;
        }
        Tooltip showTip = Tooltip.create(Component.translatable("creativeretabbed.devmode.hints.show.tooltip"));
        int y = DEV_Y;
        event.addListener(devButton("creativeretabbed.devmode.hints.tab", y, showTip, b -> forceShow(Kind.EDIT_TAB)));
        y += DEV_H + DEV_GAP;
        event.addListener(devButton("creativeretabbed.devmode.hints.sections", y, showTip,
                b -> forceShow(Kind.EDIT_SECTIONS)));
        y += DEV_H + DEV_GAP;
        event.addListener(devButton("creativeretabbed.devmode.hints.auto", y, showTip,
                b -> forceShow(Kind.REVIEW_AUTO)));
        y += DEV_H + DEV_GAP;
        GlassButton pin = GlassButton.of(pinLabel(), b -> {
                    pinned = !pinned;
                    shownAt = System.currentTimeMillis();
                    b.setMessage(pinLabel());
                })
                .bounds(DEV_X, y, DEV_W, DEV_H)
                .tooltip(Tooltip.create(Component.translatable("creativeretabbed.devmode.hints.pin.tooltip")))
                .build();
        event.addListener(pin);
        y += DEV_H;
        devColumn = new Rect(0, 0, DEV_X + DEV_W + CLEARANCE, y + CLEARANCE);
    }

    private static GlassButton devButton(String key, int y, Tooltip tooltip, Button.OnPress onPress) {
        return GlassButton.of(Component.translatable(key), onPress)
                .bounds(DEV_X, y, DEV_W, DEV_H)
                .tooltip(tooltip)
                .build();
    }

    private static Component pinLabel() {
        return CommonComponents.optionNameValue(Component.translatable("creativeretabbed.devmode.hints.pin"),
                CommonComponents.optionStatus(pinned));
    }

    private static void forceShow(Kind kind) {
        dismiss();
        if (kind == Kind.REVIEW_AUTO) {
            showAuto();
        } else {
            ResourceLocation selected = selectedTabId();
            build(selected, kind == Kind.EDIT_SECTIONS);
        }
        forced = true;
    }
}
