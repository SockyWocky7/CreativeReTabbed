package com.sockywocky.creativeretabbed.client;

import com.mojang.math.Axis;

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
            "#######"),
    DISC(
            "...#####...",
            ".##ooooo##.",
            ".#o#####o#.",
            "#o#######o#",
            "#o###.###o#",
            "#o##...##o#",
            "#o###.###o#",
            "#o#######o#",
            ".#o#####o#.",
            ".##ooooo##.",
            "...#####..."),
    PLAY(
            "#....",
            "##...",
            "###..",
            "####.",
            "###..",
            "##...",
            "#...."),
    STOP(
            "#####",
            "#####",
            "#####",
            "#####",
            "#####");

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

    void drawDoubled(GuiGraphics g, int x, int y, int w, int h, int argb, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(x + (w - width * 2) / 2, y + (h - rows.length * 2) / 2, 0f);
        g.pose().scale(2f, 2f, 1f);
        draw(g, 0, 0, argb, shadow);
        g.pose().popPose();
    }

    void draw(GuiGraphics g, int x, int y, int argb, boolean shadow) {
        draw(g, x, y, argb, argb, shadow);
    }

    void draw(GuiGraphics g, int x, int y, int argb, int second, boolean shadow) {
        if (shadow) {
            int shade = (argb & 0xFF000000) | (SHADOW & 0x00FFFFFF);
            paint(g, x + 1, y + 1, shade, shade, shade);
        }
        int dimAlpha = Math.round(((argb >>> 24) & 0xFF) * DIM);
        paint(g, x, y, argb, (dimAlpha << 24) | (argb & 0x00FFFFFF), second);
    }

    void drawSpun(GuiGraphics g, int x, int y, float degrees, int argb, int second, boolean shadow) {
        float half = width / 2f;
        float halfH = rows.length / 2f;
        if (shadow) {
            int shade = (argb & 0xFF000000) | (SHADOW & 0x00FFFFFF);
            spin(g, x + 1, y + 1, half, halfH, degrees, shade, shade, shade);
        }
        int dimAlpha = Math.round(((argb >>> 24) & 0xFF) * DIM);
        spin(g, x, y, half, halfH, degrees, argb, (dimAlpha << 24) | (argb & 0x00FFFFFF), second);
    }

    // Painting
    private void spin(GuiGraphics g, int x, int y, float half, float halfH, float degrees, int main, int dim,
            int second) {
        g.pose().pushPose();
        g.pose().translate(x + half, y + halfH, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        g.pose().translate(-half, -halfH, 0);
        paint(g, 0, 0, main, dim, second);
        g.pose().popPose();
    }

    private void paint(GuiGraphics g, int x, int y, int main, int dim, int second) {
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
                int color = ch == 'o' ? second : ch == '+' ? dim : main;
                g.fill(x + start, y + r, x + c, y + r + 1, color);
            }
        }
    }
}
