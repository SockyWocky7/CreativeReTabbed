package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class DevTray {

    // Constants
    public static final int TOGGLE = 14;

    private static final int ROW_H = 18;
    private static final int GAP = 2;
    private static final int PAD = 4;
    private static final int TEXT_PAD = 8;

    private static final Set<String> OPEN = new HashSet<>();

    // Entry type
    private record Item(Component label, Runnable action, BooleanSupplier active) {}

    // State
    private final String key;
    private final List<Item> items = new ArrayList<>();
    private boolean open;

    // Construction
    public DevTray(String key) {
        this.key = key;
        this.open = OPEN.contains(key);
    }

    // Open state
    private void setOpen(boolean value) {
        open = value;
        if (value) {
            OPEN.add(key);
        } else {
            OPEN.remove(key);
        }
    }

    // Layout state
    private int toggleX;
    private int toggleY;
    private int toggleSize = TOGGLE;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    // Adding entries
    public DevTray add(Component label, Runnable action) {
        return add(label, action, () -> true);
    }

    public DevTray add(Component label, Runnable action, BooleanSupplier active) {
        items.add(new Item(label, action, active));
        return this;
    }

    // Layout
    public void layout(Font font, int rightX, int topY) {
        layout(font, rightX, topY, TOGGLE);
    }

    public void layout(Font font, int rightX, int topY, int size) {
        toggleSize = size;
        toggleX = rightX - size;
        toggleY = topY;
        int widest = 0;
        for (Item item : items) {
            widest = Math.max(widest, font.width(item.label()));
        }
        panelW = widest + TEXT_PAD * 2 + PAD * 2;
        panelH = PAD * 2 + items.size() * ROW_H + Math.max(0, items.size() - 1) * GAP;
        panelX = rightX - panelW;
        panelY = topY + size + 2;
    }

    // Queries
    public int left() {
        return toggleX;
    }

    public boolean covers(double mx, double my) {
        return onToggle(mx, my) || (open && inPanel(mx, my));
    }

    // Rendering
    public void render(GuiGraphics g, Font font, int mouseX, int mouseY) {
        GlassDropdown.begin(g);
        boolean toggleHovered = onToggle(mouseX, mouseY);
        if (open) {
            GlassSkin.accentBox(g, toggleX, toggleY, toggleSize, toggleSize, toggleHovered, 1f);
        } else {
            GlassSkin.widgetBox(g, toggleX, toggleY, toggleSize, toggleSize, toggleHovered);
        }
        String glyph = "D";
        g.drawString(font, glyph, toggleX + (toggleSize - font.width(glyph)) / 2 + 1, toggleY + (toggleSize - 8) / 2 + 1,
                GlassSkin.titleTextColor(), GlassSkin.shadow());

        if (open) {
            GlassDropdown.panel(g, panelX, panelY, panelW, panelH);
            for (int i = 0; i < items.size(); i++) {
                Item item = items.get(i);
                int rx = panelX + PAD;
                int ry = rowY(i);
                int rw = panelW - PAD * 2;
                boolean active = item.active().getAsBoolean();
                boolean hovered = active && mouseX >= rx && mouseX < rx + rw && mouseY >= ry && mouseY < ry + ROW_H;
                GlassDropdown.row(g, panelX, ry, panelW, ROW_H, hovered);
                int color = GlassDropdown.rowText(false, active);
                g.drawString(font, item.label(), rx + (rw - font.width(item.label())) / 2, ry + (ROW_H - 8) / 2,
                        color, GlassSkin.shadow());
            }
        }
        GlassDropdown.end(g);
    }

    // Input
    public boolean mouseClicked(double mx, double my, int button) {
        if (onToggle(mx, my)) {
            if (button == 0) {
                setOpen(!open);
                Feedback.click();
            }
            return true;
        }
        if (!open) {
            return false;
        }
        if (!inPanel(mx, my)) {
            setOpen(false);
            return false;
        }
        if (button != 0) {
            return true;
        }
        for (int i = 0; i < items.size(); i++) {
            int ry = rowY(i);
            if (my >= ry && my < ry + ROW_H && mx >= panelX + PAD && mx < panelX + panelW - PAD) {
                Item item = items.get(i);
                if (item.active().getAsBoolean()) {
                    setOpen(false);
                    Feedback.click();
                    item.action().run();
                }
                return true;
            }
        }
        return true;
    }

    // Helpers
    private int rowY(int index) {
        return panelY + PAD + index * (ROW_H + GAP);
    }

    private boolean onToggle(double mx, double my) {
        return mx >= toggleX && mx < toggleX + toggleSize && my >= toggleY && my < toggleY + toggleSize;
    }

    private boolean inPanel(double mx, double my) {
        return mx >= panelX && mx < panelX + panelW && my >= panelY && my < panelY + panelH;
    }
}
