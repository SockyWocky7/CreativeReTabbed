package com.sockywocky.creativeretabbed.client;

import java.util.function.Function;

import com.sockywocky.creativeretabbed.Config;

public final class ViewerHighlight {

    // Types
    public record Cell(int x, int y, int w, int h) {}

    public interface Painter {
        void paint(int x, int y, int w, int h, int color);
    }

    // State
    private final HoverFade fade = new HoverFade();

    // Per-frame update
    public void frame(Object hovered) {
        fade.frame(hovered);
    }

    // Drawing
    public void draw(Function<Object, Cell> locate, Painter painter) {
        int base = Config.itemHighlightColor();
        fade.forEachActive((key, strength) -> {
            Cell cell = locate.apply(key);
            int color = HoverFade.scale(base, strength);
            if (cell != null && color != 0) {
                painter.paint(cell.x(), cell.y(), cell.w(), cell.h(), color);
            }
        });
    }

    public void drawCells(Painter painter) {
        draw(key -> key instanceof Cell cell ? cell : null, painter);
    }
}
