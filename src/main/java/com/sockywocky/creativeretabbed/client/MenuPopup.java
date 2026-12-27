package com.sockywocky.creativeretabbed.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

final class MenuPopup {

    // Popup types
    enum Kind {
        UPDATE("update", null, 240),
        WELCOME("welcome", null, 210),
        CLEAR_CACHE("clearCache", new WhiteTooltip.Palette(0xFFA8641A, 0xFF7A4712), 220);

        final String key;
        final WhiteTooltip.Palette edge;
        final int width;

        Kind(String key, WhiteTooltip.Palette edge, int width) {
            this.key = key;
            this.edge = edge;
            this.width = width;
        }
    }

    // Wrapped body line
    private record Row(FormattedCharSequence text, int indent, int color, boolean heading, boolean bullet,
            int height) {}

    // Constants
    private static final String KEY = ReTabbed.MODID + ".popup.";
    private static final float Z = 400f;
    private static final int LINK_PAD = 2;
    private static final int LINK_GAP = 8;
    private static final int PAD = 7;
    private static final int LINE_H = 10;
    private static final int GAP_H = 5;
    private static final int BUTTON_H = 14;
    private static final int BUTTON_GAP = 3;
    private static final int SECTION_GAP = 6;
    private static final int BOX_PAD = 4;
    private static final int BULLET_INDENT = 8;
    private static final int BODY_MAX = 150;
    private static final int BODY_MIN = 20;
    private static final int DIM = 0x80000000;
    private static final long SLIDE_MS = 320;
    private static final int SLIDE_PX = 10;
    private static final long DELAY_MS = 450;
    private static final long CLICK_GUARD_MS = 500;

    // State
    private final BooleanSupplier ready;
    private final Deque<Kind> queue = new ArrayDeque<>();
    private final Scrollbar bar = new Scrollbar();
    private final List<GlassButton> buttons = new ArrayList<>();
    private boolean checked;
    private long readySince;
    private Kind open;
    private long openedAt;
    private MenuTour.Rect box;
    private boolean test;
    private String testNotes;

    // Wrapped text cache
    private List<Row> rows = List.of();
    private String rowsText;
    private int rowsWidth;

    // Construction
    MenuPopup(BooleanSupplier ready) {
        this.ready = ready;
    }

    MenuPopup() {
        this(() -> false);
        this.checked = true;
    }

    // State queries
    boolean isOpen() {
        return open != null;
    }

    boolean holdsTour() {
        return !checked || open != null;
    }

    // Opening
    private void check() {
        if (checked) {
            return;
        }
        if (!ready.getAsBoolean()) {
            readySince = 0L;
            return;
        }
        long now = System.currentTimeMillis();
        if (readySince == 0L) {
            readySince = now;
        }
        if (now - readySince < DELAY_MS) {
            return;
        }
        checked = true;
        if (UpdateCheck.noticeShown() && !UpdateCheck.latestVersion().equals(Config.updateSeen())) {
            queue.add(Kind.UPDATE);
        }
        if (!Config.welcomeSeen()) {
            queue.add(Kind.WELCOME);
        }
        if (!queue.isEmpty()) {
            show(queue.poll());
        }
    }

    void openUpdate() {
        if (UpdateCheck.available()) {
            show(Kind.UPDATE);
        }
    }

    void openClearCache() {
        show(Kind.CLEAR_CACHE);
    }

    void test(String notes, Kind... kinds) {
        test = true;
        testNotes = notes;
        queue.clear();
        queue.addAll(List.of(kinds));
        show(queue.poll());
    }

    private String version() {
        return test ? UpdateCheck.FAKE_VERSION : UpdateCheck.latestVersion();
    }

    private void show(Kind kind) {
        open = kind;
        openedAt = System.currentTimeMillis();
        box = null;
        rowsText = null;
        buttons.clear();
        bar.mouseReleased();
        bar.reset();
    }

    // Closing
    private void close() {
        if (!test) {
            if (open == Kind.UPDATE && UpdateCheck.available()) {
                Config.setUpdateSeen(UpdateCheck.latestVersion());
            } else if (open == Kind.WELCOME) {
                Config.setWelcomeSeen(true);
            }
        }
        show(queue.poll());
        if (open == null) {
            test = false;
        }
    }

    private void clearCache() {
        boolean real = !test;
        close();
        if (real) {
            RemoteCache.clearAllReporting();
        }
    }

    // Input
    boolean keyPressed(int keyCode) {
        if (open == null) {
            return false;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> close();
            case GLFW.GLFW_KEY_UP -> bar.wheel(1);
            case GLFW.GLFW_KEY_DOWN -> bar.wheel(-1);
            case GLFW.GLFW_KEY_PAGE_UP -> bar.wheel(5);
            case GLFW.GLFW_KEY_PAGE_DOWN -> bar.wheel(-5);
            default -> { }
        }
        return true;
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (open == null) {
            return false;
        }
        if (button != 0 || box == null) {
            return true;
        }
        if (!box.contains(mouseX, mouseY)) {
            if (System.currentTimeMillis() - openedAt >= CLICK_GUARD_MS) {
                close();
            }
            return true;
        }
        if (bar.mouseClicked(mouseX, mouseY)) {
            return true;
        }
        for (GlassButton each : List.copyOf(buttons)) {
            if (each.mouseClicked(mouseX, mouseY, 0)) {
                return true;
            }
        }
        return true;
    }

    boolean mouseDragged(double mouseY) {
        bar.mouseDragged(mouseY);
        return open != null;
    }

    void mouseReleased() {
        bar.mouseReleased();
    }

    boolean mouseScrolled(double amount) {
        if (open == null) {
            return false;
        }
        bar.wheel(amount);
        return true;
    }

    // Rendering
    void render(GuiGraphics g, Font font, int screenW, int screenH, int mouseX, int mouseY) {
        check();
        if (open == null) {
            return;
        }
        Kind kind = open;
        boolean update = kind == Kind.UPDATE;
        int w = Math.min(kind.width, screenW - 8);
        int inset = update ? BOX_PAD : 0;
        int bodyW = w - PAD * 2 - inset * 2 - Scrollbar.WIDTH - 2;
        wrap(font, bodyW);
        int contentH = rows.stream().mapToInt(Row::height).sum();

        // Sizes
        int headH = LINE_H + (update ? LINE_H + 2 : 2);
        boolean signed = kind == Kind.WELCOME;
        int signH = signed ? LINE_H + 4 : 0;
        int fixedH = PAD + headH + inset * 2 + signH + SECTION_GAP + BUTTON_H + PAD;
        int bodyH = bodyHeight(contentH, fixedH, screenH);
        int h = fixedH + bodyH;
        int x = (screenW - w) / 2;
        int y = Math.max(2, (screenH - h) / 2);
        long age = System.currentTimeMillis() - openedAt;
        float alpha = 1f;
        if (Config.ANIM_ENABLED.get()) {
            float f = Mth.clamp(age / (float) SLIDE_MS, 0f, 1f);
            y += Math.round((1f - f) * (1f - f) * (1f - f) * SLIDE_PX);
            alpha = Math.min(1f, f * 1.6f);
        }
        box = new MenuTour.Rect(x, y, w, h);

        // Frame
        g.pose().pushPose();
        g.pose().translate(0f, 0f, Z);
        g.setColor(1f, 1f, 1f, alpha);
        g.fill(0, 0, screenW, screenH, DIM);
        TextProbe.occlude(0, 0, screenW, screenH, g.pose().last().pose());
        if (update) {
            GlassDropdown.panel(g, x + 1, y + 1, w - 2, h - 2, UpdateGlow.EDGE);
        } else if (kind == Kind.WELCOME) {
            ThankYouPanel.render(g, x + 1, y + 1, w - 2, h - 2, age);
        } else {
            MenuTour.box(g, x, y, w, h, kind.edge);
        }

        // Heading
        int left = x + PAD;
        int cursor = y + PAD;
        String titleKey = KEY + kind.key + ".title";
        Component title = update
                ? Component.translatable(titleKey, version())
                : Component.translatable(titleKey);
        text(g, font, title.getVisualOrderText(), titleKey, left, cursor, GlassSkin.headingColor());
        if (update) {
            text(g, font, Component.translatable(KEY + "update.installed", installed()).getVisualOrderText(),
                    KEY + "update.installed", left, cursor + LINE_H, GlassSkin.bodyTextColor());
        }
        cursor += headH;

        // Body
        if (update) {
            g.fill(left, cursor, x + w - PAD, cursor + bodyH + inset * 2, GlassSkin.cardColor(false));
            GlassSkin.outline(g, left, cursor, w - PAD * 2, bodyH + inset * 2, GlassSkin.cardBorder(false));
            cursor += inset;
        }
        bar.bounds(x + w - PAD - inset - Scrollbar.WIDTH, cursor, bodyH);
        bar.content(contentH);
        int rowY = cursor - bar.offset();
        g.enableScissor(left, cursor, x + w - PAD, cursor + bodyH);
        for (Row row : rows) {
            if (row.text() != null && rowY + row.height() > cursor && rowY < cursor + bodyH) {
                int rowX = left + inset + row.indent();
                if (row.bullet()) {
                    g.fill(rowX - 6, rowY + 3, rowX - 4, rowY + 5, GlassSkin.bodyTextColor());
                }
                FormattedCharSequence line = update && row.heading()
                        ? UpdateGlow.tint(font, row.text(), rowX, rowY, this::glowAt) : row.text();
                text(g, font, line, update ? null : bodyKey(kind), rowX, rowY, row.color());
            }
            rowY += row.height();
        }
        g.disableScissor();
        bar.fades(g, left, x + w - PAD - left);
        bar.render(g, mouseX, mouseY);
        cursor += bodyH + inset;

        // Sign-off
        if (signed) {
            FormattedCharSequence name = Component.translatable(KEY + "welcome.signed").getVisualOrderText();
            text(g, font, name, KEY + "welcome.signed", x + w - PAD - font.width(name), cursor + 4,
                    GlassSkin.titleTextColor());
        }

        // Buttons
        placeButtons(font);
        for (GlassButton each : buttons) {
            each.render(g, mouseX, mouseY, 0f);
            g.setColor(1f, 1f, 1f, alpha);
        }
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    private static void text(GuiGraphics g, Font font, FormattedCharSequence line, String key, int x, int y,
            int color) {
        if (key != null) {
            TextProbe.recordAs(font, key, line, x, y, g.pose().last().pose());
        }
        g.drawString(font, line, x, y, color, GlassSkin.shadow());
    }

    // Layout
    static int bodyHeight(int contentH, int fixedH, int screenH) {
        return Math.max(BODY_MIN, Math.min(contentH, Math.min(BODY_MAX, screenH - 8 - fixedH)));
    }

    private void placeButtons(Font font) {
        if (buttons.isEmpty() && open == Kind.CLEAR_CACHE) {
            buttons.add(button(font, "clearCache.confirm", this::clearCache).style(GlassButton.Style.DANGER));
            buttons.add(button(font, "clearCache.cancel", this::close));
        } else if (buttons.isEmpty()) {
            buttons.add(button(font, "ok", this::close).style(GlassButton.Style.ACCENT));
            if (open == Kind.UPDATE) {
                buttons.add(link(font, "modrinth", UpdateCheck.pageUrl()));
                buttons.add(link(font, "curseforge", Links.CURSEFORGE));
            }
        }
        int footY = box.y() + box.h() - PAD - BUTTON_H;
        GlassButton main = buttons.getFirst();
        main.setPosition(box.x() + box.w() - PAD - main.getWidth(), footY);
        boolean links = open == Kind.UPDATE;
        int otherX = box.x() + PAD + (links ? BOX_PAD - LINK_PAD : 0);
        for (GlassButton other : buttons.subList(1, buttons.size())) {
            other.setPosition(otherX, footY);
            otherX += other.getWidth() + (links ? LINK_GAP : BUTTON_GAP);
        }
    }

    private static GlassButton button(Font font, String key, Runnable action) {
        Component label = Component.translatable(KEY + key);
        return GlassButton.of(label, b -> action.run())
                .size(Math.max(34, font.width(label) + 14), BUTTON_H)
                .build();
    }

    private GlassButton link(Font font, String key, String url) {
        Component label = Component.translatable(KEY + key);
        return GlassButton.of(label, b -> Util.getPlatform().openUri(url))
                .size(font.width(label) + LINK_PAD * 2, BUTTON_H)
                .build()
                .textOnly(this::glowAt);
    }

    // Body text
    private static String bodyKey(Kind kind) {
        boolean stays = kind == Kind.CLEAR_CACHE
                && !(Config.fetchOnlineBanners() && Config.fetchOnlineBoxTextures());
        return KEY + kind.key + (stays ? ".body.downloadsOff" : ".body");
    }

    private void wrap(Font font, int width) {
        String text = open == Kind.UPDATE ? (test ? testNotes : UpdateCheck.changelog())
                : Language.getInstance().getOrDefault(bodyKey(open));
        if (text.isBlank()) {
            text = Language.getInstance().getOrDefault(KEY + "update.noChangelog");
        }
        if (text.equals(rowsText) && width == rowsWidth) {
            return;
        }
        rowsText = text;
        rowsWidth = width;
        List<Row> out = new ArrayList<>();
        for (PopupText.Line line : PopupText.parse(text)) {
            if (line.style() == PopupText.Style.GAP) {
                out.add(new Row(null, 0, 0, false, false, GAP_H));
                continue;
            }
            boolean bullet = line.style() == PopupText.Style.BULLET;
            int indent = bullet ? BULLET_INDENT : 0;
            boolean heading = line.style() == PopupText.Style.HEADING;
            int color = heading && open != Kind.UPDATE ? GlassSkin.accent() : GlassSkin.titleTextColor();
            boolean first = true;
            for (FormattedCharSequence part : font.split(Component.literal(line.text()), width - indent)) {
                out.add(new Row(part, indent, color, heading, bullet && first, LINE_H));
                first = false;
            }
        }
        rows = out;
    }

    private int glowAt(int px, int py) {
        return UpdateGlow.over(box.x() + 1, box.y() + 1, box.w() - 2, box.h() - 2).applyAsInt(px, py);
    }

    private static String installed() {
        return ModList.get().getModContainerById(ReTabbed.MODID)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("?");
    }
}
