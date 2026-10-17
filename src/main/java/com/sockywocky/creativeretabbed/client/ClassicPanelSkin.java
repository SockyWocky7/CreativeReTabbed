package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.util.Mth;

public final class ClassicPanelSkin implements IndexPanelSkin {

    // Instance
    public static final ClassicPanelSkin INSTANCE = new ClassicPanelSkin();

    // Layout
    private static final int ICON = 18;
    private static final int GAP = 2;
    private static final int PITCH = ICON + GAP;
    private static final int PANEL_W = 24;
    private static final int INSET = 3;

    // Colors
    private static final int PANEL_BG = 0xFFC6C6C6;
    private static final int OUTER_BORDER = 0xFF000000;
    private static final int RAISED_HI = 0xFFFFFFFF;
    private static final int RAISED_SHADOW = 0xFF555555;
    private static final int SLOT_BG = 0xFF8B8B8B;
    private static final int SLOT_SHADOW = 0xFF373737;
    private static final int SLOT_HI = 0xFFFFFFFF;
    private static final int SLOT_ACTIVE = 0xFF616161;
    private static final int HOVER = 0x60FFFFFF;

    private ClassicPanelSkin() {}

    // Geometry
    private static Rect panelRect(CreativeModeInventoryScreen s, int sectionCount) {
        int py = s.getGuiTop() + 4;
        int maxH = s.getGuiTop() + s.getYSize() - 4 - py;
        int rows = Math.min(sectionCount, Math.max(0, (maxH - 2 * INSET + GAP) / PITCH));
        int h = rows <= 0 ? 0 : rows * PITCH - GAP + 2 * INSET;
        return new Rect(s.getGuiLeft() - 2 - PANEL_W, py, PANEL_W, h);
    }

    private static Rect entryRect(Rect panel, int index, float scroll) {
        int ix = panel.x() + (PANEL_W - ICON) / 2;
        int iy = panel.y() + INSET + index * PITCH - (int) scroll;
        return new Rect(ix, iy, ICON, ICON);
    }

    // Hit testing
    @Override
    public Hit hitTest(CreativeModeInventoryScreen screen, View view, double mouseX, double mouseY) {
        Rect panel = panelRect(screen, view.sectionCount());
        if (!view.expanded() || panel.h() <= ICON || !panel.contains(mouseX, mouseY)) {
            return new Hit.None();
        }
        int i = (int) ((mouseY - (panel.y() + INSET) + view.scroll()) / PITCH);
        if (i >= 0 && i < view.sectionCount() && entryRect(panel, i, view.scroll()).contains(mouseX, mouseY)) {
            return new Hit.Entry(i);
        }
        return new Hit.PanelBody();
    }

    // Scrolling
    @Override
    public boolean wheelOver(CreativeModeInventoryScreen screen, View view, double mouseX, double mouseY) {
        return view.expanded() && panelRect(screen, view.sectionCount()).contains(mouseX, mouseY);
    }

    @Override
    public float wheelStep() {
        return PITCH;
    }

    @Override
    public float maxScroll(CreativeModeInventoryScreen screen, int sectionCount) {
        int contentH = sectionCount * PITCH - GAP + 2 * INSET;
        return Math.max(0, contentH - panelRect(screen, sectionCount).h());
    }

    float followTarget(CreativeModeInventoryScreen screen, int sectionCount, int index, float current) {
        Rect panel = panelRect(screen, sectionCount);
        int rows = Math.max(1, (panel.h() - 2 * INSET + GAP) / PITCH);
        float wanted = Mth.clamp(current, (index - rows + 1) * PITCH, index * PITCH);
        return Mth.clamp(wanted, 0f, maxScroll(screen, sectionCount));
    }

    // Rendering
    @Override
    public void render(CreativeModeInventoryScreen screen, GuiGraphics gg, View view, int mouseX, int mouseY) {
        if (!view.expanded()) {
            return;
        }
        Rect panel = panelRect(screen, view.sectionCount());
        int px = panel.x();
        int py = panel.y();
        int pBottom = py + panel.h();
        if (panel.h() <= ICON) {
            return;
        }

        drawRaisedBox(gg, px, py, PANEL_W, panel.h());

        gg.enableScissor(px + 2, py + 2, px + PANEL_W - 2, pBottom - 2);
        for (int i = 0; i < view.sectionCount(); i++) {
            Rect entry = entryRect(panel, i, view.scroll());
            int ix = entry.x();
            int iy = entry.y();
            if (iy + ICON < py || iy > pBottom) {
                continue;
            }
            drawSunkenSlot(gg, ix, iy, ICON, ICON);
            if (i == view.selectedIndex()) {
                gg.fill(ix + 1, iy + 1, ix + ICON - 1, iy + ICON - 1, SLOT_ACTIVE);
            }
            int wash = SectionIndexPanel.hoverTint(HOVER, i);
            if (wash != 0) {
                gg.fill(ix + 1, iy + 1, ix + ICON - 1, iy + ICON - 1, wash);
            }
            SafeIcon.render(gg, view.icons().get(i), ix + 1, iy + 1);
        }
        gg.disableScissor();
    }

    // Drawing helpers
    private static void drawRaisedBox(GuiGraphics gg, int x, int y, int w, int h) {
        gg.fill(x, y, x + w, y + h, OUTER_BORDER);
        gg.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
        gg.fill(x + 1, y + 1, x + w - 1, y + 2, RAISED_HI);
        gg.fill(x + 1, y + 1, x + 2, y + h - 1, RAISED_HI);
        gg.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, RAISED_SHADOW);
        gg.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, RAISED_SHADOW);
    }

    private static void drawSunkenSlot(GuiGraphics gg, int x, int y, int w, int h) {
        gg.fill(x, y, x + w, y + h, SLOT_BG);
        gg.fill(x, y, x + w, y + 1, SLOT_SHADOW);
        gg.fill(x, y, x + 1, y + h, SLOT_SHADOW);
        gg.fill(x, y + h - 1, x + w, y + h, SLOT_HI);
        gg.fill(x + w - 1, y, x + w, y + h, SLOT_HI);
    }
}
