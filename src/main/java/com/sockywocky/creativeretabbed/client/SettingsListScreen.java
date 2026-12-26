package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class SettingsListScreen extends Screen {

    // Layout constants
    private static final int OUTER = MenuLayout.SPACE_WIDE;
    private static final int HEADER_H = 32;
    private static final int FOOTER_H = MenuLayout.ROW_H + MenuLayout.SPACE_WIDE + MenuLayout.GAP;
    private static final int ROW_H = 20;
    private static final int ROW_GAP = MenuLayout.SPACE;
    private static final int BOX_H = 16;
    private static final int REMOVE_W = 16;
    private static final int BUTTON_H = 18;
    private static final int SCROLLBAR_W = 4;
    private static final int PANEL_MAX_W = 520;

    // State
    private final SettingsCatalog.Option option;
    private final List<EntryBox> entries = new ArrayList<>();
    private final Scrollbar bar = new Scrollbar();

    private int panelX;
    private int panelW;
    private int panelY;
    private int panelH;
    private int listTop;
    private int listBottom;
    private List<FormattedCharSequence> description = List.of();
    private boolean initialized;

    // Construction
    public SettingsListScreen(SettingsCatalog.Option option) {
        super(option.title());
        this.option = option;
    }

    // Layout
    @Override
    protected void init() {
        List<String> existing = initialized ? values() : SettingsCatalog.listValue(option);
        initialized = true;
        entries.clear();

        panelW = Math.min(PANEL_MAX_W, this.width - OUTER * 2);
        panelX = (this.width - panelW) / 2;
        panelY = OUTER;
        panelH = this.height - OUTER * 2;
        description = this.font.split(option.description(), panelW - OUTER * 2);
        listTop = panelY + HEADER_H - 3 + Math.min(2, description.size()) * 10;
        listBottom = panelY + panelH - FOOTER_H;
        bar.bounds(panelX + panelW - 1 - SCROLLBAR_W, listTop, listBottom - listTop);

        for (String value : existing) {
            entries.add(addEntry(value));
        }
        clampScroll();
    }

    // Entries
    private EntryBox addEntry(String value) {
        EntryBox box = new EntryBox(value);
        addWidget(box);
        return box;
    }

    private List<String> values() {
        List<String> out = new ArrayList<>(entries.size());
        for (EntryBox box : entries) {
            out.add(box.getValue());
        }
        return out;
    }

    private int rowWidth() {
        return panelW - OUTER * 2 - SCROLLBAR_W;
    }

    private double contentHeight() {
        return ScrollEdge.PAD + entries.size() * (ROW_H + ROW_GAP) + BOX_H + ScrollEdge.PAD;
    }

    private int rowY(int index, int offset) {
        return listTop + ScrollEdge.PAD + index * (ROW_H + ROW_GAP) - offset;
    }

    private void clampScroll() {
        bar.content(contentHeight());
    }

    private boolean valid() {
        for (EntryBox box : entries) {
            if (!box.valid) {
                return false;
            }
        }
        return true;
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        MenuSkin.contrastArea(g, panelX + 1, panelY + 1, panelW - 2, panelH - 2);
        frame(g, panelX, panelY, panelW, panelH, 0xFF000000);

        g.drawString(this.font, this.title, panelX + OUTER, panelY + OUTER, titleColor(), shadow());
        int descY = panelY + 20;
        for (int i = 0; i < Math.min(2, description.size()); i++) {
            g.drawString(this.font, description.get(i), panelX + OUTER, descY, bodyColor(), shadow());
            descY += 10;
        }
        ScrollEdge.rule(g, panelX + 1, listTop - 1, panelW - 2);
        ScrollEdge.rule(g, panelX + 1, listBottom, panelW - 2);

        bar.content(contentHeight());
        int offset = bar.offset();
        g.enableScissor(panelX + 1, listTop, panelX + panelW - 1, listBottom);
        int width = rowWidth();
        int x = panelX + OUTER;
        for (int i = 0; i < entries.size(); i++) {
            int y = rowY(i, offset);
            EntryBox box = entries.get(i);
            if (y + ROW_H < listTop - 4 || y > listBottom + 4) {
                box.visible = false;
                continue;
            }
            box.visible = true;
            box.frameX = x;
            box.frameY = y + (ROW_H - BOX_H) / 2;
            box.setX(x + 4);
            box.setY(box.frameY + (BOX_H - 8) / 2);
            box.setWidth(width - REMOVE_W - 6 - 8);
            box.render(g, mouseX, mouseY, partialTick);

            int removeX = x + width - REMOVE_W;
            boolean hovered = hover(mouseX, mouseY, removeX, box.frameY, REMOVE_W, BOX_H)
                    && mouseY >= listTop && mouseY < listBottom;
            widgetBox(g, removeX, box.frameY, REMOVE_W, BOX_H, hovered);
            if (hovered) {
                frame(g, removeX, box.frameY, REMOVE_W, BOX_H, 0xFFD85B5B);
            }
            cross(g, removeX + 5, box.frameY + 5, hovered ? 0xFFFF8080 : titleColor());
        }

        int addY = rowY(entries.size(), offset);
        boolean addHovered = hover(mouseX, mouseY, x, addY, width, BOX_H)
                && mouseY >= listTop && mouseY < listBottom;
        widgetBox(g, x, addY, width, BOX_H, addHovered);
        Component add = Component.translatable("creativeretabbed.settings.list.add");
        g.drawString(this.font, add, x + (width - this.font.width(add)) / 2, addY + 4,
                titleColor(), shadow());
        g.disableScissor();

        bar.fades(g, panelX + 1, panelW - 2);
        bar.render(g, mouseX, mouseY);

        int buttonW = (panelW - OUTER * 3) / 2;
        int buttonY = panelY + panelH - BUTTON_H - OUTER;
        boolean saveHovered = hover(mouseX, mouseY, panelX + OUTER, buttonY, buttonW, BUTTON_H);
        if (valid()) {
            GlassSkin.accentBox(g, panelX + OUTER, buttonY, buttonW, BUTTON_H, saveHovered, 1f);
        } else {
            GlassSkin.disabledBox(g, panelX + OUTER, buttonY, buttonW, BUTTON_H, 1f);
        }
        Component save = CommonComponents.GUI_DONE;
        int saveColor = !valid() ? GlassSkin.disabledTextColor() : saveHovered ? 0xFFFFFFA0 : 0xFFFFFFFF;
        g.drawString(this.font, save, panelX + OUTER + (buttonW - this.font.width(save)) / 2, buttonY + 5,
                saveColor, shadow());

        int cancelX = panelX + panelW - OUTER - buttonW;
        boolean cancelHovered = hover(mouseX, mouseY, cancelX, buttonY, buttonW, BUTTON_H);
        widgetBox(g, cancelX, buttonY, buttonW, BUTTON_H, cancelHovered);
        Component cancel = CommonComponents.GUI_CANCEL;
        g.drawString(this.font, cancel, cancelX + (buttonW - this.font.width(cancel)) / 2, buttonY + 5,
                titleColor(), shadow());

        for (Renderable renderable : this.renderables) {
            renderable.render(g, mouseX, mouseY, partialTick);
        }
    }

    // Input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (bar.mouseClicked(mouseX, mouseY)) {
            setFocused(null);
            return true;
        }
        // Footer buttons
        int buttonW = (panelW - OUTER * 3) / 2;
        int buttonY = panelY + panelH - BUTTON_H - OUTER;
        if (hover(mouseX, mouseY, panelX + OUTER, buttonY, buttonW, BUTTON_H)) {
            if (valid()) {
                Feedback.click();
                SettingsCatalog.apply(option, values());
                back();
            } else {
                Feedback.click();
            }
            return true;
        }
        if (hover(mouseX, mouseY, panelX + panelW - OUTER - buttonW, buttonY, buttonW, BUTTON_H)) {
            Feedback.click();
            back();
            return true;
        }
        // Remove and add rows
        if (mouseY >= listTop && mouseY < listBottom) {
            int offset = bar.displayed();
            int width = rowWidth();
            int x = panelX + OUTER;
            for (int i = 0; i < entries.size(); i++) {
                int y = rowY(i, offset) + (ROW_H - BOX_H) / 2;
                if (hover(mouseX, mouseY, x + width - REMOVE_W, y, REMOVE_W, BOX_H)) {
                    Feedback.click();
                    removeWidget(entries.remove(i));
                    clampScroll();
                    return true;
                }
            }
            int addY = rowY(entries.size(), offset);
            if (hover(mouseX, mouseY, x, addY, width, BOX_H)) {
                Feedback.click();
                EntryBox box = addEntry(SettingsCatalog.newElement(option));
                entries.add(box);
                setFocused(box);
                box.setFocused(true);
                bar.content(contentHeight());
                bar.setTarget(bar.max());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= listTop && mouseY < listBottom) {
            return bar.wheel(scrollY);
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (bar.mouseDragged(mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        bar.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }


    // Navigation
    private void back() {
        ScreenNav.back();
    }

    @Override
    public void onClose() {
        back();
    }

    // Drawing helpers
    private static boolean hover(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void frame(GuiGraphics g, int x, int y, int width, int height, int color) {
        g.fill(x, y, x + width, y + 1, color);
        g.fill(x, y + height - 1, x + width, y + height, color);
        g.fill(x, y + 1, x + 1, y + height - 1, color);
        g.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static void cross(GuiGraphics g, int x, int y, int color) {
        ToolGlyph.CROSS.draw(g, x, y, color, shadow());
    }

    private static boolean shadow() {
        return GlassSkin.shadow();
    }

    private static void widgetBox(GuiGraphics g, int x, int y, int width, int height, boolean hovered) {
        GlassSkin.widgetBox(g, x, y, width, height, hovered);
    }

    // Colors
    private static int accent() {
        return GlassSkin.accent();
    }

    private static int titleColor() {
        return GlassSkin.titleTextColor();
    }

    private static int bodyColor() {
        return GlassSkin.bodyTextColor();
    }

    // Text entry row
    private final class EntryBox extends EditBox {
        private boolean valid;
        int frameX;
        int frameY;

        EntryBox(String value) {
            super(SettingsListScreen.this.font, 0, 0, 80, BOX_H, Component.empty());
            setBordered(false);
            setMaxLength(512);
            setValue(value);
            valid = SettingsCatalog.acceptsElement(option, value);
            setResponder(text -> valid = SettingsCatalog.acceptsElement(option, text));
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int width = getWidth() + 8;
            GlassSkin.textField(g, frameX, frameY, width, BOX_H, isFocused());
            if (!valid) {
                frame(g, frameX, frameY, width, BOX_H, 0xFFD85B5B);
            }
            setTextColor(valid ? titleColor() : 0xFFD85B5B);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }
    }
}
