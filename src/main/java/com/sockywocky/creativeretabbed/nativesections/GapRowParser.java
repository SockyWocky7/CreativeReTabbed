package com.sockywocky.creativeretabbed.nativesections;

import java.util.ArrayList;
import java.util.List;

public final class GapRowParser {

    // Segment type
    public record Segment(int bannerRow, List<Integer> slots) {
    }

    // Construction
    private GapRowParser() {
    }

    // Parsing
    public static List<Segment> parse(List<Boolean> empty, int columns) {
        List<Segment> segments = new ArrayList<>();
        List<Integer> current = null;
        int bannerRow = -1;
        int rows = (empty.size() + columns - 1) / columns;
        for (int row = 0; row < rows; row++) {
            int start = row * columns;
            int end = Math.min(start + columns, empty.size());
            if (end - start == columns && allEmpty(empty, start, end)) {
                if (current != null) segments.add(new Segment(bannerRow, List.copyOf(current)));
                current = new ArrayList<>();
                bannerRow = row;
                continue;
            }
            for (int slot = start; slot < end; slot++) {
                if (empty.get(slot)) continue;
                if (current == null) {
                    current = new ArrayList<>();
                    bannerRow = -1;
                }
                current.add(slot);
            }
        }
        if (current != null) segments.add(new Segment(bannerRow, List.copyOf(current)));
        return segments;
    }

    public static List<Segment> withItems(List<Segment> segments) {
        List<Segment> out = new ArrayList<>(segments.size());
        for (Segment segment : segments) {
            if (!segment.slots().isEmpty()) out.add(segment);
        }
        return out;
    }

    public static boolean hasSections(List<Segment> populated) {
        return populated.size() > 1 && populated.get(1).bannerRow() >= 0;
    }

    // Helpers
    private static boolean allEmpty(List<Boolean> empty, int start, int end) {
        for (int i = start; i < end; i++) {
            if (!empty.get(i)) return false;
        }
        return true;
    }
}
