package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

final class MusicPane {

    // Views
    enum View { LIBRARY, HISTORY }

    // Constants
    private static final int SEARCH_H = 16;
    private static final int TABS_H = 16;
    private static final int NOW_H = 20;
    private static final int GAP = 4;
    private static final int ROW_GAP = 2;
    private static final int BUTTON = 16;
    private static final int COVER = 20;
    private static final int JUKEBOX_ICON = 20;
    private static final ResourceLocation JUKEBOX_SPRITE =
            ResourceLocation.fromNamespaceAndPath(MusicNotificationSupport.MOD_ID, "jukebox/icon");
    private static final ResourceLocation JUKEBOX_SPRITE_HOT =
            ResourceLocation.fromNamespaceAndPath(MusicNotificationSupport.MOD_ID, "jukebox/icon_focused");
    private static final int NEW_JUKEBOX_ICON = 14;
    private static final ResourceLocation NEW_JUKEBOX_SPRITE =
            ResourceLocation.fromNamespaceAndPath(MusicNotificationSupport.MOD_ID, "jukebox/jukebox");
    private static final int STRIP_BUTTON_W = 74;
    private static final String ELLIPSIS = "...";

    // State
    private final Screen owner;
    private final Font font;
    private final boolean compact;
    private final EditBox search;
    private final Scrollbar bar = new Scrollbar();
    private final Map<ResourceLocation, MusicTrack> byKey = new HashMap<>();

    private View view = View.LIBRARY;
    private String filter = "";
    private List<MusicTrack> rows = List.of();
    private boolean historyRow;
    private ResourceLocation lastPlaying;
    private Component hoverTip;

    // Layout
    private int x;
    private int top;
    private int width;
    private int bottom;
    private int inset;
    private int tabsY;
    private int listTop;
    private int listBottom;
    private int nowY;

    // Jukebox button
    static ToolIconButton discButton(int x, int y, int slot, BooleanSupplier open, Button.OnPress press) {
        Component label = Component.translatable("creativeretabbed.music.button");
        boolean framed = hasSprite(JUKEBOX_SPRITE) && hasSprite(JUKEBOX_SPRITE_HOT);
        int size = framed ? JUKEBOX_ICON : slot;
        int inset = (slot - size) / 2;
        ToolIconButton button = new ToolIconButton(x + inset, y + inset, size, ToolGlyph.DISC, label, press)
                .lit(open);
        if (framed) {
            button.sprite(JUKEBOX_SPRITE, JUKEBOX_SPRITE_HOT);
        } else if (hasSprite(NEW_JUKEBOX_SPRITE)) {
            button.icon(NEW_JUKEBOX_SPRITE, NEW_JUKEBOX_ICON);
        }
        button.setTooltip(Tooltip.create(Component.empty().append(label).append("\n")
                .append(Component.translatable("creativeretabbed.music.button.tooltip")
                        .withStyle(ChatFormatting.GRAY))));
        return button;
    }

    private static boolean hasSprite(ResourceLocation sprite) {
        return Minecraft.getInstance().getResourceManager()
                .getResource(sprite.withPath(path -> "textures/gui/sprites/" + path + ".png")).isPresent();
    }

    // Construction
    MusicPane(Screen owner, Font font, boolean ownSearch, boolean compact) {
        this.owner = owner;
        this.font = font;
        this.compact = compact;
        if (ownSearch) {
            search = new SearchBox(font, 0, 0, 10, SEARCH_H, Component.translatable("creativeretabbed.music.search"));
            search.setHint(Component.translatable("creativeretabbed.music.search"));
            search.setMaxLength(64);
            search.setResponder(this::setFilter);
        } else {
            search = null;
        }
    }

    // Setup
    void setBounds(int x, int top, int width, int height, int inset) {
        this.x = x;
        this.top = top;
        this.width = width;
        this.bottom = top + height;
        this.inset = inset;
        int y = top;
        if (search != null) {
            search.setX(x);
            search.setY(y);
            search.setWidth(width - 2);
            y += SEARCH_H + GAP;
        }
        tabsY = y;
        listTop = tabsY + TABS_H + GAP;
        nowY = bottom - NOW_H;
        listBottom = nowY - GAP;
        bar.bounds(x + width - inset - Scrollbar.WIDTH, listTop, Math.max(0, listBottom - listTop));
        layout();
    }

    void open() {
        bar.reset();
        if (search != null) {
            search.setFocused(false);
        }
        rebuild();
    }

    void setFilter(String value) {
        String next = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (next.equals(filter)) {
            return;
        }
        filter = next;
        bar.reset();
        rebuild();
    }

    // Queries
    boolean searchFocused() {
        return search != null && search.isFocused();
    }

    Component hoverTip() {
        return hoverTip;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < bottom;
    }

    // Rows and layout
    private void rebuild() {
        List<MusicTrack> library = MusicNotificationSupport.library();
        byKey.clear();
        for (MusicTrack track : library) {
            byKey.putIfAbsent(track.key(), track);
        }
        List<MusicTrack> source = view == View.LIBRARY ? library : MusicNotificationSupport.history();
        List<MusicTrack> out = new ArrayList<>(source.size());
        for (MusicTrack track : source) {
            if (matches(track)) {
                out.add(track);
            }
        }
        rows = out;
        historyRow = view == View.HISTORY && !out.isEmpty();
        layout();
    }

    private boolean matches(MusicTrack track) {
        if (filter.isEmpty()) {
            return true;
        }
        String haystack = (track.title().getString() + " " + track.author().getString() + " "
                + (track.album() == null ? "" : track.album().getString()) + " " + track.key().getPath())
                .toLowerCase(Locale.ROOT);
        for (String term : filter.split(" +")) {
            if (!haystack.contains(term)) {
                return false;
            }
        }
        return true;
    }

    private int rowHeight() {
        return compact ? 24 : 28;
    }

    private int coverSize() {
        return COVER;
    }

    private int rowX() {
        return x + inset;
    }

    private int rowWidth() {
        return width - inset * 2 - Scrollbar.WIDTH - 3;
    }

    private void layout() {
        int count = rows.size() + (historyRow ? 1 : 0);
        bar.content(count == 0 ? 0 : count * (rowHeight() + ROW_GAP) - ROW_GAP);
    }

    // Rendering
    void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hoverTip = null;
        ResourceLocation playing = MusicNotificationSupport.playing();
        if (view == View.HISTORY && playing != null && !playing.equals(lastPlaying)) {
            rebuild();
        }
        lastPlaying = playing;
        boolean muted = MusicNotificationSupport.muted();

        if (search != null) {
            search.render(g, mouseX, mouseY, partialTick);
        }
        renderTabs(g, mouseX, mouseY);
        renderList(g, mouseX, mouseY, playing, muted);
        renderNowPlaying(g, mouseX, mouseY, playing, muted);
    }

    // Tab strip
    private int[] tabRect(int index) {
        int full = width - inset * 2;
        int each = (full - GAP) / 2;
        int left = index == 0 ? x + inset : x + inset + full - each;
        return new int[] {left, tabsY, each, TABS_H};
    }

    private void renderTabs(GuiGraphics g, int mouseX, int mouseY) {
        Component[] labels = {
                Component.translatable("creativeretabbed.music.library"),
                Component.translatable("creativeretabbed.music.history")};
        for (int i = 0; i < 2; i++) {
            int[] r = tabRect(i);
            boolean hovered = inRect(mouseX, mouseY, r);
            GlassSkin.widgetBox(g, r[0], r[1], r[2], r[3], hovered);
            boolean on = i == view.ordinal();
            Component text = Component.literal(clip(labels[i].getString(), r[2] - 6));
            Component label = on ? text.copy().withStyle(ChatFormatting.UNDERLINE) : text;
            int color = on || hovered ? GlassSkin.titleTextColor() : GlassSkin.mutedTextColor();
            g.drawString(font, label, r[0] + (r[2] - font.width(label)) / 2, r[1] + (r[3] - 8) / 2, color,
                    GlassSkin.shadow());
        }
    }

    // List rows
    private void renderList(GuiGraphics g, int mouseX, int mouseY, ResourceLocation playing, boolean muted) {
        int rowX = rowX();
        int rowW = rowWidth();
        int rowH = rowHeight();
        boolean overList = mouseX >= x && mouseX < x + width && mouseY >= listTop && mouseY < listBottom;

        if (rows.isEmpty() && !historyRow) {
            Component empty = Component.translatable(!filter.isEmpty()
                    ? "creativeretabbed.music.noMatch"
                    : view == View.HISTORY ? "creativeretabbed.music.noHistory"
                    : "creativeretabbed.music.empty");
            List<FormattedCharSequence> lines = font.split(empty, Math.max(20, rowW - 8));
            int y = listTop + (listBottom - listTop - lines.size() * 10) / 2;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, rowX + (rowW - font.width(line)) / 2, y, GlassSkin.mutedTextColor(),
                        GlassSkin.shadow());
                y += 10;
            }
            return;
        }

        int offset = bar.offset();
        g.enableScissor(x, listTop, x + width, listBottom);
        for (int i = 0; i < rows.size(); i++) {
            int y = listTop + i * (rowH + ROW_GAP) - offset;
            if (y + rowH < listTop || y > listBottom) {
                continue;
            }
            MusicTrack track = rows.get(i);
            boolean isPlaying = playing != null && playing.equals(track.key());
            boolean hovered = overList && mouseX >= rowX && mouseX < rowX + rowW && mouseY >= y && mouseY < y + rowH;
            renderRow(g, track, rowX, y, rowW, rowH, hovered, isPlaying, muted, mouseX, mouseY);
        }
        if (historyRow) {
            int y = listTop + rows.size() * (rowH + ROW_GAP) - offset;
            boolean hovered = overList && mouseX >= rowX && mouseX < rowX + rowW && mouseY >= y && mouseY < y + rowH;
            GlassSkin.widgetBox(g, rowX, y, rowW, rowH, hovered);
            String label = clip(Component.translatable("creativeretabbed.music.clearHistory").getString(),
                    rowW - 8);
            g.drawString(font, label, rowX + (rowW - font.width(label)) / 2, y + (rowH - 8) / 2,
                    hovered ? GlassSkin.titleTextColor() : GlassSkin.accent(), GlassSkin.shadow());
        }
        g.disableScissor();
        bar.render(g, mouseX, mouseY);
    }

    private void renderRow(GuiGraphics g, MusicTrack track, int rowX, int y, int rowW, int rowH, boolean hovered,
            boolean isPlaying, boolean muted, int mouseX, int mouseY) {
        g.fill(rowX, y, rowX + rowW, y + rowH, GlassSkin.cardColor(hovered));
        GlassSkin.outline(g, rowX, y, rowW, rowH, isPlaying ? GlassSkin.accentBright() : GlassSkin.cardBorder(hovered));
        if (isPlaying) {
            g.fill(rowX + 1, y + 1, rowX + rowW - 1, y + rowH - 1, GlassSkin.accentBright(0x18));
        }

        int cover = coverSize();
        MusicNotificationSupport.drawCover(g, track, rowX + 2, y + (rowH - cover) / 2, cover);

        int[] button = buttonRect(rowX, y, rowW, rowH);
        int textX = rowX + 2 + cover + 5;
        int textW = button[0] - 4 - textX;
        String title = track.title().getString();
        String author = track.author().getString();
        String album = track.album() == null ? "" : track.album().getString();
        boolean clipped;
        if (compact) {
            String joined = title + "  " + author;
            String shown = clip(joined, textW);
            clipped = !shown.equals(joined);
            drawSplit(g, shown, title, textX, y + (rowH - 8) / 2);
        } else {
            String line1 = title + " - " + author;
            String shown = clip(line1, textW);
            String line2 = clip(album, textW);
            clipped = !shown.equals(line1) || !line2.equals(album);
            drawSplit(g, shown, title, textX, line2.isEmpty() ? y + (rowH - 8) / 2 : y + 5);
            if (!line2.isEmpty()) {
                g.drawString(font, line2, textX, y + 16, GlassSkin.mutedTextColor(), GlassSkin.shadow());
            }
        }

        boolean overButton = hovered && inRect(mouseX, mouseY, button);
        boolean usable = isPlaying || !muted;
        if (usable) {
            GlassSkin.widgetBox(g, button[0], button[1], button[2], button[3], overButton);
        } else {
            GlassSkin.disabledBox(g, button[0], button[1], button[2], button[3], 1f);
        }
        ToolGlyph glyph = isPlaying ? ToolGlyph.STOP : ToolGlyph.PLAY;
        int glyphColor = !usable ? GlassSkin.disabledTextColor()
                : isPlaying ? GlassSkin.accentBright() : overButton ? 0xFFFFFFFF : GlassSkin.titleTextColor();
        glyph.drawCentered(g, button[0], button[1], button[2], button[3], glyphColor, GlassSkin.shadow());

        if (overButton) {
            hoverTip = Component.translatable(isPlaying ? "creativeretabbed.music.stop"
                    : muted ? "creativeretabbed.music.muted" : "creativeretabbed.music.play");
        } else if (hovered && clipped) {
            Component tip = Component.literal(title).append(Component.literal(" - " + author)
                    .withStyle(ChatFormatting.GRAY));
            if (!album.isEmpty()) {
                tip = tip.copy().append(Component.literal("\n" + album).withStyle(ChatFormatting.GRAY));
            }
            hoverTip = tip;
        }
    }

    private void drawSplit(GuiGraphics g, String shown, String title, int x, int y) {
        if (!shown.startsWith(title) || shown.length() == title.length()) {
            g.drawString(font, shown, x, y, GlassSkin.titleTextColor(), GlassSkin.shadow());
            return;
        }
        g.drawString(font, title, x, y, GlassSkin.titleTextColor(), GlassSkin.shadow());
        g.drawString(font, shown.substring(title.length()), x + font.width(title), y, GlassSkin.mutedTextColor(),
                GlassSkin.shadow());
    }

    private int[] buttonRect(int rowX, int y, int rowW, int rowH) {
        return new int[] {rowX + rowW - BUTTON - (rowH - BUTTON) / 2, y + (rowH - BUTTON) / 2, BUTTON, BUTTON};
    }

    // Now playing strip
    private int[] stripButton() {
        return new int[] {x + width - inset - STRIP_BUTTON_W, nowY, STRIP_BUTTON_W, NOW_H};
    }

    private void renderNowPlaying(GuiGraphics g, int mouseX, int mouseY, ResourceLocation playing, boolean muted) {
        GlassSkin.divider(g, x + inset, nowY - GAP / 2 - 1, width - inset * 2, 1f);
        int[] b = stripButton();
        int textX = x + inset + 2;
        int textW = b[0] - 6 - textX;
        int ty = nowY + (NOW_H - 8) / 2;
        if (muted) {
            g.drawString(font, clip(Component.translatable("creativeretabbed.music.muted").getString(), textW),
                    textX, ty, GlassSkin.mutedTextColor(), GlassSkin.shadow());
        } else if (playing == null) {
            g.drawString(font, clip(Component.translatable("creativeretabbed.music.nothing").getString(), textW),
                    textX, ty, GlassSkin.mutedTextColor(), GlassSkin.shadow());
        } else {
            MusicTrack track = byKey.get(playing);
            String name = track == null ? playing.getPath() : track.title().getString();
            String label = Component.translatable("creativeretabbed.music.nowPlaying").getString() + "  ";
            int labelW = font.width(label);
            if (labelW + 24 < textW) {
                g.drawString(font, label, textX, ty, GlassSkin.mutedTextColor(), GlassSkin.shadow());
                g.drawString(font, clip(name, textW - labelW), textX + labelW, ty, GlassSkin.accentBright(),
                        GlassSkin.shadow());
            } else {
                g.drawString(font, clip(name, textW), textX, ty, GlassSkin.accentBright(), GlassSkin.shadow());
            }
        }

        boolean active = muted || playing != null;
        boolean hovered = active && inRect(mouseX, mouseY, b);
        if (active) {
            GlassSkin.widgetBox(g, b[0], b[1], b[2], b[3], hovered);
        } else {
            GlassSkin.disabledBox(g, b[0], b[1], b[2], b[3], 1f);
        }
        Component label = Component.translatable(muted ? "creativeretabbed.music.soundSettings"
                : "creativeretabbed.music.stop");
        String text = clip(label.getString(), b[2] - 6);
        g.drawString(font, text, b[0] + (b[2] - font.width(text)) / 2, b[1] + (b[3] - 8) / 2,
                active ? (hovered ? 0xFFFFFFFF : GlassSkin.titleTextColor()) : GlassSkin.disabledTextColor(),
                GlassSkin.shadow());
    }

    // Input
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!contains(mouseX, mouseY)) {
            if (search != null) {
                search.setFocused(false);
            }
            return false;
        }
        if (search != null) {
            boolean onSearch = search.isMouseOver(mouseX, mouseY);
            search.setFocused(onSearch);
            if (onSearch) {
                if (button == 1) {
                    search.setValue("");
                } else {
                    search.mouseClicked(mouseX, mouseY, button);
                }
                return true;
            }
        }
        if (button != 0) {
            return true;
        }
        if (bar.mouseClicked(mouseX, mouseY)) {
            return true;
        }
        for (int i = 0; i < 2; i++) {
            if (inRect(mouseX, mouseY, tabRect(i))) {
                View next = View.values()[i];
                if (next != view) {
                    Feedback.click();
                    view = next;
                    bar.reset();
                    rebuild();
                }
                return true;
            }
        }
        int[] strip = stripButton();
        if (inRect(mouseX, mouseY, strip)) {
            if (MusicNotificationSupport.muted()) {
                Feedback.click();
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(new SoundOptionsScreen(owner, mc.options));
            } else if (MusicNotificationSupport.anyPlaying()) {
                Feedback.click();
                MusicNotificationSupport.stop();
            }
            return true;
        }
        if (mouseY < listTop || mouseY >= listBottom) {
            return true;
        }
        int rowX = rowX();
        int rowW = rowWidth();
        if (mouseX < rowX || mouseX >= rowX + rowW) {
            return true;
        }
        int rowH = rowHeight();
        int local = (int) mouseY - listTop + bar.displayed();
        int index = local / (rowH + ROW_GAP);
        if (local % (rowH + ROW_GAP) >= rowH) {
            return true;
        }
        if (index >= 0 && index < rows.size()) {
            toggle(rows.get(index));
        } else if (historyRow && index == rows.size()) {
            Feedback.click();
            MusicNotificationSupport.clearHistory();
            rebuild();
        }
        return true;
    }

    // Helpers
    private void toggle(MusicTrack track) {
        ResourceLocation playing = MusicNotificationSupport.playing();
        if (playing != null && playing.equals(track.key())) {
            Feedback.click();
            MusicNotificationSupport.stop();
            return;
        }
        if (MusicNotificationSupport.muted()) {
            return;
        }
        Feedback.click();
        MusicNotificationSupport.play(track);
    }

    // Scrolling and keys
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        bar.wheel(amount);
        return true;
    }

    boolean mouseDragged(double mouseY) {
        return bar.mouseDragged(mouseY);
    }

    void mouseReleased() {
        bar.mouseReleased();
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return search != null && search.isFocused() && search.keyPressed(keyCode, scanCode, modifiers);
    }

    boolean charTyped(char c, int modifiers) {
        return search != null && search.isFocused() && search.charTyped(c, modifiers);
    }

    void unfocus() {
        if (search != null) {
            search.setFocused(false);
        }
    }

    // Helpers
    private String clip(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        if (maxWidth < font.width(ELLIPSIS)) {
            return "";
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(ELLIPSIS))) + ELLIPSIS;
    }

    private static boolean inRect(double mouseX, double mouseY, int[] r) {
        return mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
    }
}
