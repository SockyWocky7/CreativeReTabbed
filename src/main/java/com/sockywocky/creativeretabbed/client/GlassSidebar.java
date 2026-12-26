package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.mojang.math.Axis;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModContainer;

final class GlassSidebar {

    // Layout constants
    static final int ROW_H = 14;
    private static final int TITLE_LINE_H = 10;
    private static final int MAX_TITLE_LINES = 2;
    static final int MIN_W = 128;
    static final int MAX_W = 196;

    // Tidy layout constants
    static final int TIDY_PAD = 12;
    static final int TIDY_HEADER_H = 34;
    private static final int TIDY_TITLE_Y = 13;

    // Drawing constants
    private static final int ICON = 14;
    private static final long BOB_MS = 1400L;
    private static final int CUE_NOTCH = 8;
    private static final int UPDATE_GREEN = 0xFF6ADE6A;
    private static final int UPDATE_GREEN_HOVER = 0xFFB4FFB4;
    private static final String LOADER = "Neo";
    private static final int LOADER_ORANGE = 0xFFE27B30;
    private static final int DANGER = GlassSkin.DANGER;
    private static final int DANGER_LIT = GlassSkin.DANGER_LIT;

    // Row icon sizes
    private static final int GLYPH = 9;
    private static final int GLYPH_GAP = 12;

    // Row types
    enum Tone { NORMAL, DANGER, UPDATE }

    enum Glyph { NONE, HEART, BUG }

    static final class Row {
        private final Component label;
        private final Runnable action;
        private final boolean divider;
        private boolean external;
        private boolean heading;
        private boolean bannerNotices;
        private Tone tone = Tone.NORMAL;
        private Glyph glyph = Glyph.NONE;
        private Supplier<Component> trailing;
        private BooleanSupplier active;
        private BooleanSupplier enabled;
        private BooleanSupplier shown;
        private Component tooltip;
        private Component disabledTooltip;
        private Row second;

        // Row factories
        private Row(Component label, Runnable action, boolean divider) {
            this.label = label;
            this.action = action;
            this.divider = divider;
        }

        static Row gap() {
            return new Row(Component.empty(), null, true);
        }

        static Row of(Component label, Runnable action) {
            return new Row(label, action, false);
        }

        static Row update(Runnable action) {
            Row row = of(Component.translatable("creativeretabbed.settings.update"), action).tone(Tone.UPDATE);
            row.shown = UpdateCheck::available;
            return row;
        }

        static Row heading(Component label) {
            Row row = new Row(label, null, false);
            row.heading = true;
            return row;
        }

        // Row setters
        Row beside(Row other) {
            second = other;
            return this;
        }

        Row active(BooleanSupplier supplier) {
            this.active = supplier;
            return this;
        }

        Row bannerNotices() {
            bannerNotices = true;
            return trailing(BannerNotices::sidebar);
        }

        Row trailing(Supplier<Component> supplier) {
            this.trailing = supplier;
            return this;
        }

        Row glyph(Glyph value) {
            this.glyph = value;
            return this;
        }

        Row tone(Tone value) {
            this.tone = value;
            return this;
        }

        Row external() {
            this.external = true;
            return this;
        }

        Row tooltip(Component value) {
            this.tooltip = value;
            return this;
        }

        Row enabled(BooleanSupplier supplier, Component whyNot) {
            this.enabled = supplier;
            this.disabledTooltip = whyNot;
            return this;
        }

        // Row state
        private boolean visible() {
            return shown == null || shown.getAsBoolean();
        }

        private boolean usable() {
            return enabled == null || enabled.getAsBoolean();
        }

        private boolean lit() {
            return active != null && active.getAsBoolean();
        }
    }

    // Rows and scrolling
    private final List<Row> rows = new ArrayList<>();
    private final List<Row> jumpRows = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar();
    private final Scrollbar jumpBar = new Scrollbar();
    private final ModContainer container;
    private final Runnable onDone;

    // Callbacks and title state
    private Runnable onFolder;
    private Component folderTooltip;
    private Component title = Component.empty();
    private Component baseTitle = Component.empty();
    private String themeKey;
    private int themeVersion = -1;
    private boolean shine;
    private SidebarFit fit = SidebarFit.of(0, 0, 0, 0, 0);
    private List<FormattedCharSequence> titleLines = List.of();
    private int titleTextW;
    private int baseHeaderH = TIDY_HEADER_H;
    private FormerName formerName;

    // Bounds and layout values
    private int x;
    private int y;
    private int width;
    private int height;
    private int listTop;
    private int listBottom;
    private int jumpTop;
    private int jumpBottom;
    private int versionTop;
    private int doneY;
    private Component hoverTip;

    // Construction
    GlassSidebar(ModContainer container, Runnable onDone) {
        this.container = container;
        this.onDone = onDone;
    }

    // Sizing
    static int widthFor(int screenWidth) {
        int value = Mth.clamp(screenWidth / 4, MIN_W, MAX_W);
        if (value > screenWidth - 200) {
            value = Math.max(96, screenWidth - 200);
        }
        return value;
    }

    // Title and theme
    GlassSidebar title(Component value) {
        this.baseTitle = value;
        this.title = value;
        this.titleLines = List.of();
        this.themeVersion = -1;
        return this;
    }

    GlassSidebar theme(String key) {
        this.themeKey = key;
        this.themeVersion = -1;
        TitleThemes.reloadLocal();
        return this;
    }

    private void refreshTheme() {
        if (themeKey == null || themeVersion == TitleThemes.version()) {
            return;
        }
        themeVersion = TitleThemes.version();
        title = TitleThemes.apply(themeKey, baseTitle);
        titleLines = List.of();
    }

    GlassSidebar shine(boolean value) {
        this.shine = value;
        return this;
    }

    private int heightOf(Row row) {
        return !row.visible() ? 0 : row.divider ? fit.sepH() : fit.rowH();
    }

    private int titleTop() {
        return y + TIDY_TITLE_Y;
    }

    GlassSidebar formerName() {
        this.formerName = new FormerName();
        return this;
    }

    // Title measuring
    private int titleRoom() {
        return innerWidth() - (onFolder != null ? ICON + 4 : 0);
    }

    private int headerH() {
        return baseHeaderH + (formerName != null ? formerName.extraHeight() : 0);
    }

    private void measureTitle(Font font) {
        int room = titleRoom();
        if (room <= 0) {
            titleLines = List.of();
            baseHeaderH = TIDY_HEADER_H;
            return;
        }
        List<FormattedCharSequence> wrapped = font.split(title, room);
        titleLines = wrapped.size() > MAX_TITLE_LINES ? wrapped.subList(0, MAX_TITLE_LINES) : wrapped;
        titleTextW = 0;
        for (FormattedCharSequence line : titleLines) {
            titleTextW = Math.max(titleTextW, font.width(line));
        }
        baseHeaderH = TIDY_HEADER_H + Math.max(0, titleLines.size() - 1) * TITLE_LINE_H;
    }

    // Callback setters
    GlassSidebar onFolder(Runnable value, Component tooltip) {
        this.onFolder = value;
        this.folderTooltip = tooltip;
        return this;
    }

    // Row access
    List<Row> rows() {
        return rows;
    }

    List<Row> jumpRows() {
        return jumpRows;
    }

    // Positioning
    void setBounds(int x, int y, int width, int height) {
        if (this.width != width) {
            this.titleLines = List.of();
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        layout();
    }

    void layout() {
        doneY = y + height - TIDY_PAD - MenuLayout.ROW_H;
        jumpTop = y + headerH() + 5;

        int gaps = 0;
        int mainRows = 0;
        for (Row row : rows) {
            if (row.divider) {
                gaps++;
            } else if (row.visible()) {
                mainRows++;
            }
        }
        int extra = headerH() - baseHeaderH;
        fit = SidebarFit.of(doneY - 5 - jumpTop + extra, extra, jumpRows.size(), mainRows, gaps);

        versionTop = doneY - SidebarFit.versionHeight(fit.version());
        jumpBottom = jumpTop + fit.jumpH();
        listTop = jumpBottom + fit.dividerH();
        listBottom = listTop + fit.mainH();
        jumpBar.bounds(x + width, jumpTop, fit.jumpH());
        jumpBar.content(contentHeight(jumpRows));
        bar.bounds(x + width, listTop, fit.mainH());
        bar.content(contentHeight(rows));
    }

    private int contentHeight(List<Row> list) {
        int total = 0;
        for (Row row : list) {
            total += heightOf(row);
        }
        return total;
    }

    // Inner geometry
    int innerX() {
        return x + TIDY_PAD;
    }

    int innerWidth() {
        return width - TIDY_PAD * 2;
    }

    int listTop() {
        return listTop;
    }

    int listBottom() {
        return listBottom;
    }

    Component hoverTip() {
        return hoverTip;
    }

    // Rendering
    void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        ScreenSwoosh.inPanel(g, x, y, width, height, () -> renderContents(g, font, mouseX, mouseY));
    }

    private void renderContents(GuiGraphics g, Font font, int mouseX, int mouseY) {
        hoverTip = null;
        GlassSkin.panel(g, x, y, width, height);

        // Header title and former name
        int textLeft = innerX();
        refreshTheme();
        if (titleLines.isEmpty()) {
            measureTitle(font);
            layout();
        }
        if (formerName != null) {
            int before = formerName.extraHeight();
            formerName.update(!titleLines.isEmpty()
                    && inside(mouseX, mouseY, x, y, TIDY_PAD + titleRoom(), headerH()));
            if (formerName.extraHeight() != before) {
                layout();
            }
        }
        if (shine) {
            TitleShine.draw(g, font, titleLines, textLeft, titleTop(), TITLE_LINE_H,
                    GlassSkin.titleTextColor(), GlassSkin.shadow());
        } else {
            int titleY = titleTop();
            for (FormattedCharSequence line : titleLines) {
                g.drawString(font, line, textLeft, titleY, GlassSkin.titleTextColor(), GlassSkin.shadow());
                titleY += TITLE_LINE_H;
            }
        }
        if (formerName != null) {
            formerName.draw(g, font, textLeft, titleTop() + titleLines.size() * TITLE_LINE_H,
                    textLeft + titleRoom(), false, GlassSkin.shadow());
        }

        // Folder button
        if (onFolder != null) {
            int folderX = x + width - TIDY_PAD - ICON;
            int folderY = y + 10;
            boolean hovered = inside(mouseX, mouseY, folderX, folderY, ICON, ICON);
            GlassSkin.widgetBox(g, folderX, folderY, ICON, ICON, hovered);
            folderIcon(g, folderX + 3, folderY + 4,
                    GlassSkin.titleTextColor());
            if (hovered && folderTooltip != null) {
                hoverTip = folderTooltip;
            }
        }

        int ruleY = y + headerH();
        ScreenSwoosh.still(g, () -> g.fill(x + 1, ruleY, x + width - 1, ruleY + 1, GlassSkin.ruleColor()));

        // Jump rows
        if (jumpBottom > jumpTop) {
            g.enableScissor(x + 1, jumpTop, x + width - 1, jumpBottom);
            int jumpY = jumpTop - jumpBar.offset();
            for (Row row : jumpRows) {
                int rowH = heightOf(row);
                boolean hovered = mouseY >= jumpY && mouseY < jumpY + rowH
                        && mouseY >= jumpTop && mouseY < jumpBottom
                        && mouseX >= x && mouseX < x + width;
                renderRow(g, font, row, textLeft, x + width - TIDY_PAD, jumpY, rowH, hovered);
                jumpY += rowH;
            }
            g.disableScissor();
            jumpBar.fades(g, x + 1, width - 2);
            int dividerY = jumpBottom + fit.dividerH() / 2;
            int right = x + width - TIDY_PAD;
            int middle = x + width / 2;
            int notch = fit.jumpCut() ? CUE_NOTCH : 0;
            g.fill(textLeft, dividerY, middle - notch, dividerY + 1, GlassSkin.borderColor());
            g.fill(middle + notch, dividerY, right, dividerY + 1, GlassSkin.borderColor());
            if (fit.jumpCut()) {
                cue(g, jumpBar, middle, dividerY, mouseX, mouseY);
            }
        }

        // Main rows
        g.enableScissor(x + 1, listTop, x + width - 1, listBottom);
        int rowY = listTop - bar.offset();
        for (Row row : rows) {
            int rowH = heightOf(row);
            if (rowH == 0) {
                continue;
            }
            if (row.divider) {
                int lineY = rowY + rowH / 2;
                g.fill(textLeft, lineY, x + width - TIDY_PAD, lineY + 1, GlassSkin.borderColor());
                rowY += rowH;
                continue;
            }
            boolean hovered = mouseY >= rowY && mouseY < rowY + rowH
                    && mouseY >= listTop && mouseY < listBottom
                    && mouseX >= x && mouseX < x + width;
            int right = x + width - TIDY_PAD;
            if (row.second == null) {
                renderRow(g, font, row, textLeft, right, rowY, rowH, hovered);
            } else {
                int mid = textLeft + innerWidth() / 2;
                renderRow(g, font, row, textLeft, mid - 4, rowY, rowH, hovered && mouseX < mid);
                renderRow(g, font, row.second, mid + 4, right, rowY, rowH, hovered && mouseX >= mid);
            }
            rowY += rowH;
        }
        g.disableScissor();

        if (fit.mainCut()) {
            bar.fades(g, x + 1, width - 2);
            cue(g, bar, x + width / 2, listBottom + SidebarFit.CUE_H / 2, mouseX, mouseY);
        }
        renderVersion(g, font, textLeft);
        renderDone(g, font, mouseX, mouseY, textLeft);
    }

    // Row geometry
    int[] rowBounds(Row target) {
        int rowY = listTop - bar.offset();
        for (Row row : rows) {
            int rowH = heightOf(row);
            if (row == target) {
                return rowY >= listTop && rowY + rowH <= listBottom ? new int[] {x, rowY, width, rowH} : null;
            }
            rowY += rowH;
        }
        return null;
    }

    // Row drawing
    private void renderRow(GuiGraphics g, Font font, Row row, int textLeft, int right, int rowY, int rowH,
            boolean hovered) {
        boolean lit = row.lit();
        boolean usable = row.usable();
        boolean danger = row.tone == Tone.DANGER && usable;
        boolean update = row.tone == Tone.UPDATE;
        if (row.heading) {
            hovered = false;
        }
        if (!usable) {
            if (hovered && row.disabledTooltip != null) {
                hoverTip = row.disabledTooltip;
            }
            hovered = false;
        }

        if (danger && hovered) {
            g.fill(x + 1, rowY, x + width - 1, rowY + rowH, MenuSkin.fade(DANGER, 0.3f));
        } else if (update) {
            g.fill(x + 1, rowY, x + width - 1, rowY + rowH,
                    MenuSkin.fade(UPDATE_GREEN, hovered ? 0.3f : 0.16f));
        } else if (lit && usable) {
            GlassSkin.markedRow(g, x + 1, rowY, width - 2, rowH, GlassSkin.accent(), 1f);
        }

        // Text color
        int color;
        if (row.heading) {
            color = 0xFF808080;
        } else if (!usable) {
            color = 0xFF5E5E5E;
        } else if (danger) {
            color = hovered ? DANGER_LIT : 0xFFB0B0B0;
        } else if (update) {
            color = hovered ? UPDATE_GREEN_HOVER : UPDATE_GREEN;
        } else if (lit) {
            color = GlassSkin.accent();
        } else if (hovered) {
            color = GlassSkin.titleTextColor();
        } else {
            color = 0xFFB0B0B0;
        }

        if (hovered && row.tooltip != null) {
            hoverTip = row.tooltip;
        }
        if (hovered && update) {
            hoverTip = Component.translatable("creativeretabbed.popup.update.tooltip", UpdateCheck.latestVersion());
        }

        int textY = rowY + (rowH - 7) / 2;
        int textX = textLeft;
        if (row.glyph != Glyph.NONE) {
            drawGlyph(g, row.glyph, textX, rowY + (rowH - GLYPH) / 2);
            textX += GLYPH_GAP;
        }

        int room = right - textX - (row.external ? 9 : 0);
        Component tail = row.trailing != null ? row.trailing.get() : null;
        int tailWidth = 0;
        if (tail != null) {
            tailWidth = row.bannerNotices ? font.width(tail)
                    : Math.min(font.width(tail), Math.max(0, room - 20));
            room -= tailWidth + 6;
        }
        String label = font.plainSubstrByWidth(row.label.getString(), Math.max(0, room));
        g.drawString(font, label, textX, textY, color, GlassSkin.shadow());
        if (row.external) {
            linkArrow(g, textX + font.width(label) + 3, textY, color);
        }
        if (tail != null && tailWidth > 0) {
            if (row.bannerNotices) {
                BannerNotices.draw(g, font, right - tailWidth, textY);
                return;
            }
            String tailText = font.plainSubstrByWidth(tail.getString(), tailWidth);
            g.drawString(font, tailText, right - font.width(tailText), textY,
                    lit ? GlassSkin.accent() : GlassSkin.bodyTextColor(), GlassSkin.shadow());
        }
    }

    private void cue(GuiGraphics g, Scrollbar list, int centerX, int centerY, int mouseX, int mouseY) {
        boolean more = moreBelow(list);
        ToolGlyph glyph = ToolGlyph.DROPDOWN;
        int color = overCue(mouseX, mouseY, centerX, centerY) ? GlassSkin.accentBright() : GlassSkin.accent();
        int bob = more && Config.ANIM_ENABLED.get() && System.currentTimeMillis() % BOB_MS < BOB_MS / 2 ? 1 : 0;
        int left = centerX - glyph.width() / 2;
        int top = centerY - glyph.height() / 2 + bob;
        if (more) {
            glyph.draw(g, left, top, color, false);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(left + glyph.width(), top + glyph.height(), 0f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(180f));
        glyph.draw(g, 0, 0, color, false);
        g.pose().popPose();
    }

    private static boolean moreBelow(Scrollbar list) {
        return list.target() < list.max() - 0.5d;
    }

    private static boolean overCue(double mouseX, double mouseY, int centerX, int centerY) {
        return inside(mouseX, mouseY, centerX - CUE_NOTCH, centerY - SidebarFit.CUE_H / 2, CUE_NOTCH * 2,
                SidebarFit.CUE_H);
    }

    private boolean clickCue(Scrollbar list, boolean cut, int pageH, double mouseX, double mouseY, int centerX,
            int centerY) {
        if (!cut || !overCue(mouseX, mouseY, centerX, centerY)) {
            return false;
        }
        Feedback.click();
        list.setTarget(moreBelow(list) ? list.target() + Math.max(fit.rowH(), pageH - fit.rowH()) : 0);
        return true;
    }

    // Footer
    private void renderVersion(GuiGraphics g, Font font, int textLeft) {
        if (!fit.version()) {
            return;
        }
        String line = font.plainSubstrByWidth("v" + container.getModInfo().getVersion() + "  MC "
                + SharedConstants.getCurrentVersion().getName(), innerWidth());
        g.drawString(font, line, textLeft, versionTop, 0xFF808080, GlassSkin.shadow());
        int loaderX = font.width(line + "  ");
        if (loaderX + font.width(LOADER) <= innerWidth()) {
            g.drawString(font, LOADER, textLeft + loaderX, versionTop, LOADER_ORANGE, GlassSkin.shadow());
        }
    }

    private void renderDone(GuiGraphics g, Font font, int mouseX, int mouseY, int textLeft) {
        int room = innerWidth();
        boolean hovered = inside(mouseX, mouseY, textLeft, doneY, room, MenuLayout.ROW_H);
        GlassSkin.accentBox(g, textLeft, doneY, room, MenuLayout.ROW_H, hovered, 1f);
        int textWidth = font.width(CommonComponents.GUI_DONE);
        g.drawString(font, CommonComponents.GUI_DONE, textLeft + (room - textWidth) / 2,
                doneY + (MenuLayout.ROW_H - 8) / 2,
                hovered ? 0xFFFFFFA0 : 0xFFFFFFFF, GlassSkin.shadow());
    }

    // Input
    boolean mouseClicked(double mouseX, double mouseY) {
        if (clickCue(jumpBar, fit.jumpCut(), fit.jumpH(), mouseX, mouseY, x + width / 2,
                jumpBottom + fit.dividerH() / 2)
                || clickCue(bar, fit.mainCut(), fit.mainH(), mouseX, mouseY, x + width / 2,
                        listBottom + SidebarFit.CUE_H / 2)) {
            return true;
        }
        // Jump list rows
        if (jumpBottom > jumpTop && mouseX >= x && mouseX < x + width
                && mouseY >= jumpTop && mouseY < jumpBottom) {
            int rowY = jumpTop - jumpBar.displayed();
            for (Row row : jumpRows) {
                int rowH = heightOf(row);
                if (mouseY >= rowY && mouseY < rowY + rowH) {
                    if (row.action != null) {
                        Feedback.click();
                        row.action.run();
                    }
                    return true;
                }
                rowY += rowH;
            }
            return true;
        }
        // Footer buttons and title theme
        int room = innerWidth();
        int textLeft = innerX();
        if (inside(mouseX, mouseY, textLeft, doneY, room, MenuLayout.ROW_H)) {
            Feedback.click();
            onDone.run();
            return true;
        }
        if (onFolder != null
                && inside(mouseX, mouseY, x + width - TIDY_PAD - ICON, y + 10, ICON, ICON)) {
            Feedback.click();
            onFolder.run();
            return true;
        }
        if (themeKey != null && !titleLines.isEmpty() && TitleThemes.hasLook(themeKey)
                && inside(mouseX, mouseY, textLeft - 2, titleTop() - 2, titleTextW + 4, titleLines.size() * TITLE_LINE_H + 2)) {
            Feedback.click();
            TitleThemes.toggle();
            return true;
        }
        // Main list rows
        if (mouseX < x || mouseX >= x + width || mouseY < listTop || mouseY >= listBottom) {
            return false;
        }
        int rowY = listTop - bar.displayed();
        for (Row row : rows) {
            int rowH = heightOf(row);
            if (!row.divider && mouseY >= rowY && mouseY < rowY + rowH) {
                Row hit = row.second != null && mouseX >= innerX() + innerWidth() / 2 ? row.second : row;
                if (hit.action != null && hit.usable()) {
                    Feedback.click();
                    hit.action.run();
                }
                return true;
            }
            rowY += rowH;
        }
        return false;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (jumpBottom > jumpTop && mouseX >= x && mouseX < x + width
                && mouseY >= jumpTop && mouseY < jumpBottom) {
            jumpBar.wheel(scrollY);
            return true;
        }
        if (mouseX < x || mouseX >= x + width || mouseY < listTop || mouseY >= listBottom) {
            return false;
        }
        bar.wheel(scrollY);
        return true;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    // Glyph drawing
    static final int HEART_TINT = 0xFFE0443E;

    private static void drawGlyph(GuiGraphics g, Glyph glyph, int x, int y) {
        if (glyph == Glyph.HEART) {
            ToolGlyph.HEART.drawCentered(g, x, y, GLYPH, GLYPH, HEART_TINT, GlassSkin.shadow());
        } else if (glyph == Glyph.BUG) {
            ToolGlyph.BUG.drawCentered(g, x, y, GLYPH, GLYPH, GlassSkin.titleTextColor(), GlassSkin.shadow());
        }
    }

    // Shared helpers
    static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    static void magnifier(GuiGraphics g, int x, int y, int color) {
        ToolGlyph.SEARCH.draw(g, x, y - 1, color, false);
    }

    static void linkArrow(GuiGraphics g, int x, int y, int color) {
        ToolGlyph.LINK.draw(g, x, y - 1, color, false);
    }

    static void folderIcon(GuiGraphics g, int x, int y, int color) {
        ToolGlyph.FOLDER.draw(g, x, y, color, false);
    }
}
