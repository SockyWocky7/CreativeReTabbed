package com.sockywocky.creativeretabbed.client;

import java.io.IOException;

import org.lwjgl.glfw.GLFW;

import com.sockywocky.creativeretabbed.client.Presets.PresetData;
import com.sockywocky.creativeretabbed.client.Presets.PresetRef;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PresetEditScreen extends Screen {

    // Constants
    private static final int PAD = MenuLayout.SPACE_WIDE;
    private static final int HEADER_H = 8 + MenuLayout.SPACE_WIDE;
    private static final int FOOTER_GAP = MenuLayout.GAP + 1;

    // State
    private final PresetRef ref;

    private int chromeX;
    private int chromeY;
    private int chromeW;
    private int chromeH;
    private int headerY;
    private int dividerY;

    // Construction
    public PresetEditScreen(PresetRef ref) {
        super(Component.literal(ref.name()));
        this.ref = ref;
    }

    // Layout and widgets
    @Override
    protected void init() {
        int panelW = MenuLayout.panelWidth(this.width);
        int panelX = MenuLayout.panelX(this.width);
        boolean canSave = !ref.builtin() || DevMode.isUnlocked();
        boolean canDelete = !ref.builtin();
        int actions = 2 + (canSave ? 1 : 0) + (canDelete ? 1 : 0);

        chromeW = panelW + PAD * 2;
        chromeH = PAD * 2 + HEADER_H + actions * (MenuLayout.ROW_H + MenuLayout.GAP)
                + FOOTER_GAP + MenuLayout.ROW_H;
        chromeX = panelX - PAD;
        chromeY = (this.height - chromeH) / 2;
        headerY = chromeY + PAD;

        int y = headerY + HEADER_H;
        y = action(y, panelX, panelW, "creativeretabbed.colors.presets.apply", this::apply,
                GlassButton.Style.BOX);
        y = action(y, panelX, panelW, "creativeretabbed.colors.presets.export", this::exportPreset,
                GlassButton.Style.BOX);
        if (canSave) {
            y = action(y, panelX, panelW, "creativeretabbed.colors.presets.saveCurrent", this::saveCurrent,
                    GlassButton.Style.BOX);
        }
        if (canDelete) {
            y = action(y, panelX, panelW, "creativeretabbed.colors.presets.delete", this::confirmDelete,
                    GlassButton.Style.DANGER);
        }

        dividerY = y;
        addRenderableWidget(new GlassButton(panelX, y + FOOTER_GAP, panelW, MenuLayout.ROW_H,
                Component.translatable("gui.done"), b -> onClose()).style(GlassButton.Style.ACCENT));
    }

    // Action rows
    private int action(int y, int x, int width, String key, Runnable onPress, GlassButton.Style style) {
        addRenderableWidget(new GlassButton(x, y, width, MenuLayout.ROW_H, Component.translatable(key),
                b -> onPress.run()).style(style));
        return MenuLayout.nextRow(y);
    }

    // Preset operations
    private void apply() {
        PresetsScreen.apply(ref, () -> this);
    }

    private void saveCurrent() {
        try {
            if (ref.builtin()) {
                Presets.overwriteBuiltin(ref.ref(), Presets.captureCurrent(ref.name()));
            } else {
                Presets.overwrite(ref.ref(), Presets.captureCurrent(ref.name()));
            }
            Feedback.applied(Component.translatable("creativeretabbed.colors.presets.saveCurrent.success"));
        } catch (Presets.DevWriteException e) {
            Feedback.error(Component.translatable("creativeretabbed.devmode.writeFailed", e.getMessage()));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to save preset {}", ref.ref(), e);
            Feedback.error(Component.translatable("creativeretabbed.colors.presets.save.failed"));
        }
    }

    private void exportPreset() {
        PresetData data = Presets.load(ref.ref());
        if (data == null) {
            return;
        }
        Presets.chooseExportFile(Presets.suggestedFileName(ref.name())).ifPresent(path -> {
            try {
                Presets.exportToFile(path, data);
                Feedback.info(Component.translatable("creativeretabbed.colors.presets.export.success"));
            } catch (IOException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to export preset {}", ref.ref(), e);
                Feedback.error(Component.translatable("creativeretabbed.colors.presets.export.failed", e.getMessage()));
            }
        });
    }

    private void confirmDelete() {
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                if (!Presets.delete(ref.ref())) {
                    Feedback.error(Component.translatable("creativeretabbed.bannerStudio.saveFailed"));
                    this.minecraft.setScreen(this);
                    return;
                }
                Feedback.removed(Component.translatable("creativeretabbed.colors.presets.deleted"));
                onClose();
            } else {
                this.minecraft.setScreen(this);
            }
        }, Component.translatable("creativeretabbed.colors.presets.delete.title"),
                Component.translatable("creativeretabbed.colors.presets.delete.message", ref.name())));
    }

    // Undoing an applied preset
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_Z && Screen.hasControlDown() && !Screen.hasShiftDown()) {
            if (SetupHistory.undo()) {
                Feedback.applied(Component.translatable("creativeretabbed.colors.undone"));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        GlassSkin.panel(g, chromeX, chromeY, chromeW, chromeH);
        GlassSkin.header(g, this.font, this.title, chromeX + PAD, headerY, chromeW - PAD * 2, 1f);
        GlassSkin.divider(g, chromeX + PAD, dividerY, chromeW - PAD * 2, 1f);
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }
}
