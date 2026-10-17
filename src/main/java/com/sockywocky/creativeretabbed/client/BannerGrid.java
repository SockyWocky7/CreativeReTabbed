package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;

import com.sockywocky.creativeretabbed.Config;

public final class BannerGrid {

    // Constants
    public static final int MAX_COLUMNS = Config.GALLERY_COLUMNS_MAX;
    public static final int CELL_GAP = 6;
    public static final int SCROLLBAR_ALLOWANCE = 12;

    // Construction
    private BannerGrid() {}

    // Column layout
    public static boolean fitsTwo(int panelWidth) {
        return panelWidth - SCROLLBAR_ALLOWANCE >= BannerTextures.WIDTH * MAX_COLUMNS + CELL_GAP;
    }

    public static int columnsFor(int panelWidth) {
        return fitsTwo(panelWidth) ? Math.min(MAX_COLUMNS, Config.bannerGalleryColumns()) : 1;
    }

    public static int rowWidth(int columns) {
        return BannerTextures.WIDTH * columns + CELL_GAP * (columns - 1);
    }

    // Cell placement
    public static int cellX(int rowLeft, int rowWidth, int columns, int index) {
        int span = rowWidth(columns);
        int start = rowLeft + Math.max(0, (rowWidth - span) / 2);
        return start + index * (BannerTextures.WIDTH + CELL_GAP);
    }

    public static int cellAt(double mouseX, int rowLeft, int rowWidth, int columns) {
        for (int i = 0; i < columns; i++) {
            int x = cellX(rowLeft, rowWidth, columns, i);
            if (mouseX >= x && mouseX < x + BannerTextures.WIDTH) {
                return i;
            }
        }
        return -1;
    }

    // Helpers
    public static <T> List<List<T>> chunk(List<T> items, int columns) {
        int step = Math.max(1, columns);
        List<List<T>> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i += step) {
            rows.add(List.copyOf(items.subList(i, Math.min(items.size(), i + step))));
        }
        return rows;
    }
}
