package com.sockywocky.creativeretabbed.client;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.GuardLog;

final class ToolButtonArt {

    // Cell kinds in a sheet
    enum Cell { BUTTON, BUTTON_HOVER, GLYPH, GLYPH_HOVER }

    // Sheet layout constants
    private static final int PAIR_W = 20;
    private static final int PAIR_H = 12;
    private static final int HOVER_PAIR_U = 20;
    private static final int DISABLED_PAIR_V = 12;
    private static final int OWN_FILL = 0xC6C6C6;
    private static final int EDGE = 2;

    // Sprite paths and layout
    private final ResourceLocation own;
    private final ResourceLocation built;
    private final RecoloredSprite recolored;
    private final int sheetW;
    private final int sheetH;
    private final int cellW;
    private final Cell[] cells;
    private final ToolButtonArt alternate;

    // Build state
    private boolean resolved;
    private boolean ownFromPack;
    private ResourceLocation packSheet;
    private boolean ready;
    private boolean failed;
    private int readyFor;
    private Boolean present;

    // Construction
    ToolButtonArt(ResourceLocation own, String dynamicPath, int sheetW, int sheetH, int cellW, Cell... cells) {
        this(own, dynamicPath, sheetW, sheetH, cellW, true, cells);
    }

    private ToolButtonArt(ResourceLocation own, String dynamicPath, int sheetW, int sheetH, int cellW,
            boolean withAlternate, Cell... cells) {
        this.own = own;
        this.built = ResourceLocation.fromNamespaceAndPath(own.getNamespace(), dynamicPath + "_pack");
        this.recolored = new RecoloredSprite(own, dynamicPath, sheetW, sheetH);
        this.sheetW = sheetW;
        this.sheetH = sheetH;
        this.cellW = cellW;
        this.cells = cells;
        this.alternate = withAlternate ? new ToolButtonArt(alternatePath(own), dynamicPath + "_alternate", sheetW,
                sheetH, cellW, false, cells) : null;
    }

    // Paths
    private static ResourceLocation alternatePath(ResourceLocation own) {
        String path = own.getPath();
        int slash = path.lastIndexOf('/') + 1;
        return ResourceLocation.fromNamespaceAndPath(own.getNamespace(),
                path.substring(0, slash) + "alternate/" + path.substring(slash));
    }

    private boolean present() {
        if (present == null) {
            present = Minecraft.getInstance().getResourceManager().getResource(own).isPresent();
        }
        return present;
    }

    // Texture lookup
    ResourceLocation texture(int fieldFill) {
        if (alternate != null && Config.creativeToolsLook() == Config.ToolsLook.ALTERNATE && alternate.present()) {
            return alternate.texture(fieldFill);
        }
        if (!resolved) {
            resolved = true;
            ownFromPack = PackArt.fromPack(own);
            packSheet = CreativePageButton.packSheet();
        }
        if (ownFromPack) {
            return own;
        }
        if (packSheet != null && !failed) {
            if (!ready || readyFor != fieldFill) {
                if (!build(fieldFill)) {
                    failed = true;
                    return recolored.texture(MenuPixels.palette());
                }
                ready = true;
                readyFor = fieldFill;
            }
            return built;
        }
        return recolored.texture(MenuPixels.palette());
    }

    void invalidate() {
        resolved = false;
        ready = false;
        failed = false;
        present = null;
        recolored.invalidate();
        if (alternate != null) {
            alternate.invalidate();
        }
        Minecraft.getInstance().getTextureManager().release(built);
    }

    // Sheet building
    private boolean build(int fieldFill) {
        Minecraft mc = Minecraft.getInstance();
        try (InputStream ownIn = mc.getResourceManager().open(own);
                NativeImage art = NativeImage.read(ownIn);
                InputStream packIn = mc.getResourceManager().open(packSheet);
                NativeImage pack = NativeImage.read(packIn)) {
            int scale = Math.max(1, pack.getWidth() / 256);
            int[][] frame = { frame(pack, scale, 0), frame(pack, scale, HOVER_PAIR_U) };
            int[] glyph = { glyph(pack, scale, 0), glyph(pack, scale, HOVER_PAIR_U) };
            int disabled = glyphColor(pack, scale, 0, DISABLED_PAIR_V);
            int field = toAbgr(fieldFill);
            int[] merged = { disabled != 0 ? disabled : mix(glyph[0], field, 0.5f), glyph[1] };

            NativeImage out = new NativeImage(sheetW, sheetH, true);
            for (int c = 0; c < cells.length; c++) {
                Cell cell = cells[c];
                int hover = cell == Cell.BUTTON_HOVER || cell == Cell.GLYPH_HOVER ? 1 : 0;
                for (int y = 0; y < sheetH; y++) {
                    for (int x = 0; x < cellW; x++) {
                        int sx = c * cellW + x;
                        int src = sx < art.getWidth() && y < art.getHeight() ? art.getPixelRGBA(sx, y) : 0;
                        boolean opaque = (src >>> 24) != 0;
                        int color;
                        if (cell == Cell.GLYPH || cell == Cell.GLYPH_HOVER) {
                            color = opaque ? merged[hover] : 0;
                        } else {
                            boolean interior = x >= 1 && x < cellW - 1 && y >= 1 && y < sheetH - 1;
                            boolean glyphPixel = interior && opaque && rgb(src) != OWN_FILL;
                            color = glyphPixel ? glyph[hover] : frame[hover][y * cellW + x];
                        }
                        out.setPixelRGBA(sx, y, color);
                    }
                }
            }
            mc.getTextureManager().register(built, new DynamicTexture(out));
            return true;
        } catch (Exception e) {
            GuardLog.report("Could not build the creative tool buttons from " + packSheet, e);
            return false;
        }
    }

    // Pack frame and glyph sampling
    private int[] frame(NativeImage pack, int scale, int pairU) {
        int fill = at(pack, scale, pairU + EDGE, EDGE);
        int[] out = new int[cellW * sheetH];
        for (int y = 0; y < sheetH; y++) {
            int sy = y < EDGE ? y : y >= sheetH - EDGE ? PAIR_H - (sheetH - y) : -1;
            for (int x = 0; x < cellW; x++) {
                int sx = x < EDGE ? x : x >= cellW - EDGE ? PAIR_W - (cellW - x) : -1;
                out[y * cellW + x] = sx < 0 && sy < 0 ? fill
                        : at(pack, scale, pairU + (sx < 0 ? EDGE : sx), sy < 0 ? EDGE : sy);
            }
        }
        return out;
    }

    private static int glyph(NativeImage pack, int scale, int pairU) {
        int best = glyphColor(pack, scale, pairU, 0);
        if (best != 0) {
            return best;
        }
        int fill = at(pack, scale, pairU + EDGE, EDGE);
        int r = fill & 0xFF;
        int g = (fill >>> 8) & 0xFF;
        int b = (fill >>> 16) & 0xFF;
        return r * 299 + g * 587 + b * 114 > 128_000 ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static int glyphColor(NativeImage pack, int scale, int pairU, int pairV) {
        if (pack.getHeight() < (pairV + PAIR_H) * scale) {
            return 0;
        }
        int fill = at(pack, scale, pairU + EDGE, pairV + EDGE);
        Map<Integer, Integer> counts = new HashMap<>();
        for (int y = pairV + EDGE; y < pairV + PAIR_H - EDGE; y++) {
            for (int x = EDGE; x < PAIR_W / 2 - EDGE; x++) {
                int c = at(pack, scale, pairU + x, y);
                if ((c >>> 24) != 0 && c != fill) {
                    counts.merge(c, 1, Integer::sum);
                }
            }
        }
        int best = 0;
        int bestCount = 0;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return bestCount > 0 ? best : 0;
    }

    // Pixel helpers
    private static int at(NativeImage image, int scale, int x, int y) {
        int px = Math.min(image.getWidth() - 1, x * scale);
        int py = Math.min(image.getHeight() - 1, y * scale);
        return image.getPixelRGBA(px, py);
    }

    private static int rgb(int abgr) {
        return ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >>> 16) & 0xFF);
    }

    private static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int ca = (a >>> shift) & 0xFF;
            int cb = (b >>> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    private static int toAbgr(int argb) {
        return (argb & 0xFF00FF00) | ((argb >>> 16) & 0xFF) | ((argb & 0xFF) << 16);
    }
}
