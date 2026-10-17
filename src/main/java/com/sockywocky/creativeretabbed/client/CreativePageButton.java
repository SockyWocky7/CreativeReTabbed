package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;

public final class CreativePageButton extends AbstractButton {

    // Layout
    private static final int W = 10;
    private static final int H = 12;
    private static final int OFFSET_Y = 4;
    private static final int STOCK_OFFSET_Y = -50;
    // Textures
    private static final ResourceLocation FABRIC_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("fabric", "textures/gui/creative_buttons.png");
    private static final ResourceLocation BUNDLED_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("creativeretabbed", "textures/gui/fabric_creative_buttons.png");

    private static final int SHEET_W = 40;
    private static final int SHEET_H = 24;

    // Cached sheet and cursor state
    private static ResourceLocation texture;
    private static ResourceLocation packArt;
    private static boolean packResolved;
    private static byte[] roles;
    private static Object cursorOwner;
    private static long shownCursor;
    private static long handCursor = -1L;
    private static long blockedCursor = -1L;

    // Placement
    public static int titleLimitX(CreativeModeInventoryScreen screen) {
        return SectionRail.arrowsX(screen) - 2;
    }

    // Instance state
    private final CreativeModeInventoryScreen screen;
    private Tooltip tooltip;
    private final boolean next;
    private int tooltipPage = -1;
    private int tooltipCount = -1;

    // Construction
    private CreativePageButton(CreativeModeInventoryScreen screen, int x, int y, boolean next) {
        super(x, y, W, H, Component.translatable(next ? "spectatorMenu.next_page" : "spectatorMenu.previous_page"));
        this.screen = screen;
        this.next = next;
    }

    // Reset
    public static void invalidate() {
        texture = null;
        packArt = null;
        packResolved = false;
        roles = null;
    }

    // Texture selection
    private static ResourceLocation texture() {
        if (texture == null) {
            texture = modernFabricSheet() ? FABRIC_TEXTURE : BUNDLED_TEXTURE;
        }
        return texture;
    }

    static ResourceLocation packSheet() {
        return texture() == FABRIC_TEXTURE && PackArt.fromPack(FABRIC_TEXTURE) ? FABRIC_TEXTURE : null;
    }

    private static ResourceLocation packArt() {
        if (!packResolved) {
            packResolved = true;
            ResourceLocation sheet = packSheet();
            packArt = sheet != null ? sheet : PackArt.fromPack(BUNDLED_TEXTURE) ? BUNDLED_TEXTURE : null;
        }
        return packArt;
    }

    private static boolean modernFabricSheet() {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(FABRIC_TEXTURE);
        if (resource.isEmpty()) {
            return false;
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            int scale = Math.max(1, image.getWidth() / 256);
            for (int y = 0; y < H * scale && y < image.getHeight(); y++) {
                for (int x = SHEET_W * scale; x < (SHEET_W + 4) * scale && x < image.getWidth(); x++) {
                    if ((image.getPixelRGBA(x, y) >>> 24) != 0) {
                        return false;
                    }
                }
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    // Installing
    public static void install(ScreenEvent.Init.Post event, CreativeModeInventoryScreen screen) {
        releaseCursor();
        if (!Config.fabricPageArrows()) {
            return;
        }
        int stockY = screen.getGuiTop() + STOCK_OFFSET_Y;
        for (GuiEventListener listener : new ArrayList<>(event.getListenersList())) {
            if (listener instanceof Button button && button.getY() == stockY && isArrow(button)) {
                event.removeListener(button);
            }
        }
        if (pages(screen).size() <= 1) {
            return;
        }
        int x = screen.getGuiLeft() + SectionRail.arrowsX(screen);
        int y = screen.getGuiTop() + OFFSET_Y;
        event.addListener(new CreativePageButton(screen, x, y, false));
        event.addListener(new CreativePageButton(screen, x + W, y, true));
    }

    // Lookup
    private static boolean isArrow(Button button) {
        String label = button.getMessage().getString();
        return label.equals("<") || label.equals(">");
    }

    static IndexPanelSkin.Rect arrowRect(CreativeModeInventoryScreen screen, boolean next) {
        if (!Config.fabricPageArrows()) {
            int x = next ? screen.getGuiLeft() + screen.getXSize() - 20 : screen.getGuiLeft();
            return new IndexPanelSkin.Rect(x, screen.getGuiTop() + STOCK_OFFSET_Y, 20, 20);
        }
        return new IndexPanelSkin.Rect(screen.getGuiLeft() + SectionRail.arrowsX(screen) + (next ? W : 0),
                screen.getGuiTop() + OFFSET_Y, W, H);
    }

    static List<CreativeTabsScreenPage> pages(CreativeModeInventoryScreen screen) {
        return ((CreativeModeInventoryScreenAccessor) screen).getPages();
    }

    // Paging
    private int pageIndex() {
        return pages(screen).indexOf(screen.getCurrentPage());
    }

    private int target() {
        int index = pageIndex();
        return next ? index + 1 : index - 1;
    }

    // Input
    @Override
    public void onPress() {
        List<CreativeTabsScreenPage> pages = pages(screen);
        int target = target();
        if (target >= 0 && target < pages.size()) {
            screen.setCurrentPage(pages.get(target));
        }
    }

    // Rendering
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        List<CreativeTabsScreenPage> pages = pages(screen);
        int index = pageIndex();
        int target = target();
        this.active = target >= 0 && target < pages.size();
        refreshTooltip(index, pages.size());
        if (isHovered() && tooltip != null) {
            screen.setTooltipForNextRenderPass(tooltip, WhiteTooltip.positioner(getRectangle()), true);
        }
        updateCursor();

        int u = (this.active && isHovered() ? 20 : 0) + (next ? W : 0);
        int v = this.active ? 0 : H;
        ResourceLocation art = packArt();
        if (art == null && drawAdaptive(g, u, v)) {
            return;
        }
        g.blit(art != null ? art : texture(), getX(), getY(), u, v, W, H, 256, 256);
    }

    // Adaptive fallback drawing
    private boolean drawAdaptive(GuiGraphics g, int u, int v) {
        MenuPixels.Palette colors = MenuPixels.palette();
        if (MenuPixels.stock(colors)) {
            return false;
        }
        byte[] roles = roles();
        if (roles == null) {
            return false;
        }
        int[] shades = {
                0,
                colors.shadow(),
                MenuSkin.mixColor(colors.shadow(), colors.slot(), 0.36f),
                colors.slot(),
                colors.panel(),
                colors.highlight()
        };
        int x = getX();
        int y = getY();
        for (int row = 0; row < H; row++) {
            for (int col = 0; col < W; col++) {
                byte role = roles[(v + row) * SHEET_W + u + col];
                if (role != 0) {
                    g.fill(x + col, y + row, x + col + 1, y + row + 1, shades[role]);
                }
            }
        }
        return true;
    }

    // Role sheet loading
    private static byte[] roles() {
        if (roles == null) {
            roles = loadRoles();
        }
        return roles.length == 0 ? null : roles;
    }

    private static byte[] loadRoles() {
        byte[] out = new byte[SHEET_W * SHEET_H];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(BUNDLED_TEXTURE);
             NativeImage image = NativeImage.read(in)) {
            for (int y = 0; y < SHEET_H; y++) {
                for (int x = 0; x < SHEET_W; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    if ((abgr >>> 24) == 0) {
                        continue;
                    }
                    int gray = abgr & 0xFF;
                    out[y * SHEET_W + x] = gray < 70 ? (byte) 1 : gray < 110 ? (byte) 2
                            : gray < 170 ? (byte) 3 : gray < 225 ? (byte) 4 : (byte) 5;
                }
            }
            return out;
        } catch (IOException | RuntimeException e) {
            GuardLog.report("Could not read the creative page button template", e);
            return new byte[0];
        }
    }

    // Cursor
    private void updateCursor() {
        trackCursor(this, isHovered(), this.active);
    }

    static void trackCursor(Object owner, boolean hovered, boolean clickable) {
        if (hovered) {
            cursorOwner = owner;
            setCursor(clickable ? handCursor() : blockedCursor());
        } else if (cursorOwner == owner) {
            releaseCursor();
        }
    }

    public static void releaseCursor() {
        if (cursorOwner != null) {
            cursorOwner = null;
            setCursor(0L);
        }
    }

    private static void setCursor(long cursor) {
        if (cursor == shownCursor) {
            return;
        }
        shownCursor = cursor;
        GLFW.glfwSetCursor(Minecraft.getInstance().getWindow().getWindow(), cursor);
    }

    private static long handCursor() {
        if (handCursor == -1L) {
            handCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_POINTING_HAND_CURSOR);
        }
        return handCursor;
    }

    private static long blockedCursor() {
        if (blockedCursor == -1L) {
            blockedCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_NOT_ALLOWED_CURSOR);
        }
        return blockedCursor;
    }

    // Tooltip
    private void refreshTooltip(int index, int count) {
        if (index == tooltipPage && count == tooltipCount) {
            return;
        }
        tooltipPage = index;
        tooltipCount = count;
        tooltip = Tooltip.create(Component.translatable("creativeretabbed.creative.page", index + 1, count));
    }

    // Narration
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
