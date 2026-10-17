package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

public class DevCodeScreen extends Screen {

    // State
    private EditBox codeBox;
    private Button okButton;
    private boolean checking;

    // Construction
    public DevCodeScreen() {
        super(Component.translatable("creativeretabbed.devmode.title"));
    }

    // Building the widgets
    @Override
    protected void init() {
        int panelW = MenuLayout.panelWidth(this.width);
        int panelX = MenuLayout.panelX(this.width);
        int boxY = this.height / 2 - 24;

        codeBox = new EditBox(this.font, panelX, boxY, panelW, MenuLayout.ROW_H, Component.empty());
        codeBox.setMaxLength(32);
        codeBox.setFilter(s -> s.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == ' '));
        codeBox.setResponder(s -> okButton.active = !s.isEmpty() && !checking);
        addRenderableWidget(codeBox);
        setInitialFocus(codeBox);

        int buttonY = MenuLayout.nextRow(boxY);
        int half = MenuLayout.split(panelW, 2);
        okButton = addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.colors.ok"), b -> confirm()).accent()
                .bounds(panelX, buttonY, half, MenuLayout.ROW_H).build());
        okButton.active = false;
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.colors.cancel"), b -> onClose())
                .bounds(MenuLayout.splitX(panelX, panelW, 2, 1), buttonY, half, MenuLayout.ROW_H).build());
    }

    // Confirming the code
    private void confirm() {
        String code = codeBox.getValue().trim();
        if (DevMode.isLockedOut()) {
            return;
        }
        if (code.isEmpty()) {
            return;
        }
        if (checking) {
            return;
        }
        checking = true;
        okButton.active = false;
        DevMode.checkCode(code).thenAccept(correct -> {
            checking = false;
            if (this.minecraft.screen != this) {
                return;
            }
            if (correct) {
                ScreenNav.back();
                Feedback.info(Component.translatable("creativeretabbed.devmode.activated"));
            } else {
                codeBox.setValue("");
                okButton.active = false;
                Feedback.error(Component.translatable("creativeretabbed.devmode.wrongCode"));
            }
        });
    }

    // Input
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && okButton.active) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 54, 0xFFFFFFFF);
        boolean lockedOut = DevMode.isLockedOut();
        codeBox.active = !lockedOut;
        if (lockedOut) {
            long seconds = (DevMode.lockoutRemainingMillis() + 999) / 1000;
            g.drawCenteredString(this.font,
                    Component.translatable("creativeretabbed.devmode.lockedout", seconds),
                    this.width / 2, this.height / 2 - 40, 0xFFFF5555);
            okButton.active = false;
        } else {
            okButton.active = !codeBox.getValue().isEmpty();
            if (!DevMode.isAuthorizedUser()) {
                g.drawCenteredString(this.font, Component.translatable("creativeretabbed.devmode.unauthorized"),
                        this.width / 2, this.height / 2 - 40, 0xFFFF5555);
            }
        }
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }
}
