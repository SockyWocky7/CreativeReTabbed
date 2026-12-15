package com.sockywocky.creativeretabbed.client;

import java.util.IdentityHashMap;
import java.util.List;

import net.mcexpanded.fancytabsections.FTSInternal;
import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.Section.StickySection;
import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.minecraft.resources.ResourceLocation;

public final class FastSectionRows {
    private static final IdentityHashMap<Section<?>, Row> rows = new IdentityHashMap<>();
    private static Row[] ordered = new Row[0];
    private static List<Section<?>> source;
    private static boolean rendering;
    private static boolean changed;
    private static boolean unpinned;

    private FastSectionRows() {}

    private record Row(Section<?> section, int start, int content) {
        int visible() {
            int scroll = BannerRenderer.CURRENT_ROW;
            return !unpinned && scroll >= start && scroll <= start + content
                    && section instanceof StickySection sticky && sticky.isSticky() ? scroll : start;
        }
    }

    public static void beginFrame(ResourceLocation tab) {
        rendering = true;
        List<Section<?>> sections = tab == null ? null : FancyTabSections.REGISTERED_TABS.get(tab);
        if (sections == null || sections.isEmpty()) {
            invalidate();
            return;
        }
        int at = 0;
        boolean rebuild = source != sections || ordered.length != sections.size();
        Row[] previous = rebuild ? null : ordered;
        for (int i = 0; i < sections.size(); i++) {
            Section<?> section = sections.get(i);
            int content = contentRows(section);
            if (previous != null && previous[i].section == section && previous[i].content != content
                    && (content == 0 || previous[i].content == 0) && !section.items().getStacks().isEmpty()) {
                CollapseSync.recordState(section, content == 0);
            }
            if (!rebuild && (ordered[i].section != section || ordered[i].content != content)) {
                rebuild = true;
            }
            if (rebuild) {
                if (i == 0) {
                    ordered = new Row[sections.size()];
                }
                ordered[i] = new Row(section, at, content);
            }
            at += 1 + content;
        }
        if (rebuild) {
            changed = true;
            source = sections;
            rows.clear();
            for (Row row : ordered) {
                rows.putIfAbsent(row.section, row);
            }
        }
    }

    static void unpinned(boolean value) {
        unpinned = value;
    }

    static StickyPin pinAt(int topPx) {
        int[] starts = new int[ordered.length];
        boolean[] sticky = new boolean[ordered.length];
        for (int i = 0; i < ordered.length; i++) {
            starts[i] = ordered[i].start;
            sticky[i] = ordered[i].section instanceof StickySection s && s.isSticky();
        }
        return StickyPin.at(starts, sticky, topPx);
    }

    static Section<?> sectionAt(int index) {
        return ordered[index].section;
    }

    static int startAt(int index) {
        return ordered[index].start;
    }

    public static void endFrame() {
        rendering = false;
    }

    static boolean changed(List<Section<?>> sections) {
        if (!changed || sections != source) {
            return false;
        }
        changed = false;
        return true;
    }

    public static void invalidate() {
        if (source != null) {
            source = null;
            rows.clear();
            ordered = new Row[0];
        }
    }

    public static int rowFor(Section<?> section) {
        Row cached = rendering ? rows.get(section) : null;
        if (cached != null) {
            return cached.visible();
        }
        for (List<Section<?>> list : FancyTabSections.REGISTERED_TABS.values()) {
            int at = 0;
            for (Section<?> current : list) {
                int content = contentRows(current);
                if (current == section) {
                    return new Row(current, at, content).visible();
                }
                at += 1 + content;
            }
        }
        return -1;
    }

    public static boolean isBannerRow(ResourceLocation tab, int row) {
        List<Section<?>> sections = FancyTabSections.REGISTERED_TABS.get(tab);
        if (sections == null || row < 0) {
            return false;
        }
        if (rendering && source == sections) {
            int lo = 0;
            int hi = ordered.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (ordered[mid].start <= row) {
                    lo = mid + 1;
                } else {
                    hi = mid;
                }
            }
            return lo > 0 && ordered[lo - 1].visible() == row;
        }
        int at = 0;
        for (Section<?> section : sections) {
            int content = contentRows(section);
            if (row <= at + content) {
                return new Row(section, at, content).visible() == row;
            }
            at += 1 + content;
        }
        return false;
    }

    private static int contentRows(Section<?> section) {
        if (!FTSInternal.COLLAPSED.isEmpty()) {
            if (section instanceof CrtSection) {
                if (FTSInternal.COLLAPSED.contains(section)) {
                    return 0;
                }
            } else {
                for (Section<?> candidate : FTSInternal.COLLAPSED) {
                    if (candidate.equals(section)) {
                        return 0;
                    }
                }
            }
        }
        return Math.ceilDiv(section.items().getStacks().size(), 9);
    }
}
