package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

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
    static final int PAD = 8;
    static final int ROW_H = 14;
    static final int SEP_H = 9;
    static final int HEADER_H = 26;
    private static final int TITLE_LINE_H = 10;
    private static final int MAX_TITLE_LINES = 2;
    static final int MIN_W = 128;
    static final int MAX_W = 196;

    // Tidy layout constants
    static final int TIDY_PAD = 12;
    static final int TIDY_HEADER_H = 34;
    private static final int TIDY_TITLE_Y = 13;
    private static final int TIDY_ROW_H = 17;
    private static final int TIDY_SEP_H = 11;
    private static final int SNUG_ROW_H = 15;
    private static final int COMPACT_SEP_H = 4;
    private static final int TIDY_VERSION_H = 38;

    // Drawing constants
    private static final int ICON = 14;
    private static final int VERSION_H = 41;
    private static final int LINE_GAP = 11;
    private static final int MAX_JUMP_H = 6 * ROW_H;
    private static final int MAX_TIDY_JUMP_H = 6 * TIDY_ROW_H;
    private static final int MIN_ROWS_AREA = 8 * ROW_H;
    private static final int UPDATE_GREEN = 0xFF6ADE6A;
    private static final String LOADER = "[NeoForge]";
    private static final int LOADER_COLOR = 0xC8B06A36;
    private static final int UPDATE_GREEN_HOVER = 0xFFB4FFB4;
    private static final int DANGER = GlassSkin.DANGER;
    private static final int DANGER_LIT = GlassSkin.DANGER_LIT;

    // Row icon sizes
    private static final int GLYPH = 9;
    private static final int GLYPH_GAP = 12;

    // Row types
    enum Tone { NORMAL, DANGER }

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
        private boolean usable() {
            return enabled == null || enabled.getAsBoolean();
        }

        int height() {
            return divider ? SEP_H : ROW_H;
        }

        private boolean lit() {
            return active != null && active.getAsBoolean();
        }
    }

    // Rows and scrollbars
    private final List<Row> rows = new ArrayList<>();
    private final List<Row> jumpRows = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar().width(2);
    private final Scrollbar jumpBar = new Scrollbar().width(2);
    private final ModContainer container;
    private final Runnable onDone;

    // Callbacks and title state
    private Runnable onUpdate;
    private Runnable onFolder;
    private Component folderTooltip;
    private Component title = Component.empty();
    private Component baseTitle = Component.empty();
    private String themeKey;
    private int themeVersion = -1;
    private boolean shine;
    private boolean tidy;
    private int mainRowH = TIDY_ROW_H;
    private int mainSepH = TIDY_SEP_H;
    private final long openedAt = System.currentTimeMillis();
    private List<FormattedCharSequence> titleLines = List.of();
    private int titleTextW;
    private int baseHeaderH = HEADER_H;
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
    private int updateY;
    private int doneY;
    private int contentH;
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

    GlassSidebar tidy(boolean value) {
        if (tidy != value) {
            titleLines = List.of();
        }
        tidy = value;
        return this;
    }

    private int pad() {
        return tidy ? TIDY_PAD : PAD;
    }

    private int heightOf(Row row) {
        return tidy ? row.divider ? TIDY_SEP_H : TIDY_ROW_H : row.height();
    }

    private int mainHeight(Row row) {
        if (!tidy) {
            return row.height();
        }
        return row.divider ? mainSepH : mainRowH;
    }

    private int sepH() {
        return tidy ? TIDY_SEP_H : SEP_H;
    }

    private int emptyHeaderH() {
        return tidy ? TIDY_HEADER_H : HEADER_H;
    }

    private int titleTop() {
        return y + (tidy ? TIDY_TITLE_Y : 9);
    }

    private int folderTop() {
        return y + (tidy ? 10 : 6);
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
            baseHeaderH = emptyHeaderH();
            return;
        }
        List<FormattedCharSequence> wrapped = font.split(title, room);
        titleLines = wrapped.size() > MAX_TITLE_LINES ? wrapped.subList(0, MAX_TITLE_LINES) : wrapped;
        titleTextW = 0;
        for (FormattedCharSequence line : titleLines) {
            titleTextW = Math.max(titleTextW, font.width(line));
        }
        baseHeaderH = emptyHeaderH() + Math.max(0, titleLines.size() - 1) * TITLE_LINE_H;
    }

    // Callback setters
    GlassSidebar onUpdate(Runnable value) {
        this.onUpdate = value;
        return this;
    }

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
        doneY = y + height - (tidy ? TIDY_PAD : 4) - MenuLayout.ROW_H;
        updateY = doneY - MenuLayout.ROW_H - (tidy ? 4 : 3);
        versionTop = (UpdateCheck.available() ? updateY : doneY) - (tidy ? TIDY_VERSION_H : VERSION_H);
        listBottom = versionTop - 5;

        jumpTop = y + headerH() + 5;
        int room = Math.max(ROW_H * 2, listBottom - jumpTop - MIN_ROWS_AREA);
        int jumpContent = 0;
        for (Row row : jumpRows) {
            jumpContent += heightOf(row);
        }
        int jumpH = jumpRows.isEmpty() ? 0 : Math.min(tidy ? MAX_TIDY_JUMP_H : MAX_JUMP_H, room);
        if (tidy) {
            jumpH = Math.min(jumpH, jumpContent);
        }
        jumpBottom = jumpTop + jumpH;
        listTop = jumpH > 0 ? jumpBottom + sepH() : jumpTop;
        jumpBar.bounds(x + width - 4, jumpTop, jumpH);
        jumpBar.content(jumpContent);

        mainRowH = TIDY_ROW_H;
        mainSepH = TIDY_SEP_H;
        contentH = mainContentH();
        while (tidy && contentH > listBottom - listTop && (mainRowH > ROW_H || mainSepH > COMPACT_SEP_H)) {
            if (mainRowH > SNUG_ROW_H) {
                mainRowH--;
            } else if (mainSepH > COMPACT_SEP_H) {
                mainSepH--;
            } else {
                mainRowH--;
            }
            contentH = mainContentH();
        }
        bar.bounds(x + width - 4, listTop, listBottom - listTop);
        bar.content(contentH);
    }

    private int mainContentH() {
        int total = 0;
        for (Row row : rows) {
            total += mainHeight(row);
        }
        return total;
    }

    // Inner geometry
    int innerX() {
        return x + pad();
    }

    int innerWidth() {
        return width - pad() * 2;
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
                    && inside(mouseX, mouseY, x, y, pad() + titleRoom(), headerH()));
            if (formerName.extraHeight() != before) {
                layout();
            }
        }
        if (shine) {
            TitleShine.draw(g, font, titleLines, textLeft, titleTop(), TITLE_LINE_H,
                    GlassSkin.titleTextColor(), GlassSkin.shadow(), System.currentTimeMillis() - openedAt);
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
            int folderX = x + width - pad() - ICON;
            int folderY = folderTop();
            boolean hovered = inside(mouseX, mouseY, folderX, folderY, ICON, ICON);
            GlassSkin.widgetBox(g, folderX, folderY, ICON, ICON, hovered);
            folderIcon(g, folderX + 3, folderY + 4,
                    GlassSkin.titleTextColor());
            if (hovered && folderTooltip != null) {
                hoverTip = folderTooltip;
            }
        }

        int ruleY = y + headerH();
        g.fill(x + 1, ruleY, x + width - 1, ruleY + 1, GlassSkin.borderColor());

        // Jump rows
        if (jumpBottom > jumpTop) {
            g.enableScissor(x + 1, jumpTop, x + width - 1, jumpBottom);
            int jumpY = jumpTop - jumpBar.offset();
            for (Row row : jumpRows) {
                int rowH = heightOf(row);
                boolean hovered = mouseY >= jumpY && mouseY < jumpY + rowH
                        && mouseY >= jumpTop && mouseY < jumpBottom
                        && mouseX >= x && mouseX < x + width;
                renderRow(g, font, row, textLeft, x + width - pad(), jumpY, rowH, hovered);
                jumpY += rowH;
            }
            g.disableScissor();
            jumpBar.render(g, mouseX, mouseY);
            int dividerY = jumpBottom + sepH() / 2;
            g.fill(textLeft, dividerY, x + width - pad(), dividerY + 1, GlassSkin.borderColor());
        }

        // Main rows
        g.enableScissor(x + 1, listTop, x + width - 1, listBottom);
        int rowY = listTop - bar.offset();
        for (Row row : rows) {
            int rowH = mainHeight(row);
            if (row.divider) {
                int lineY = rowY + rowH / 2;
                g.fill(textLeft, lineY, x + width - pad(), lineY + 1, GlassSkin.borderColor());
                rowY += rowH;
                continue;
            }
            boolean hovered = mouseY >= rowY && mouseY < rowY + rowH
                    && mouseY >= listTop && mouseY < listBottom
                    && mouseX >= x && mouseX < x + width;
            int right = x + width - pad();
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

        renderScrollbar(g, mouseX, mouseY);
        renderVersion(g, font, textLeft);
        renderUpdate(g, font, mouseX, mouseY, textLeft);
        renderDone(g, font, mouseX, mouseY, textLeft);
    }

    // Row geometry
    int[] rowBounds(Row target) {
        int rowY = listTop - bar.offset();
        for (Row row : rows) {
            int rowH = mainHeight(row);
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
            g.fill(x + 1, rowY, x + 3, rowY + rowH, DANGER_LIT);
        }

        // Text color
        int color;
        if (row.heading) {
            color = 0xFF808080;
        } else if (!usable) {
            color = 0xFF5E5E5E;
        } else if (danger) {
            color = hovered ? DANGER_LIT : 0xFFB0B0B0;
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

    private void renderScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        bar.render(g, mouseX, mouseY);
    }

    // Footer
    private void renderVersion(GuiGraphics g, Font font, int textLeft) {
        int color = 0xFF808080;
        int room = innerWidth();
        g.drawString(font, font.plainSubstrByWidth(container.getModInfo().getDisplayName(), room),
                textLeft, versionTop, color, GlassSkin.shadow());
        g.drawString(font, font.plainSubstrByWidth("v" + container.getModInfo().getVersion(), room),
                textLeft, versionTop + LINE_GAP, color, GlassSkin.shadow());
        String game = "MC " + SharedConstants.getCurrentVersion().getName() + " ";
        String line = font.plainSubstrByWidth(game + LOADER, room);
        int lineY = versionTop + LINE_GAP * 2;
        if (line.length() <= game.length()) {
            g.drawString(font, line, textLeft, lineY, color, GlassSkin.shadow());
        } else {
            g.drawString(font, game, textLeft, lineY, color, GlassSkin.shadow());
            g.drawString(font, line.substring(game.length()), textLeft + font.width(game), lineY,
                    LOADER_COLOR, GlassSkin.shadow());
        }
    }

    private void renderUpdate(GuiGraphics g, Font font, int mouseX, int mouseY, int textLeft) {
        if (!UpdateCheck.available() || onUpdate == null) {
            return;
        }
        int room = innerWidth();
        boolean hovered = inside(mouseX, mouseY, textLeft, updateY, room, MenuLayout.ROW_H);
        GlassSkin.widgetBox(g, textLeft, updateY, room, MenuLayout.ROW_H, hovered);
        String label = font.plainSubstrByWidth(
                Component.translatable("creativeretabbed.settings.update").getString(), room - 16);
        int color = hovered ? UPDATE_GREEN_HOVER : UPDATE_GREEN;
        int textWidth = font.width(label);
        int textX = textLeft + (room - textWidth - 9) / 2;
        g.drawString(font, label, textX, updateY + 5, color, GlassSkin.shadow());
        linkArrow(g, textX + textWidth + 3, updateY + 5, color);
        if (hovered) {
            hoverTip = Component.translatable("creativeretabbed.settings.update.tooltip",
                    UpdateCheck.latestVersion());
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
        if (jumpBar.mouseClicked(mouseX, mouseY) || bar.mouseClicked(mouseX, mouseY)) {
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
        if (UpdateCheck.available() && onUpdate != null
                && inside(mouseX, mouseY, textLeft, updateY, room, MenuLayout.ROW_H)) {
            Feedback.click();
            onUpdate.run();
            return true;
        }
        if (inside(mouseX, mouseY, textLeft, doneY, room, MenuLayout.ROW_H)) {
            Feedback.click();
            onDone.run();
            return true;
        }
        if (onFolder != null
                && inside(mouseX, mouseY, x + width - pad() - ICON, folderTop(), ICON, ICON)) {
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
            int rowH = mainHeight(row);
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

    boolean mouseDragged(double mouseY) {
        return jumpBar.mouseDragged(mouseY) || bar.mouseDragged(mouseY);
    }

    void mouseReleased() {
        jumpBar.mouseReleased();
        bar.mouseReleased();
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
