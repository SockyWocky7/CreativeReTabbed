package com.sockywocky.creativeretabbed.grid;

import java.util.ArrayList;
import java.util.List;

public final class GridLayout {
    // Types
    public enum Kind { LENGTH, BANNER_ROW_NOT_EMPTY, ITEM_COUNT, ZERO_ITEM_SECTION }

    public record SectionShape(String id, int itemCount, boolean collapsed) {}

    public record Violation(Kind kind, String sectionId, int expected, int actual, int row) {}

    // Construction
    private GridLayout() {}

    // Row counts
    public static int contentRows(SectionShape section, int columns) {
        return section.collapsed() ? 0 : Math.ceilDiv(section.itemCount(), columns);
    }

    public static int[] bannerRows(List<SectionShape> sections, int columns) {
        int[] rows = new int[sections.size()];
        int row = 0;
        for (int i = 0; i < sections.size(); i++) {
            rows[i] = row;
            row += 1 + contentRows(sections.get(i), columns);
        }
        return rows;
    }

    public static int expectedRows(List<SectionShape> sections, int columns) {
        int row = 0;
        for (SectionShape section : sections) {
            row += 1 + contentRows(section, columns);
        }
        return row;
    }

    // Layout verification
    public static List<Violation> verify(List<Boolean> displayEmpty, List<SectionShape> sections, int columns) {
        if (columns <= 0) {
            throw new IllegalArgumentException("columns must be positive");
        }
        List<Violation> out = new ArrayList<>();
        int size = displayEmpty.size();

        for (SectionShape section : sections) {
            if (section.itemCount() == 0) {
                out.add(new Violation(Kind.ZERO_ITEM_SECTION, section.id(), 1, 0, -1));
            }
        }
        int expectedSlots = expectedRows(sections, columns) * columns;
        if (size != expectedSlots) {
            int firstRow = Math.min(size, expectedSlots) / columns;
            out.add(new Violation(Kind.LENGTH, null, expectedSlots, size, firstRow));
        }
        int[] banners = bannerRows(sections, columns);
        for (int i = 0; i < sections.size(); i++) {
            SectionShape section = sections.get(i);
            int bannerStart = banners[i] * columns;
            int bannerFilled = countFilled(displayEmpty, bannerStart, bannerStart + columns);
            if (bannerFilled > 0) {
                out.add(new Violation(Kind.BANNER_ROW_NOT_EMPTY, section.id(), 0, bannerFilled, banners[i]));
            }
            int contentEnd = i + 1 < sections.size() ? banners[i + 1] * columns : Math.max(size, expectedSlots);
            int filled = countFilled(displayEmpty, bannerStart + columns, contentEnd);
            int wanted = section.collapsed() ? 0 : section.itemCount();
            if (filled != wanted) {
                out.add(new Violation(Kind.ITEM_COUNT, section.id(), wanted, filled,
                        firstMismatchRow(displayEmpty, bannerStart + columns, contentEnd, wanted, columns)));
            }
        }
        return out;
    }

    // Helpers
    private static int countFilled(List<Boolean> displayEmpty, int from, int to) {
        int filled = 0;
        int end = Math.min(to, displayEmpty.size());
        for (int i = Math.max(0, from); i < end; i++) {
            if (!displayEmpty.get(i)) {
                filled++;
            }
        }
        return filled;
    }

    private static int firstMismatchRow(List<Boolean> displayEmpty, int from, int to, int wanted, int columns) {
        int end = Math.min(to, displayEmpty.size());
        int seen = 0;
        for (int i = Math.max(0, from); i < end; i++) {
            boolean filled = !displayEmpty.get(i);
            boolean shouldFill = seen < wanted;
            if (filled != shouldFill) {
                return i / columns;
            }
            if (filled) {
                seen++;
            }
        }
        return end / columns;
    }
}
