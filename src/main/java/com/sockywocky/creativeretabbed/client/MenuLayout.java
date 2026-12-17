package com.sockywocky.creativeretabbed.client;

public final class MenuLayout {

    // Panel metrics
    public static final int PANEL_W = 400;
    public static final int SIDE_MARGIN = 30;
    public static final int ROW_H = 18;
    public static final int SPACE = 4;
    public static final int SPACE_WIDE = 8;
    public static final int GAP = SPACE;

    // Title rows
    public static final int TITLE_Y = 16;
    public static final int DESC_Y = 34;
    public static final int ROW_1 = 54;

    public static final int PANE_INSET = SPACE_WIDE;
    public static final int HEADER_TEXT = PANE_INSET + (ROW_H - 8) / 2;
    public static final int HEADER_BOTTOM = PANE_INSET * 2 + ROW_H;

    // Construction
    private MenuLayout() {}

    // Panel placement
    public static int panelWidth(int screenWidth) {
        return Math.max(120, Math.min(PANEL_W, screenWidth - SIDE_MARGIN * 2));
    }

    public static int panelX(int screenWidth) {
        return (screenWidth - panelWidth(screenWidth)) / 2;
    }

    public static int paneWidth(int areaWidth) {
        return Math.max(120, Math.min(PANEL_W, areaWidth - PANE_INSET * 2));
    }

    public static int paneFooterY(int areaBottom) {
        return areaBottom - PANE_INSET - ROW_H;
    }

    // Row positions
    public static int nextRow(int y) {
        return y + ROW_H + GAP;
    }

    public static int doneY(int screenHeight) {
        return screenHeight - ROW_H - 4;
    }

    public static int listBottom(int screenHeight, int footerRows) {
        return doneY(screenHeight) - footerRows * (ROW_H + GAP) - GAP;
    }

    // Column splits
    public static int split(int panelWidth, int parts) {
        int count = Math.max(1, parts);
        return Math.max(1, (panelWidth - GAP * (count - 1)) / count);
    }

    public static int splitX(int panelX, int panelWidth, int parts, int index) {
        int count = Math.max(1, parts);
        int each = split(panelWidth, count);
        return index >= count - 1 ? panelX + panelWidth - each : panelX + (each + GAP) * index;
    }
}
