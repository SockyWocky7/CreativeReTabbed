package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Links;
import java.util.ArrayList;
import java.util.List;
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
    enum Kind { CREDITS, BUGS, INTEGRATIONS }

    // Links and constants

    // Layout metrics
    private static final int PAD_X = 10;
    private static final int ROW_GAP = 5;
    private static final int GROUP_H = 22;
    private static final int LINE_H = 10;
    private static final int LINK_H = 18;
    private static final int NOTE_GAP = 4;

    // Integration row metrics
    private static final int MOD_PAD = 7;
    private static final int MOD_ICON = 32;
    private static final int MOD_GAP = 9;
    private static final int MOD_LINK_H = 15;
    private static final int MOD_LINK_GAP = 5;
    private static final int PILL_PAD = 4;
    private static final int TICKER_H = 13;
    private static final int PAGES_H = 18;
    private static final int LINK_COLOR = 0xFF5599FF;
    private static final int LINK_HOVER = 0xFF99C4FF;

    // Row model
    private enum RowKind { HEADER, NOTE, INTRO, LINK, TICKER, PAGES, BANNER, BOX, MOD }

    // State
    private final Screen owner;
    private final List<Row> rows = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar();
    private final ShoutoutTicker ticker = new ShoutoutTicker();

    private int x;
    private int top;
    private int width;
    private int bottom;
    private Component hoverTip;
    private Kind kind;
    private Font font;
    private int creditsPage;
    private boolean builtWithTicker;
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
            case CREDITS -> buildCredits();
            case INTEGRATIONS -> buildIntegrations();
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
        rows.add(Row.header(Component.translatable(textPage
                ? "creativeretabbed.colors.textBannerCredits.title"
                : "creativeretabbed.colors.credits.title"), 0));
        rows.add(Row.intro(Component.translatable(textPage
                        ? "creativeretabbed.colors.textBannerCredits.description"
                        : "creativeretabbed.colors.credits.description"),
                Component.translatable("creativeretabbed.settings.credits.discordLink"),
                () -> openLink(Links.DISCORD)));
        RemoteShoutouts.reloadLocal();
        builtWithTicker = !RemoteShoutouts.entries().isEmpty();
        if (builtWithTicker) {
            rows.add(Row.ticker());
        }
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

    // Integration rows
    private void buildIntegrations() {
        rows.add(Row.header(Component.translatable("creativeretabbed.integrations.title"), 0));
        rows.add(Row.note(Component.translatable("creativeretabbed.integrations.description"),
                GlassSkin.bodyTextColor()));
        for (IntegrationCatalog.Entry entry : IntegrationCatalog.entries()) {
            rows.add(Row.mod(entry));
        }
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
        previewPx = CreditPreview.pixels(rowWidth);
        int y = 0;
        for (Row row : rows) {
            row.y = y;
            switch (row.kind) {
                case HEADER -> row.height = GROUP_H;
                case LINK -> row.height = LINK_H;
                case TICKER -> row.height = TICKER_H;
                case PAGES -> row.height = PAGES_H;
                case BANNER -> row.height = CreditPreview.size(BannerTextures.HEIGHT, previewPx) + 8;
                case BOX -> row.height = CreditPreview.size(BoxTextures.HEIGHT, previewPx) + 8;
                case INTRO -> layoutIntro(font, row, rowWidth - PAD_X * 2);
                case NOTE -> {
                    row.description = font.split(row.header, rowWidth - PAD_X * 2);
                    row.height = row.description.size() * LINE_H + NOTE_GAP;
                }
                case MOD -> {
                    row.description = font.split(row.mod.description(),
                            Math.max(20, rowWidth - MOD_PAD * 2 - MOD_ICON - MOD_GAP));
                    int textH = 12 + row.description.size() * LINE_H;
                    row.height = MOD_PAD * 2 + Math.max(MOD_ICON, textH) + MOD_LINK_GAP + MOD_LINK_H;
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
        if (kind == Kind.CREDITS && builtWithTicker == RemoteShoutouts.entries().isEmpty()) {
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
                case TICKER -> {
                    Component tip = ticker.render(g, font, rowX, y, rowWidth, row.height, mouseX, mouseY,
                            overPane);
                    if (tip != null) {
                        hoverTip = tip;
                    }
                }
                case PAGES -> renderPages(g, font, rowX, y, rowWidth, overPane, mouseX, mouseY);
                case BOX -> renderBox(g, row, rowX, y, rowWidth, mouseX, mouseY);
                case LINK -> renderLink(g, font, row, rowX, y, rowWidth, hovered);
                case BANNER -> renderBanner(g, row, rowX, y, rowWidth, mouseX, mouseY);
                case MOD -> renderMod(g, font, row, rowX, y, rowWidth, mouseX, mouseY, overPane,
                        hovered);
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
                    GlassSkin.titleTextColor(), GlassSkin.shadow());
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

    private static int[] modLink(int rowX, int rowWidth, int y, int height, boolean second) {
        int left = rowX + MOD_PAD;
        int usable = rowWidth - MOD_PAD * 2;
        int each = (usable - MOD_LINK_GAP) / 2;
        return new int[] {second ? left + usable - each : left, y + height - MOD_PAD - MOD_LINK_H, each,
                MOD_LINK_H};
    }

    private static boolean inRect(double mouseX, double mouseY, int[] rect) {
        return mouseX >= rect[0] && mouseX < rect[0] + rect[2]
                && mouseY >= rect[1] && mouseY < rect[1] + rect[3];
    }

    private void renderMod(GuiGraphics g, Font font, Row row, int rowX, int y, int rowWidth, int mouseX,
            int mouseY, boolean overPane, boolean hovered) {
        IntegrationCatalog.Entry entry = row.mod;
        boolean installed = entry.installed();

        g.fill(rowX, y, rowX + rowWidth, y + row.height, GlassSkin.cardColor(hovered));
        GlassSkin.outline(g, rowX, y, rowWidth, row.height, GlassSkin.cardBorder(hovered));
        ModIcons.render(g, entry.modId(), entry.name(), rowX + MOD_PAD, y + MOD_PAD, MOD_ICON, installed);

        int textX = rowX + MOD_PAD + MOD_ICON + MOD_GAP;
        int titleColor = installed ? GlassSkin.titleTextColor() : GlassSkin.mutedTextColor();
        g.drawString(font, entry.name(), textX, y + MOD_PAD, titleColor, GlassSkin.shadow());

        Component pill = Component.translatable(installed
                ? "creativeretabbed.integrations.installed"
                : entry.required()
                        ? "creativeretabbed.integrations.missing"
                        : "creativeretabbed.integrations.notInstalled");
        int pillW = font.width(pill) + PILL_PAD * 2;
        int pillX = rowX + rowWidth - MOD_PAD - pillW;
        int pillColor = installed
                ? MenuSkin.accent(0xFF55D07A)
                : entry.required() ? GlassSkin.DANGER_LIT : GlassSkin.mutedTextColor();
        g.fill(pillX, y + MOD_PAD - 1, pillX + pillW, y + MOD_PAD + 10, MenuSkin.fade(pillColor, 0.16f));
        g.drawString(font, pill, pillX + PILL_PAD, y + MOD_PAD, pillColor, GlassSkin.shadow());

        int lineY = y + MOD_PAD + 12;
        int bodyColor = installed ? GlassSkin.bodyTextColor() : GlassSkin.mutedTextColor();
        for (FormattedCharSequence line : row.description) {
            g.drawString(font, line, textX, lineY, bodyColor, GlassSkin.shadow());
            lineY += LINE_H;
        }

        renderModLink(g, font, rowX, rowWidth, y, row.height, false,
                Component.translatable("creativeretabbed.integrations.modrinth"), mouseX, mouseY,
                overPane);
        renderModLink(g, font, rowX, rowWidth, y, row.height, true,
                Component.translatable("creativeretabbed.integrations.curseforge"), mouseX, mouseY,
                overPane);
    }

    private void renderModLink(GuiGraphics g, Font font, int rowX, int rowWidth, int y, int height,
            boolean second, Component label, int mouseX, int mouseY, boolean overPane) {
        int[] rect = modLink(rowX, rowWidth, y, height, second);
        boolean hovered = overPane && inRect(mouseX, mouseY, rect) && mouseY >= top && mouseY < bottom;
        GlassSkin.widgetBox(g, rect[0], rect[1], rect[2], rect[3], hovered);
        int color = hovered ? GlassSkin.titleTextColor() : GlassSkin.accent();
        int textW = font.width(label);
        int textX = rect[0] + (rect[2] - textW - 9) / 2;
        g.drawString(font, label, textX, rect[1] + 4, color, GlassSkin.shadow());
        linkArrow(g, textX + textW + 3, rect[1] + 4, color);
    }

    private void renderBanner(GuiGraphics g, Row row, int rowX, int y, int rowWidth, int mouseX, int mouseY) {
        CreditsCatalog.Entry entry = row.credit;
        int bannerW = CreditPreview.size(BannerTextures.WIDTH, previewPx);
        int bannerH = CreditPreview.size(BannerTextures.HEIGHT, previewPx);
        int bx = rowX + (rowWidth - bannerW) / 2;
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
        if (hovered && entry.filename() != null) {
            hoverTip = Component.literal(entry.filename());
        }
    }

    private void renderBox(GuiGraphics g, Row row, int rowX, int y, int rowWidth, int mouseX, int mouseY) {
        CreditsCatalog.Entry entry = row.credit;
        int previewW = CreditPreview.size(BannerTextures.WIDTH, previewPx);
        int previewH = CreditPreview.size(BoxTextures.HEIGHT, previewPx);
        int bx = rowX + (rowWidth - previewW) / 2;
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
            if (row.kind == RowKind.MOD) {
                return clickMod(row, rowX, rowWidth, y, mouseX, mouseY);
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

    private boolean clickMod(Row row, int rowX, int rowWidth, int y, double mouseX, double mouseY) {
        if (inRect(mouseX, mouseY, modLink(rowX, rowWidth, y, row.height, false))) {
            Feedback.click();
            openLink(row.mod.modrinth());
            return true;
        }
        if (inRect(mouseX, mouseY, modLink(rowX, rowWidth, y, row.height, true))) {
            Feedback.click();
            openLink(row.mod.curseforge());
            return true;
        }
        return false;
    }

    // Scrolling
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!inside(mouseX, mouseY)) {
            return false;
        }
        if (kind == Kind.CREDITS && builtWithTicker && ticker.mouseScrolled(mouseX, mouseY, amount)) {
            return true;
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
        IntegrationCatalog.Entry mod;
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

        static Row mod(IntegrationCatalog.Entry entry) {
            Row row = new Row(RowKind.MOD, null, null, null, false);
            row.mod = entry;
            return row;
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

        static Row ticker() {
            return new Row(RowKind.TICKER, null, null, null, false);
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
