package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Links;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class BugReportScreen extends Screen {

    // Constants

    private static final int LINE_H = 11;
    private static final int PARAGRAPH_GAP = 6;

    // State
    private final List<Line> lines = new ArrayList<>();
    private int panelW = MenuLayout.PANEL_W;
    private int textTop;

    // Construction
    public BugReportScreen() {
        super(Component.translatable("creativeretabbed.bugreport.title"));
    }

    // Layout and widgets
    @Override
    protected void init() {
        panelW = MenuLayout.panelWidth(this.width);
        int panelX = MenuLayout.panelX(this.width);
        int textW = panelW - 20;

        lines.clear();
        addParagraph(Component.translatable("creativeretabbed.bugreport.heading").withStyle(ChatFormatting.BOLD),
                textW, 0xFFFFFFFF);
        addGap();
        addParagraph(Component.translatable("creativeretabbed.bugreport.log"), textW, 0xFFAAAAAA);
        addParagraph(Component.translatable("creativeretabbed.bugreport.upload"), textW, 0xFFAAAAAA);
        addParagraph(Component.translatable("creativeretabbed.bugreport.account"), textW, 0xFFAAAAAA);
        addParagraph(Component.translatable("creativeretabbed.bugreport.diagnostics"), textW, 0xFFAAAAAA);
        addGap();
        addParagraph(Component.translatable("creativeretabbed.bugreport.thanks"), textW, MenuSkin.accent(0xFF55FF55));

        int copyRowY = MenuLayout.doneY(this.height) - MenuLayout.ROW_H - MenuLayout.GAP;
        int linkRowY = copyRowY - MenuLayout.ROW_H - MenuLayout.GAP;
        int blockH = lines.size() * LINE_H;
        int available = linkRowY - MenuLayout.GAP - MenuLayout.ROW_1;
        textTop = MenuLayout.ROW_1 + Math.max(0, (available - blockH) / 2);

        int half = MenuLayout.split(panelW, 2);
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.bugreport.openMclogs"),
                        b -> openLink(Links.MCLOGS))
                .bounds(panelX, linkRowY, half, MenuLayout.ROW_H).build());
        addRenderableWidget(GlassButton.of(Component.translatable("creativeretabbed.bugreport.openIssues"),
                        b -> openLink(Links.ISSUES))
                .bounds(panelX + panelW - half, linkRowY, half, MenuLayout.ROW_H).build());
        Button copy = GlassButton.of(Component.translatable("creativeretabbed.bugreport.copy"),
                        b -> copyDiagnostics())
                .bounds(panelX, copyRowY, panelW, MenuLayout.ROW_H).build();
        copy.setTooltip(Tooltip.create(Component.translatable("creativeretabbed.bugreport.copy.tooltip")));
        addRenderableWidget(copy);
        addRenderableWidget(GlassButton.of(Component.translatable("gui.done"), b -> onClose()).accent()
                .bounds(panelX, MenuLayout.doneY(this.height), panelW, MenuLayout.ROW_H).build());
    }

    // Actions
    private void copyDiagnostics() {
        Diagnostics.copyToClipboard();
        Feedback.info(Component.translatable("creativeretabbed.bugreport.copied"));
    }

    // Text lines
    private void addParagraph(Component text, int width, int color) {
        for (FormattedCharSequence line : this.font.split(text, width)) {
            lines.add(new Line(line, color));
        }
    }

    private void addGap() {
        lines.add(new Line(null, 0));
    }

    // Links
    private void openLink(String url) {
        this.minecraft.setScreen(new ConfirmLinkScreen(confirmed -> {
            if (confirmed) {
                Util.getPlatform().openUri(url);
            }
            this.minecraft.setScreen(this);
        }, url, true));
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        float scale = 1.6f;
        g.pose().pushPose();
        g.pose().scale(scale, scale, scale);
        g.drawCenteredString(this.font, this.title, Math.round(this.width / 2 / scale),
                Math.round(MenuLayout.TITLE_Y / scale), 0xFFFFFFFF);
        g.pose().popPose();

        int y = textTop;
        for (Line line : lines) {
            if (line.text() != null) {
                g.drawString(this.font, line.text(), this.width / 2 - this.font.width(line.text()) / 2, y, line.color());
                y += LINE_H;
            } else {
                y += PARAGRAPH_GAP;
            }
        }
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }

    // Helpers
    private record Line(FormattedCharSequence text, int color) {}
}
