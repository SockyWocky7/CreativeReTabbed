package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class TextEditScreen extends Screen {

    // Constants
    private static final int PLACEHOLDER_LIMIT = 4096;
    private static final int KEY_ROW_H = 12;

    // State
    private final List<String> keys;

    private int index;
    private MultiLineEditBox editor;

    // Construction
    public TextEditScreen(List<String> keys, int index) {
        super(Component.translatable("creativeretabbed.textEditor.title"));
        this.keys = keys;
        this.index = Math.max(0, Math.min(index, keys.size() - 1));
    }

    // Lookup
    private String key() {
        return keys.get(index);
    }

    // Widgets
    @Override
    protected void init() {
        int panelW = MenuLayout.panelWidth(this.width);
        int panelX = MenuLayout.panelX(this.width);
        int buttonsY = MenuLayout.doneY(this.height);
        int editorY = MenuLayout.ROW_1 + KEY_ROW_H * 2 + MenuLayout.GAP;
        int editorH = Math.max(3 * this.font.lineHeight + 8, buttonsY - MenuLayout.GAP * 2 - editorY);

        if (keys.size() > 1) {
            Component previous = Component.translatable("spectatorMenu.previous_page");
            addRenderableWidget(new ToolIconButton(panelX - MenuLayout.ROW_H - MenuLayout.GAP, MenuLayout.ROW_1 - 4,
                    MenuLayout.ROW_H, ToolGlyph.LEFT, previous, b -> step(-1)).tooltip(previous));
            Component next = Component.translatable("spectatorMenu.next_page");
            addRenderableWidget(new ToolIconButton(panelX + panelW + MenuLayout.GAP, MenuLayout.ROW_1 - 4,
                    MenuLayout.ROW_H, ToolGlyph.RIGHT, next, b -> step(1)).tooltip(next));
        }

        editor = new MultiLineEditBox(this.font, panelX, editorY, panelW, editorH,
                Component.translatable("creativeretabbed.textEditor.placeholder"),
                Component.translatable("creativeretabbed.textEditor.title"));
        editor.setCharacterLimit(PLACEHOLDER_LIMIT);
        editor.setValue(LangEditor.current(key()));
        addRenderableWidget(editor);
        setInitialFocus(editor);

        int third = MenuLayout.split(panelW, 3);
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.textEditor.save"),
                        b -> save()).accent()
                .bounds(panelX, buttonsY, third, MenuLayout.ROW_H).build());
        Button revert = GlassButton.of(Component.translatable("creativeretabbed.textEditor.revert"),
                        b -> revert())
                .bounds(MenuLayout.splitX(panelX, panelW, 3, 1), buttonsY, third, MenuLayout.ROW_H).build();
        revert.active = LangEditor.isEdited(key());
        addRenderableWidget(revert);
        addRenderableWidget(GlassButton.of(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(MenuLayout.splitX(panelX, panelW, 3, 2), buttonsY, third, MenuLayout.ROW_H).build());
    }

    // Paging
    private void step(int delta) {
        index = Math.floorMod(index + delta, keys.size());
        rebuildWidgets();
    }

    // Saving and reverting
    private void save() {
        try {
            LangEditor.Result result = LangEditor.set(key(), editor.getValue());
            Feedback.info(Component.translatable(result.target() == LangEditor.Target.SOURCE
                            ? "creativeretabbed.textEditor.savedToSource"
                            : "creativeretabbed.textEditor.savedToOverride",
                    result.file().getFileName().toString()));
            onClose();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not save text for {}", key(), e);
            Feedback.error(Component.translatable("creativeretabbed.textEditor.saveFailed",
                    String.valueOf(e.getMessage())));
        }
    }

    private void revert() {
        try {
            LangEditor.revert(key());
            Feedback.applied(Component.translatable("creativeretabbed.textEditor.reverted"));
            onClose();
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not revert text for {}", key(), e);
            Feedback.error(Component.translatable("creativeretabbed.textEditor.saveFailed",
                    String.valueOf(e.getMessage())));
        }
    }

    // Input
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_S && hasControlDown()) {
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }

    @Override
    public void removed() {
        TextEditorOverlay.doneEditing();
        super.removed();
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int panelW = MenuLayout.panelWidth(this.width);
        int panelX = MenuLayout.panelX(this.width);
        GlassSkin.panel(g, panelX - MenuLayout.GAP * 2, MenuLayout.TITLE_Y - MenuLayout.GAP * 2,
                panelW + MenuLayout.GAP * 4,
                MenuLayout.doneY(this.height) + MenuLayout.ROW_H + MenuLayout.GAP * 2 - MenuLayout.TITLE_Y
                        + MenuLayout.GAP * 2);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int panelX = MenuLayout.panelX(this.width);
        int panelW = MenuLayout.panelWidth(this.width);

        g.drawCenteredString(this.font, this.title, this.width / 2, MenuLayout.TITLE_Y, GlassSkin.titleTextColor());

        String counter = keys.size() > 1 ? (index + 1) + "/" + keys.size() + "  " : "";
        g.drawString(this.font, counter + trim(key(), panelW - this.font.width(counter)),
                panelX, MenuLayout.ROW_1, GlassSkin.headingColor(), GlassSkin.shadow());

        g.drawString(this.font, trim(destination(), panelW), panelX, MenuLayout.ROW_1 + KEY_ROW_H,
                GlassSkin.mutedTextColor(), GlassSkin.shadow());
    }

    // Helpers
    private String destination() {
        Path source = LangEditor.owned(key()) ? LangEditor.sourceFile() : null;
        if (source != null) {
            return translated("creativeretabbed.textEditor.targetSource", source.getFileName().toString());
        }
        return translated("creativeretabbed.textEditor.targetOverride", LangEditor.languageCode() + ".json");
    }

    private static String translated(String key, Object arg) {
        return Component.translatable(key, arg).getString();
    }

    private String trim(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        return this.font.plainSubstrByWidth(text, Math.max(8, maxWidth - this.font.width("..."))) + "...";
    }
}
