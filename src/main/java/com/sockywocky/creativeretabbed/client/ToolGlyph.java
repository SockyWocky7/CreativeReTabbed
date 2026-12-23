package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.GuiGraphics;

enum ToolGlyph {
    // Glyph shapes
    BACK(
            "...#...",
            "..##...",
            ".######",
            "#######",
            ".######",
            "..##...",
            "...#..."),
    UNDO(
            "..#....",
            ".##....",
            "######.",
            ".##...#",
            "..#...#",
            "......#",
            "..####."),
    REDO(
            "....#..",
            "....##.",
            ".######",
            "#...##.",
            "#...#..",
            "#......",
            ".####.."),
    COPY(
            "#####..",
            "#...#..",
            "#.#####",
            "#.#...#",
            "###...#",
            "..#...#",
            "..#####"),
    PASTE(
            "..###..",
            "##...##",
            "#.###.#",
            "#.....#",
            "#.###.#",
            "#.....#",
            "#.###.#",
            "#######"),
    PLUS(
            "...#...",
            "...#...",
            "...#...",
            "#######",
            "...#...",
            "...#...",
            "...#..."),
    GROUPS(
            "#.#####",
            ".......",
            "#.#####",
            ".......",
            "#.#####"),
    RESET(
            "#..####..",
            "#.#....#.",
            "##......#",
            "####....#",
            "........#",
            "#.......#",
            ".#.....#.",
            "..#####.."),
    TRASH(
            "..###..",
            "#######",
            ".#...#.",
            ".#.#.#.",
            ".#.#.#.",
            ".#...#.",
            ".#####."),
    MORE(
            "##.##.##",
            "##.##.##"),
    PENCIL(
            "....##",
            "...#.#",
            "..#.#.",
            ".#.#..",
            ".##...",
            "#....."),
    SEARCH(
            ".###...",
            "#...#..",
            "#...#..",
            "#...#..",
            ".###...",
            "....##.",
            ".....##"),
    LINK(
            "..#####",
            ".....##",
            "....#.#",
            "...#..#",
            "..#....",
            ".#.....",
            "#......"),
    FOLDER(
            "####....",
            "########",
            "#......#",
            "#......#",
            "#......#",
            "#......#",
            "########"),
    CHECK(
            "......#",
            ".....##",
            "#...##.",
            "##.##..",
            ".###...",
            "..#...."),
    CROSS(
            "#.....#",
            ".#...#.",
            "..#.#..",
            "...#...",
            "..#.#..",
            ".#...#.",
            "#.....#"),
    HELP(
            ".###.",
            "#...#",
            "....#",
            "...#.",
            "..#..",
            ".....",
            "..#.."),
    HEART(
            ".##.##.",
            "#######",
            "#######",
            ".#####.",
            "..###..",
            "...#..."),
    BUG(
            ".#...#.",
            "..#.#..",
            ".#####.",
            "#.###.#",
            ".#####.",
            "#.###.#",
            "..###.."),
    DROPDOWN(
            "#...#",
            ".#.#.",
            "..#.."),
    CHEVRON_LEFT(
            "...##",
            "..##.",
            ".##..",
            "##...",
            ".##..",
            "..##.",
            "...##"),
    CHEVRON_RIGHT(
            "##...",
            ".##..",
            "..##.",
            "...##",
            "..##.",
            ".##..",
            "##..."),
    LEFT(
            "...#",
            "..##",
            ".###",
            "####",
            ".###",
            "..##",
            "...#"),
    RIGHT(
            "#...",
            "##..",
            "###.",
            "####",
            "###.",
            "##..",
            "#..."),
    DOWN(
            "#######",
            ".#####.",
            "..###..",
            "...#..."),
    POINT(
            "..###..",
            ".#...#.",
            "#..#..#",
            "#.###.#",
            "#..#..#",
            ".#...#.",
            "..###.."),
    PAN(
            "...#...",
            "..###..",
            ".#.#.#.",
            "#######",
            ".#.#.#.",
            "..###..",
            "...#..."),
    ROTATE(
            "..####.",
            ".#....#",
            "#......",
            "#...#.#",
            "#....##",
            ".#..###",
            "..##..."),
    MASK_RECT(
            "#######",
            "#.....#",
            "#.....#",
            "#.....#",
            "#.....#",
            "#.....#",
            "#######"),
    MASK_ROUNDED(
            ".#####.",
            "#.....#",
            "#.....#",
            "#.....#",
            "#.....#",
            "#.....#",
            ".#####."),
    MASK_CIRCLE(
            "..###..",
            ".#...#.",
            "#.....#",
            "#.....#",
            "#.....#",
            ".#...#.",
            "..###.."),
    EXPORT(
            "...#...",
            "..###..",
            ".#.#.#.",
            "...#...",
            "...#...",
            "#.....#",
            "#######");

    // Constants
    private static final int SHADOW = 0xFF3F3F3F;
    private static final float DIM = 0.42f;

    // State
    private final String[] rows;
    private final int width;

    // Construction
    ToolGlyph(String... rows) {
        this.rows = rows;
        int w = 0;
        for (String row : rows) {
            w = Math.max(w, row.length());
        }
        this.width = w;
    }

    // Metrics
    int width() {
        return width;
    }

    int height() {
        return rows.length;
    }

    // Drawing
    void drawCentered(GuiGraphics g, int x, int y, int w, int h, int argb, boolean shadow) {
        draw(g, x + (w - width) / 2, y + (h - rows.length) / 2, argb, shadow);
    }

    void draw(GuiGraphics g, int x, int y, int argb, boolean shadow) {
        if (shadow) {
            int shade = (argb & 0xFF000000) | (SHADOW & 0x00FFFFFF);
            paint(g, x + 1, y + 1, shade, shade);
        }
        int dimAlpha = Math.round(((argb >>> 24) & 0xFF) * DIM);
        paint(g, x, y, argb, (dimAlpha << 24) | (argb & 0x00FFFFFF));
    }

    // Painting
    private void paint(GuiGraphics g, int x, int y, int main, int dim) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int c = 0;
            while (c < row.length()) {
                char ch = row.charAt(c);
                if (ch == '.') {
                    c++;
                    continue;
                }
                int start = c;
                while (c < row.length() && row.charAt(c) == ch) {
                    c++;
                }
                int color = ch == '+' ? dim : main;
                g.fill(x + start, y + r, x + c, y + r + 1, color);
            }
        }
    }
}
