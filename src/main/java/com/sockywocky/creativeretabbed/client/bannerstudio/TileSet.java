package com.sockywocky.creativeretabbed.client.bannerstudio;

@FunctionalInterface
public interface TileSet {
    // Tile data
    record Tile(int w, int h, boolean[] text) {
        public boolean text(int x, int y) {
            return x >= 0 && y >= 0 && x < w && y < h && text[y * w + x];
        }
    }

    // Lookup
    Tile get(String name);
}
