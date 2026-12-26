package com.sockywocky.creativeretabbed.client;

record SidebarFit(int rowH, int sepH, boolean version, int jumpH, int dividerH, int mainH,
        boolean jumpCut, boolean mainCut) {

    static final int CUE_H = 9;

    private static final int VERSION_H = 16;

    // Row sizes
    private static final int ROW = 17;
    private static final int ROW_SNUG = 15;
    private static final int ROW_MIN = 13;
    private static final int SEP = 11;
    private static final int SEP_MIN = 4;

    private record Step(int minRow, int minSep, boolean version) {}

    private static final Step[] STEPS = {new Step(14, 5, true), new Step(ROW_MIN, SEP_MIN, false)};

    private static final float[] SHOWN = {Float.MAX_VALUE, 6.5f, 4.5f, 2.5f};

    static int versionHeight(boolean version) {
        return version ? VERSION_H : 0;
    }

    static SidebarFit of(int room, int extra, int jumpRows, int mainRows, int gaps) {
        for (float shown : SHOWN) {
            for (Step step : STEPS) {
                int area = room - versionHeight(step.version());
                int[] sizes = tighten(area, shown, jumpRows, mainRows, gaps, step.minRow(), step.minSep());
                if (needed(shown, jumpRows, mainRows, gaps, sizes[0], sizes[1]) <= area) {
                    return extra == 0 ? place(area, jumpRows, mainRows, gaps, sizes, step.version())
                            : squeeze(area - extra, shown, jumpRows, mainRows, gaps, step.version());
                }
            }
        }
        return squeeze(room - extra, SHOWN[SHOWN.length - 1], jumpRows, mainRows, gaps, false);
    }

    private static SidebarFit squeeze(int area, float shown, int jumpRows, int mainRows, int gaps, boolean version) {
        return place(area, jumpRows, mainRows, gaps,
                tighten(area, shown, jumpRows, mainRows, gaps, ROW_MIN, SEP_MIN), version);
    }

    private static int[] tighten(int area, float shown, int jumpRows, int mainRows, int gaps, int minRow, int minSep) {
        int row = ROW;
        int sep = SEP;
        while (needed(shown, jumpRows, mainRows, gaps, row, sep) > area && (row > minRow || sep > minSep)) {
            if (row > ROW_SNUG || sep <= minSep) {
                row--;
            } else {
                sep--;
            }
        }
        return new int[] {row, sep};
    }

    private static int needed(float shown, int jumpRows, int mainRows, int gaps, int row, int sep) {
        int main = mainRows * row + gaps * sep;
        if (jumpRows == 0) {
            return main;
        }
        return shown >= jumpRows ? jumpRows * row + sep + main
                : (int) Math.ceil(shown * row) + Math.max(sep, CUE_H) + main;
    }

    private static SidebarFit place(int area, int jumpRows, int mainRows, int gaps, int[] sizes, boolean version) {
        int row = sizes[0];
        int sep = sizes[1];
        int main = mainRows * row + gaps * sep;
        int jumpAll = jumpRows * row;
        int divider = jumpRows == 0 ? 0 : sep;
        int jump = jumpAll;
        if (jumpAll + divider + main > area) {
            int least = Math.min(jumpAll, Math.round(row * SHOWN[SHOWN.length - 1]));
            jump = Math.min(jumpAll, Math.max(least, area - Math.max(sep, CUE_H) - main));
            divider = jump < jumpAll ? Math.max(sep, CUE_H) : divider;
        }
        int left = Math.max(0, area - jump - divider);
        boolean mainCut = main > left;
        return new SidebarFit(row, sep, version, jump, divider, mainCut ? Math.max(0, left - CUE_H) : main,
                jump < jumpAll, mainCut);
    }
}
