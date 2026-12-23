package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Links;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalInt;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

final class InfoPane {

    // Page kinds
    enum Kind { CREDITS, BUGS }

    // Links and constants

    // Layout metrics
    private static final int PAD_X = 10;
    private static final int ROW_GAP = 5;
    private static final int GROUP_H = 22;
    private static final int LINE_H = 10;
    private static final int LINK_H = 18;
    private static final int NOTE_GAP = 4;

    private static final int PAGES_H = 18;
    private static final int LINK_COLOR = 0xFF5599FF;
    private static final int LINK_HOVER = 0xFF99C4FF;

    // Row model
    private enum RowKind { HEADER, NOTE, INTRO, LINK, PAGES, BANNER, BOX }

    // State
    private final Screen owner;
    private final List<Row> rows = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar();

    private int x;
    private int top;
    private int width;
    private int bottom;
    private Component hoverTip;
    private Kind kind;
    private Font font;
    private int creditsPage;
    private Set<String> creditSource;
    private int previewPx = 1;
    private int titleInset;

    // Construction
    InfoPane(Screen owner) {
        this.owner = owner;
    }

    // Bounds and page build
    void setBounds(int x, int top, int width, int height) {
        this.x = x;
        this.top = top;
        this.width = width;
        this.bottom = top + height;
        bar.bounds(x + width - 4 - Scrollbar.WIDTH, top, height);
    }

    void build(Kind kind, Font font) {
        this.kind = kind;
        this.font = font;
        rows.clear();
        switch (kind) {
            case CREDITS -> {
                BannerNotices.visitCredits();
                buildCredits();
            }
            default -> buildBugReport();
        }
        layout(font);
    }

    void titleInset(int inset) {
        this.titleInset = inset;
    }

    void resetScroll() {
        bar.reset();
    }

    Component hoverTip() {
        return hoverTip;
    }

    // Credits rows
    private void buildCredits() {
        boolean textPage = creditsPage == 1;
        creditSource = textPage ? RemoteBoxTextures.availableFilenames() : RemoteBanners.availableFilenames();
        rows.add(Row.header(Component.translatable(textPage
                ? "creativeretabbed.colors.textBannerCredits.title"
                : "creativeretabbed.colors.credits.title"), 0));
        rows.add(Row.intro(Component.translatable(textPage
                        ? "creativeretabbed.colors.textBannerCredits.description"
                        : "creativeretabbed.colors.credits.description"),
                Component.translatable("creativeretabbed.settings.credits.discordLink"),
                () -> openLink(Links.DISCORD)));
        rows.add(Row.pages());

        List<CreditsCatalog.Entry> entries = textPage ? CreditsCatalog.textBannerRows() : CreditsCatalog.rows();
        if (entries.isEmpty()) {
            rows.add(Row.note(Component.translatable(textPage
                    ? "creativeretabbed.colors.textBannerCredits.empty"
                    : "creativeretabbed.colors.credits.empty"), GlassSkin.bodyTextColor()));
        } else {
            addCreditEntries(entries, textPage);
        }

        if (DevMode.showsTools()) {
            rows.add(Row.header(Component.translatable("creativeretabbed.settings.credits.devTools"), 0));
            boolean local = textPage ? RemoteBoxTextures.isLocalTesting() : RemoteBanners.isLocalTesting();
            rows.add(Row.action(Component.translatable("creativeretabbed.settings.credits.localTesting",
                    Component.translatable(local ? "options.on" : "options.off")),
                    () -> setLocalTesting(textPage, !local)));
            if (local) {
                rows.add(Row.action(Component.translatable("creativeretabbed.settings.credits.reloadLocal"),
                        () -> reloadLocal(textPage)));
            }
            rows.add(Row.action(Component.translatable("creativeretabbed.settings.credits.openLegacy"),
                    () -> ScreenNav.push(owner, () -> new CreditsScreen())));
        }
    }

    // Dev tools
    private void setLocalTesting(boolean textPage, boolean enabled) {
        if (textPage) {
            RemoteBoxTextures.setLocalTesting(enabled);
            BoxTextures.invalidateRemoteCache();
        } else {
            RemoteBanners.setLocalTesting(enabled);
            if (enabled) {
                RemoteBannerPools.refreshLocal();
            } else {
                RemoteBannerPools.loadCacheFromDisk();
            }
            BannerTextures.invalidateRemoteCache();
        }
        build(Kind.CREDITS, font);
    }

    private void reloadLocal(boolean textPage) {
        if (textPage) {
            RemoteBoxTextures.refreshLocal();
            BoxTextures.invalidateRemoteCache();
        } else {
            RemoteBanners.refreshLocal();
            RemoteBannerPools.refreshLocal();
            BannerTextures.invalidateRemoteCache();
        }
        build(Kind.CREDITS, font);
    }

    // Credits paging
    private void showCreditsPage(int page) {
        if (page == creditsPage) {
            return;
        }
        creditsPage = page;
        bar.reset();
        build(Kind.CREDITS, font);
    }

    private void addCreditEntries(List<CreditsCatalog.Entry> entries, boolean boxes) {
        for (CreditsCatalog.Entry entry : entries) {
            if (entry.header()) {
                rows.add(Row.header(Component.literal(entry.label()).withStyle(ChatFormatting.BOLD),
                        0xFF000000 | (entry.nameColor() & 0x00FFFFFF)));
            } else {
                rows.add(boxes ? Row.box(entry) : Row.banner(entry));
            }
        }
    }

    // Bug report rows
    private void buildBugReport() {
        rows.add(Row.header(Component.translatable("creativeretabbed.bugreport.title"), 0));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.heading")
                .withStyle(ChatFormatting.BOLD), GlassSkin.titleTextColor()));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.log"), GlassSkin.bodyTextColor()));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.upload"), GlassSkin.bodyTextColor()));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.account"), GlassSkin.bodyTextColor()));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.diagnostics"),
                GlassSkin.bodyTextColor()));
        rows.add(Row.note(Component.translatable("creativeretabbed.bugreport.thanks"),
                MenuSkin.accent(0xFF55FF55)));
        rows.add(Row.link(Component.translatable("creativeretabbed.bugreport.openMclogs"),
                () -> openLink(Links.MCLOGS)));
        rows.add(Row.link(Component.translatable("creativeretabbed.bugreport.openIssues"),
                () -> openLink(Links.ISSUES)));
        rows.add(Row.action(Component.translatable("creativeretabbed.bugreport.copy"), () -> {
            Diagnostics.copyToClipboard();
            Feedback.info(Component.translatable("creativeretabbed.bugreport.copied"));
        }));
    }

    // Opening links
    private void openLink(String url) {
        Minecraft.getInstance().setScreen(new ConfirmLinkScreen(confirmed -> {
            if (confirmed) {
                Util.getPlatform().openUri(url);
            }
            Minecraft.getInstance().setScreen(owner);
        }, url, true));
    }

    // Row layout
    private void layout(Font font) {
        int rowWidth = rowWidth();
        if (kind == Kind.CREDITS) previewPx = BannerNotices.previewPixels(rowWidth, font, creditsPage == 1);
        int y = 0;
        for (Row row : rows) {
            row.y = y;
            switch (row.kind) {
                case HEADER -> row.height = GROUP_H;
                case LINK -> row.height = LINK_H;
                case PAGES -> row.height = PAGES_H;
                case BANNER -> row.height = CreditPreview.size(BannerTextures.HEIGHT, previewPx) + 8;
                case BOX -> row.height = CreditPreview.size(BoxTextures.HEIGHT, previewPx) + 8;
                case INTRO -> layoutIntro(font, row, rowWidth - PAD_X * 2);
                case NOTE -> {
                    row.description = font.split(row.header, rowWidth - PAD_X * 2);
                    row.height = row.description.size() * LINE_H + NOTE_GAP;
                }
            }
            y += row.height + (row.kind == RowKind.HEADER ? 0 : ROW_GAP);
        }
        bar.content(y);
    }

    private void layoutIntro(Font font, Row row, int available) {
        row.description = font.split(row.header, available);
        int lines = row.description.size();
        int linkWidth = font.width(row.link);
        int space = font.width(" ");
        if (lines == 0) {
            row.linkLine = 0;
            row.linkOffset = 0;
            lines = 1;
        } else {
            int lastWidth = font.width(row.description.get(lines - 1));
            if (lastWidth + space + linkWidth <= available) {
                row.linkLine = lines - 1;
                row.linkOffset = lastWidth + space;
            } else {
                row.linkLine = lines;
                row.linkOffset = 0;
                lines++;
            }
        }
        row.height = lines * LINE_H + NOTE_GAP;
    }

    // Hit rectangles
    private int[] introLink(Font font, Row row, int rowX, int y) {
        return new int[] {rowX + PAD_X + row.linkOffset, y + row.linkLine * LINE_H - 1, font.width(row.link),
                LINE_H};
    }

    private int[] pageButton(int rowX, int rowWidth, int y, int index) {
        int each = (rowWidth - MenuLayout.GAP) / 2;
        int left = index == 0 ? rowX : rowX + rowWidth - each;
        return new int[] {left, y, each, PAGES_H};
    }

    // Rendering
    private int rowWidth() {
        return width - 16 - Scrollbar.WIDTH;
    }

    void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        hoverTip = null;
        if (kind == Kind.CREDITS && creditSource != (creditsPage == 1
                ? RemoteBoxTextures.availableFilenames() : RemoteBanners.availableFilenames())) {
            build(Kind.CREDITS, font);
        }
        int offset = bar.offset();
        int rowX = x + 8;
        int rowWidth = rowWidth();
        boolean overPane = mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < bottom;

        g.enableScissor(x + 1, top, x + width - 1, bottom);
        for (Row row : rows) {
            int y = top + row.y - offset;
            if (y + row.height < top - 8 || y > bottom + 8) {
                continue;
            }
            boolean hovered = overPane && mouseX >= rowX && mouseX < rowX + rowWidth
                    && mouseY >= y && mouseY < y + row.height;
            switch (row.kind) {
                case HEADER -> renderHeader(g, font, row, rowX, y, rowWidth);
                case NOTE -> renderNote(g, font, row, rowX, y);
                case INTRO -> renderIntro(g, font, row, rowX, y, overPane, mouseX, mouseY);
                case PAGES -> renderPages(g, font, rowX, y, rowWidth, overPane, mouseX, mouseY);
                case BOX -> renderBox(g, row, rowX, y, rowWidth, mouseX, mouseY);
                case LINK -> renderLink(g, font, row, rowX, y, rowWidth, hovered);
                case BANNER -> renderBanner(g, row, rowX, y, rowWidth, mouseX, mouseY);
            }
        }
        g.disableScissor();

        bar.render(g, mouseX, mouseY);
    }

    // Row renderers
    private void renderHeader(GuiGraphics g, Font font, Row row, int rowX, int y, int rowWidth) {
        int textWidth = font.width(row.header);
        int textX = rowX + rowWidth / 2 - textWidth / 2;
        int lineY = y + GROUP_H / 2;
        int color = row.color == 0 ? GlassSkin.borderColor() : MenuSkin.fade(row.color, 0.6f);
        int inset = row == rows.get(0) ? Math.max(0, x + titleInset - rowX - 2) : 0;
        int lineLeft = rowX + 2 + inset;
        int lineRight = rowX + rowWidth - 2 - inset;
        if (textX - 6 > lineLeft) {
            g.fill(lineLeft, lineY, textX - 6, lineY + 1, color);
            g.fill(textX + textWidth + 6, lineY, lineRight, lineY + 1, color);
        }
        g.drawString(font, row.header, textX, lineY - 4,
                row.color == 0 ? GlassSkin.headingColor() : row.color, GlassSkin.shadow());
    }

    private void renderNote(GuiGraphics g, Font font, Row row, int rowX, int y) {
        int textY = y;
        for (FormattedCharSequence line : row.description) {
            g.drawString(font, line, rowX + PAD_X, textY, row.color, GlassSkin.shadow());
            textY += LINE_H;
        }
    }

    private void renderIntro(GuiGraphics g, Font font, Row row, int rowX, int y, boolean overPane, int mouseX,
            int mouseY) {
        renderNote(g, font, row, rowX, y);
        int[] rect = introLink(font, row, rowX, y);
        boolean hovered = overPane && inRect(mouseX, mouseY, rect);
        int color = hovered ? LINK_HOVER : LINK_COLOR;
        int textY = y + row.linkLine * LINE_H;
        g.drawString(font, row.link, rect[0], textY, color, GlassSkin.shadow());
        if (hovered) {
            g.fill(rect[0], textY + 9, rect[0] + rect[2], textY + 10, color);
        }
    }

    private void renderPages(GuiGraphics g, Font font, int rowX, int y, int rowWidth, boolean overPane,
            int mouseX, int mouseY) {
        Component[] labels = {
                Component.translatable("creativeretabbed.settings.credits.banners"),
                Component.translatable("creativeretabbed.settings.credits.textBanners")};
        for (int i = 0; i < 2; i++) {
            int[] rect = pageButton(rowX, rowWidth, y, i);
            boolean hovered = overPane && inRect(mouseX, mouseY, rect);
            GlassSkin.widgetBox(g, rect[0], rect[1], rect[2], rect[3], hovered);
            Component label = i == creditsPage ? labels[i].copy().withStyle(ChatFormatting.UNDERLINE) : labels[i];
            g.drawString(font, label, rect[0] + (rect[2] - font.width(label)) / 2, rect[1] + 5,
                    BannerNotices.count(i == 1) > 0 ? BannerNotices.GOLD : GlassSkin.titleTextColor(),
                    GlassSkin.shadow());
        }
    }

    private void renderLink(GuiGraphics g, Font font, Row row, int rowX, int y, int rowWidth, boolean hovered) {
        GlassSkin.widgetBox(g, rowX, y, rowWidth, LINK_H, hovered);
        int color = hovered ? GlassSkin.titleTextColor() : GlassSkin.accent();
        int textWidth = font.width(row.header);
        int textX = rowX + (rowWidth - textWidth - (row.arrow ? 9 : 0)) / 2;
        g.drawString(font, row.header, textX, y + 5, color, GlassSkin.shadow());
        if (row.arrow) {
            linkArrow(g, textX + textWidth + 3, y + 5, color);
        }
    }

    private static boolean inRect(double mouseX, double mouseY, int[] rect) {
        return mouseX >= rect[0] && mouseX < rect[0] + rect[2]
                && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
    }

    private void renderBanner(GuiGraphics g, Row row, int rowX, int y, int rowWidth, int mouseX, int mouseY) {
        CreditsCatalog.Entry entry = row.credit;
        int bannerW = CreditPreview.size(BannerTextures.WIDTH, previewPx);
        int bannerH = CreditPreview.size(BannerTextures.HEIGHT, previewPx);
        int bx = BannerNotices.previewX(rowX, rowWidth, bannerW, font, false);
        int by = y + 4;
        ResourceLocation texture = entry.texture();
        Optional<BannerAnimation.AnimInfo> anim = BannerAnimation.get(texture);
        int frameCount = anim.map(BannerAnimation.AnimInfo::frameCount).orElse(1);
        boolean hovered = BannerAnimation.isHovering(bx, by, bannerW, bannerH, mouseX, mouseY)
                && mouseY >= top && mouseY < bottom;
        int frame = anim.map(info -> BannerAnimation.currentFrame(texture, info, hovered)).orElse(0);
        CreditPreview.draw(g, bx, by, BannerTextures.WIDTH, BannerTextures.HEIGHT, previewPx,
                p -> p.blit(texture, 0, 0, BannerTextures.WIDTH, BannerTextures.HEIGHT, 0.0F,
                        frame * BannerTextures.HEIGHT, BannerTextures.WIDTH, BannerTextures.HEIGHT,
                        BannerTextures.WIDTH, frameCount * BannerTextures.HEIGHT));
        BannerNotices.render(g, font, false, entry.filename(), hovered, bx + bannerW, by + bannerH / 2, rowX + rowWidth);
        if (hovered && entry.filename() != null) {
            hoverTip = Component.literal(entry.filename());
        }
    }

    private void renderBox(GuiGraphics g, Row row, int rowX, int y, int rowWidth, int mouseX, int mouseY) {
        CreditsCatalog.Entry entry = row.credit;
        int previewW = CreditPreview.size(BannerTextures.WIDTH, previewPx);
        int previewH = CreditPreview.size(BoxTextures.HEIGHT, previewPx);
        int bx = BannerNotices.previewX(rowX, rowWidth, previewW, font, true);
        int by = y + 4;
        OptionalInt nativeW = BoxTextures.nativeWidth(entry.texture());
        CreditPreview.draw(g, bx, by, BannerTextures.WIDTH, BoxTextures.HEIGHT, previewPx, p -> {
            if (nativeW.isPresent()) {
                BoxTextures.blit3Slice(p, entry.texture(), 0, 0, BannerTextures.WIDTH, BoxTextures.HEIGHT,
                        nativeW.getAsInt(), BoxTextures.HEIGHT);
            }
        });
        boolean hovered = BannerAnimation.isHovering(bx, by, previewW, previewH, mouseX, mouseY)
                && mouseY >= top && mouseY < bottom;
        BannerNotices.render(g, font, true, entry.filename(), hovered, bx + previewW, by + previewH / 2, rowX + rowWidth);
        if (hovered && entry.filename() != null) {
            hoverTip = Component.literal(entry.filename());
        }
    }

    // Input
    boolean mouseClicked(double mouseX, double mouseY) {
        if (bar.mouseClicked(mouseX, mouseY)) {
            return true;
        }
        if (!inside(mouseX, mouseY)) {
            return false;
        }
        int offset = bar.displayed();
        int rowX = x + 8;
        int rowWidth = rowWidth();
        for (Row row : rows) {
            int y = top + row.y - offset;
            if (mouseY < y || mouseY >= y + row.height) {
                continue;
            }
            if (row.kind == RowKind.INTRO) {
                if (font == null || !inRect(mouseX, mouseY, introLink(font, row, rowX, y))) {
                    return false;
                }
                Feedback.click();
                row.action.run();
                return true;
            }
            if (row.kind == RowKind.PAGES) {
                for (int i = 0; i < 2; i++) {
                    if (i != creditsPage && inRect(mouseX, mouseY, pageButton(rowX, rowWidth, y, i))) {
                        Feedback.click();
                        showCreditsPage(i);
                        return true;
                    }
                }
                return false;
            }
            if (row.kind != RowKind.LINK || mouseX < rowX || mouseX >= rowX + rowWidth) {
                return false;
            }
            Feedback.click();
            row.action.run();
            return true;
        }
        return false;
    }

    // Scrolling
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!inside(mouseX, mouseY)) {
            return false;
        }
        return bar.wheel(amount);
    }

    boolean mouseDragged(double mouseY) {
        return bar.mouseDragged(mouseY);
    }

    void mouseReleased() {
        bar.mouseReleased();
    }

    // Helpers
    private boolean inside(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < bottom;
    }

    private static void linkArrow(GuiGraphics g, int x, int y, int color) {
        GlassSidebar.linkArrow(g, x, y, color);
    }

    // Row data
    private static final class Row {
        final RowKind kind;
        final Component header;
        final CreditsCatalog.Entry credit;
        final Runnable action;
        final boolean arrow;
        Component link;
        int linkLine;
        int linkOffset;
        int color;
        List<FormattedCharSequence> description = List.of();
        int y;
        int height;

        private Row(RowKind kind, Component header, CreditsCatalog.Entry credit, Runnable action, boolean arrow) {
            this.kind = kind;
            this.header = header;
            this.credit = credit;
            this.action = action;
            this.arrow = arrow;
        }

        static Row header(Component title, int color) {
            Row row = new Row(RowKind.HEADER, title, null, null, false);
            row.color = color;
            return row;
        }

        static Row note(Component text, int color) {
            Row row = new Row(RowKind.NOTE, text, null, null, false);
            row.color = color;
            return row;
        }

        static Row intro(Component text, Component link, Runnable action) {
            Row row = new Row(RowKind.INTRO, text, null, action, false);
            row.link = link;
            row.color = GlassSkin.bodyTextColor();
            return row;
        }

        static Row pages() {
            return new Row(RowKind.PAGES, null, null, null, false);
        }

        static Row box(CreditsCatalog.Entry entry) {
            return new Row(RowKind.BOX, null, entry, null, false);
        }

        static Row link(Component label, Runnable action) {
            return new Row(RowKind.LINK, label, null, action, true);
        }

        static Row action(Component label, Runnable action) {
            return new Row(RowKind.LINK, label, null, action, false);
        }

        static Row banner(CreditsCatalog.Entry entry) {
            return new Row(RowKind.BANNER, null, entry, null, false);
        }
    }
}
