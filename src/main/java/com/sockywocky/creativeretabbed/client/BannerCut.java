package com.sockywocky.creativeretabbed.client;

import java.util.List;

import com.sockywocky.creativeretabbed.TabLayout;

final class BannerCut {

    private BannerCut() {}

    static int indexAt(List<TabLayout.Entry> source, TabLayout.Entry held, int columns, int cell, int headerH,
            int bannerTop) {
        int cols = Math.max(1, columns);
        int best = source.size();
        int bestDistance = Integer.MAX_VALUE;
        int y = 0;
        int col = 0;
        for (int i = 0; i < source.size(); i++) {
            TabLayout.Entry entry = source.get(i);
            int edge = y;
            if (entry == held) {
                edge = col == 0 ? y : y + cell / 2;
            } else if (entry.isSection()) {
                if (col != 0) {
                    y += cell;
                    col = 0;
                }
                edge = y;
                y += headerH;
            } else if (entry.isItem()) {
                boolean rowStart = col == 0;
                if (++col >= cols) {
                    col = 0;
                    y += cell;
                }
                if (!rowStart) {
                    continue;
                }
            } else {
                continue;
            }
            int distance = Math.abs(bannerTop - edge);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        int end = col == 0 ? y : y + cell;
        return Math.abs(bannerTop - end) < bestDistance ? source.size() : best;
    }
}
