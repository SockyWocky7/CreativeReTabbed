package com.sockywocky.creativeretabbed.client;

record StickyPin(int index, int y) {

    // Constants
    private static final int ROW = 18;

    int cover() {
        return y + ROW;
    }

    static StickyPin at(int[] starts, boolean[] sticky, int topPx) {
        int index = -1;
        while (index + 1 < starts.length && starts[index + 1] * ROW <= topPx) {
            index++;
        }
        if (index < 0 || !sticky[index]) {
            return null;
        }
        int y = index + 1 < starts.length ? Math.min(0, starts[index + 1] * ROW - topPx - ROW) : 0;
        return new StickyPin(index, y);
    }
}
