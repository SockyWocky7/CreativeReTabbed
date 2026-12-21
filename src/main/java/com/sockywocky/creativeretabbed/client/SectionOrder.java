package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.sockywocky.creativeretabbed.TabLayout;

final class SectionOrder {

    private SectionOrder() {}

    // Moving
    static boolean canMove(List<TabLayout.Entry> entries, TabLayout.Entry header, int steps) {
        List<Integer> starts = starts(entries);
        int from = starts.indexOf(TabLayout.indexOfSame(entries, header));
        int to = from + steps;
        return from >= 0 && to >= 0 && to < starts.size();
    }

    static List<TabLayout.Entry> moved(List<TabLayout.Entry> entries, TabLayout.Entry header, int steps) {
        if (!canMove(entries, header, steps)) {
            return entries;
        }
        List<Integer> starts = starts(entries);
        List<List<TabLayout.Entry>> blocks = new ArrayList<>();
        for (int start : starts) {
            blocks.add(entries.subList(start, end(entries, start)));
        }
        int from = starts.indexOf(TabLayout.indexOfSame(entries, header));
        blocks.add(from + steps, blocks.remove(from));
        List<TabLayout.Entry> out = new ArrayList<>(entries.subList(0, starts.get(0)));
        blocks.forEach(out::addAll);
        return out;
    }

    // Sorting
    static boolean canSort(List<TabLayout.Entry> entries, TabLayout.Entry header) {
        int start = TabLayout.indexOfSame(entries, header);
        return start >= 0 && end(entries, start) - start > 2;
    }

    static List<TabLayout.Entry> sorted(List<TabLayout.Entry> entries, TabLayout.Entry header,
            Comparator<String> order) {
        if (!canSort(entries, header)) {
            return entries;
        }
        int start = TabLayout.indexOfSame(entries, header);
        List<TabLayout.Entry> out = new ArrayList<>(entries);
        out.subList(start + 1, end(entries, start)).sort(Comparator.comparing(TabLayout.Entry::item,
                Comparator.nullsLast(order)));
        return out;
    }

    // Helpers
    private static List<Integer> starts(List<TabLayout.Entry> entries) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).isSection()) {
                out.add(i);
            }
        }
        return out;
    }

    private static int end(List<TabLayout.Entry> entries, int start) {
        int end = start + 1;
        while (end < entries.size() && !entries.get(end).isSection()) {
            end++;
        }
        return end;
    }
}
