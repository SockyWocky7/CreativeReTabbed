package com.sockywocky.creativeretabbed.client;

import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class ShoutoutTicker {

    // Constants
    private static final float SPEED = 16f;
    private static final float BASE_SCALE = 0.75f;
    private static final float HOVER_SCALE = BASE_SCALE * 1.2f;
    private static final float SCALE_RATE = 12f;
    private static final float WHEEL_STEP = 28f;
    private static final float WHEEL_RATE = 14f;
    private static final int GAP = 16;
    private static final int FADE = 20;
    private static final int ICON_GAP = 2;

    // State
    private List<RemoteShoutouts.Shoutout> entries = List.of();
    private float[] scales = new float[0];
    private float offset;
    private float pendingWheel;
    private long lastNanos;

    // Bounds
    private int x;
    private int y;
    private int width;
    private int height;

    // Rendering
    Component render(GuiGraphics g, Font font, int x, int y, int width, int height, int mouseX, int mouseY,
            boolean mouseAllowed) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;

        List<RemoteShoutouts.Shoutout> current = RemoteShoutouts.entries();
        if (current != entries) {
            entries = current;
            scales = new float[current.size()];
            Arrays.fill(scales, BASE_SCALE);
            pendingWheel = 0f;
        }
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        int count = entries.size();
        if (count == 0) {
            return null;
        }

        boolean hovered = mouseAllowed && contains(mouseX, mouseY);
        float total = totalWidth(font);
        if (!hovered) {
            offset += SPEED * dt;
        }
        float step = pendingWheel * Math.min(1f, dt * WHEEL_RATE);
        offset += step;
        pendingWheel -= step;
        offset = wrap(offset, total);

        int hoveredIndex = -1;
        int hoveredCopy = 0;
        float hoveredCenter = 0f;
        if (hovered) {
            float itemX = start(total);
            int copies = copies(total);
            for (int copy = 0; copy < copies && hoveredIndex < 0; copy++) {
                for (int i = 0; i < count; i++) {
                    float w = itemWidth(font, i);
                    if (mouseX >= itemX && mouseX < itemX + w) {
                        hoveredIndex = i;
                        hoveredCopy = copy;
                        hoveredCenter = itemX + w / 2f;
                        break;
                    }
                    itemX += w + GAP;
                }
            }
        }

        float blend = Math.min(1f, dt * SCALE_RATE);
        for (int i = 0; i < count; i++) {
            float target = i == hoveredIndex ? HOVER_SCALE : BASE_SCALE;
            scales[i] += (target - scales[i]) * blend;
        }

        // Keep the hovered item under the cursor
        float newTotal = totalWidth(font);
        if (hoveredIndex >= 0) {
            float center = centerOf(font, newTotal, hoveredIndex, hoveredCopy);
            offset = wrap(offset + center - hoveredCenter, newTotal);
        } else {
            offset = wrap(offset, newTotal);
        }

        Component tip = null;
        g.enableScissor(x, y, x + width, y + height);
        float itemX = start(newTotal);
        int copies = copies(newTotal);
        float midY = y + height / 2f;
        for (int copy = 0; copy < copies; copy++) {
            for (int i = 0; i < count; i++) {
                RemoteShoutouts.Shoutout entry = entries.get(i);
                float w = itemWidth(font, i);
                if (itemX + w >= x && itemX <= x + width) {
                    boolean lit = i == hoveredIndex && copy == hoveredCopy;
                    drawName(g, font, entry, itemX, midY, scales[i], w, lit);
                    if (lit && entry.tooltip() != null) {
                        tip = entry.tooltip();
                    }
                }
                drawDot(g, itemX + w + GAP / 2f, midY);
                itemX += w + GAP;
            }
        }
        g.disableScissor();
        return tip;
    }

    // Input
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (entries.isEmpty() || !contains(mouseX, mouseY)) {
            return false;
        }
        pendingWheel -= (float) amount * WHEEL_STEP;
        return true;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    // Drawing helpers
    private void drawName(GuiGraphics g, Font font, RemoteShoutouts.Shoutout entry, float itemX, float midY,
            float scale, float w, boolean lit) {
        float center = itemX + w / 2f;
        float edge = Math.min(center - x, x + width - center);
        float alpha = Math.max(0f, Math.min(1f, edge / FADE));
        if (alpha < 0.05f) {
            return;
        }
        int base = entry.color() != 0 ? entry.color()
                : lit ? GlassSkin.titleTextColor() : GlassSkin.bodyTextColor();
        int color = MenuSkin.fade(base, alpha);
        g.pose().pushPose();
        g.pose().translate(itemX, midY - ShoutoutIcons.SIZE / 2f * scale, 0f);
        g.pose().scale(scale, scale, 1f);
        int textX = 0;
        int textY = (ShoutoutIcons.SIZE - font.lineHeight) / 2 + 1;
        if (entry.icon() != null) {
            if (GlassSkin.shadow()) {
                drawIcon(g, entry, 1, 1, base, alpha, 0.25f);
            }
            drawIcon(g, entry, 0, 0, base, alpha, 1f);
            g.setColor(1f, 1f, 1f, 1f);
            textX = ShoutoutIcons.SIZE + ICON_GAP;
        }
        g.drawString(font, entry.name(), textX, textY, color, GlassSkin.shadow());
        g.pose().popPose();
    }

    private static void drawIcon(GuiGraphics g, RemoteShoutouts.Shoutout entry, int dx, int dy, int base, float alpha,
            float shade) {
        int[] tint = entry.iconTint();
        int size = ShoutoutIcons.SIZE;
        for (int col = 0; col < size; col++) {
            int rgb = tint == null ? base : tint[tint.length == 1 ? 0 : col];
            g.setColor(((rgb >> 16) & 0xFF) / 255f * shade, ((rgb >> 8) & 0xFF) / 255f * shade,
                    (rgb & 0xFF) / 255f * shade, alpha);
            g.blit(entry.icon().texture(), dx + col, dy, col, 0f, 1, size, size, size);
        }
    }

    private void drawDot(GuiGraphics g, float dotX, float midY) {
        float edge = Math.min(dotX - x, x + width - dotX);
        float alpha = Math.max(0f, Math.min(1f, edge / FADE));
        if (alpha < 0.05f) {
            return;
        }
        int dx = Math.round(dotX) - 1;
        int dy = Math.round(midY) - 1;
        g.fill(dx, dy, dx + 2, dy + 2, MenuSkin.fade(GlassSkin.mutedTextColor(), alpha));
    }

    // Layout helpers
    private float itemWidth(Font font, int index) {
        RemoteShoutouts.Shoutout entry = entries.get(index);
        int icon = entry.icon() != null ? ShoutoutIcons.SIZE + ICON_GAP : 0;
        return (icon + font.width(entry.name())) * scales[index];
    }

    private float totalWidth(Font font) {
        float total = 0f;
        for (int i = 0; i < entries.size(); i++) {
            total += itemWidth(font, i) + GAP;
        }
        return total;
    }

    private float start(float total) {
        return x - offset;
    }

    private int copies(float total) {
        return (int) Math.ceil((width + offset) / Math.max(1f, total)) + 1;
    }

    private float centerOf(Font font, float total, int index, int copy) {
        float itemX = start(total) + copy * total;
        for (int i = 0; i < index; i++) {
            itemX += itemWidth(font, i) + GAP;
        }
        return itemX + itemWidth(font, index) / 2f;
    }

    // Math helpers
    private static float wrap(float value, float period) {
        if (period <= 0f) {
            return 0f;
        }
        float wrapped = value % period;
        return wrapped < 0f ? wrapped + period : wrapped;
    }
}
