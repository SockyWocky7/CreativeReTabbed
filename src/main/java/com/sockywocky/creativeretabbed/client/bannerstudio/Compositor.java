package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

public final class Compositor {

    // Quality levels
    public enum Quality { PREVIEW, EXPORT }

    // Constants
    private static final float FIELD_BACKGROUND_DROP = 0.35f;
    private static final float[] PREVIEW_OFFSETS = {0.5f};
    private static final float[] EXPORT_OFFSETS = {0.25f, 0.75f};
    private static final int GRID_STEP = 4;

    // Construction
    private Compositor() {}

    // Composing
    public static int[] compose(StudioDoc doc, WallLayout layout, TileSet tiles, int outW, int outH,
            Quality quality, BooleanSupplier cancelled) {
        Job job = new Job(doc, layout, tiles, outW, outH, quality);
        int[] out = new int[outW * outH];
        AtomicBoolean stop = new AtomicBoolean();
        IntStream rows = IntStream.range(0, outH);
        if (quality == Quality.EXPORT) {
            rows = rows.parallel();
        }
        rows.forEach(y -> {
            if (stop.get()) {
                return;
            }
            if (cancelled.getAsBoolean()) {
                stop.set(true);
                return;
            }
            job.row(y, out);
        });
        return stop.get() ? null : out;
    }

    // Per-render working state
    private static final class Job {

        // State
        private final StudioDoc doc;
        private final WallLayout layout;
        private final TileSet tiles;
        private final int outW;
        private final int outH;
        private final float[] offsets;
        private final float sx;
        private final float sy;
        private final ColorField field;
        private final TileLook look;
        private final Recolor.Adjust adjust;
        private final Map<WallLayout.Placed, int[]> perTile = new ConcurrentHashMap<>();
        private final float[] grid;
        private final int gridW;
        private final int gridH;
        private final float pxPerCanvas;

        // Construction
        Job(StudioDoc doc, WallLayout layout, TileSet tiles, int outW, int outH, Quality quality) {
            this.doc = doc;
            this.layout = layout;
            this.tiles = tiles;
            this.outW = outW;
            this.outH = outH;
            this.offsets = quality == Quality.EXPORT ? EXPORT_OFFSETS : PREVIEW_OFFSETS;
            this.sx = doc.canvasW() / (float) outW;
            this.sy = doc.canvasH() / (float) outH;
            this.pxPerCanvas = outW / (float) doc.canvasW();
            this.field = new ColorField(doc.points(), doc.smoothness(), doc.canvasW(), doc.canvasH(),
                    doc.blend());
            this.look = doc.look();
            this.adjust = doc.adjust();
            boolean needGrid = doc.sampling() == StudioDoc.Sampling.CONTINUOUS
                    || doc.background() == StudioDoc.Background.FIELD;
            if (needGrid) {
                gridW = (outW + GRID_STEP - 1) / GRID_STEP + 1;
                gridH = (outH + GRID_STEP - 1) / GRID_STEP + 1;
                grid = new float[gridW * gridH * 3];
                float[] lab = new float[3];
                for (int gy = 0; gy < gridH; gy++) {
                    for (int gx = 0; gx < gridW; gx++) {
                        field.labInto(gx * GRID_STEP / (float) outW, gy * GRID_STEP / (float) outH, lab);
                        int i = (gy * gridW + gx) * 3;
                        grid[i] = lab[0];
                        grid[i + 1] = lab[1];
                        grid[i + 2] = lab[2];
                    }
                }
            } else {
                grid = null;
                gridW = 0;
                gridH = 0;
            }
        }

        // Color sampling
        private void fieldAt(float ox, float oy, float[] lab) {
            if (grid == null) {
                field.labInto(ox / outW, oy / outH, lab);
                return;
            }
            float gx = Math.min(gridW - 1.001f, Math.max(0f, ox / GRID_STEP));
            float gy = Math.min(gridH - 1.001f, Math.max(0f, oy / GRID_STEP));
            int x0 = (int) gx;
            int y0 = (int) gy;
            float fx = gx - x0;
            float fy = gy - y0;
            for (int c = 0; c < 3; c++) {
                float a = grid[(y0 * gridW + x0) * 3 + c];
                float b = grid[(y0 * gridW + x0 + 1) * 3 + c];
                float d = grid[((y0 + 1) * gridW + x0) * 3 + c];
                float e = grid[((y0 + 1) * gridW + x0 + 1) * 3 + c];
                lab[c] = (a + (b - a) * fx) * (1 - fy) + (d + (e - d) * fx) * fy;
            }
        }

        // Tile and background pixels
        private int[] tileImage(WallLayout.Placed t, TileSet.Tile mask) {
            return perTile.computeIfAbsent(t, k -> {
                float[] c = layout.toCanvas(k.x() + k.w() / 2f, k.y() + WallLayout.ROW_H / 2f);
                float[] lab = field.labAt(c[0] / doc.canvasW(), c[1] / doc.canvasH());
                int f = Oklab.toArgb(lab[0], lab[1], lab[2], 255);
                int w = mask == null ? k.w() : mask.w();
                int[] img = new int[w * WallLayout.ROW_H];
                for (int y = 0; y < WallLayout.ROW_H; y++) {
                    for (int x = 0; x < w; x++) {
                        img[y * w + x] = Recolor.adjust(TileRaster.pixel(look, maskOrBlank(mask, w), x, y, f), adjust);
                    }
                }
                return img;
            });
        }

        private static TileSet.Tile maskOrBlank(TileSet.Tile mask, int w) {
            return mask != null ? mask : new TileSet.Tile(w, WallLayout.ROW_H, new boolean[w * WallLayout.ROW_H]);
        }

        private int background(float ox, float oy, float[] lab) {
            switch (doc.background()) {
                case TRANSPARENT:
                    return 0;
                case SOLID:
                    return doc.backgroundColor();
                default:
                    fieldAt(ox, oy, lab);
                    return Oklab.toArgb(Math.max(0f, lab[0] - FIELD_BACKGROUND_DROP), lab[1], lab[2], 255);
            }
        }

        private int sample(float ox, float oy, float[] lab) {
            float cxp = ox * sx;
            float cyp = oy * sy;
            WallLayout.Hit hit = layout.hit(cxp, cyp);
            if (hit == null) {
                return background(ox, oy, lab);
            }
            TileSet.Tile mask = tiles.get(hit.tile().name());
            int w = mask == null ? hit.tile().w() : mask.w();
            int ix = Math.min(w - 1, Math.max(0, (int) hit.localX()));
            int iy = Math.min(WallLayout.ROW_H - 1, Math.max(0, (int) hit.localY()));
            int color;
            if (doc.sampling() == StudioDoc.Sampling.PER_BANNER) {
                color = tileImage(hit.tile(), mask)[iy * w + ix];
            } else {
                fieldAt(ox, oy, lab);
                int f = Oklab.toArgb(lab[0], lab[1], lab[2], 255);
                color = Recolor.adjust(TileRaster.pixel(look, maskOrBlank(mask, w), ix, iy, f), adjust);
            }
            int alpha = color >>> 24;
            if (alpha == 255) {
                return color;
            }
            return over(color, background(ox, oy, new float[3]));
        }

        // Mask coverage
        private float coverage(float ox, float oy) {
            if (doc.mask() == StudioDoc.Mask.RECT) {
                return 1f;
            }
            float px = ox * sx;
            float py = oy * sy;
            float w = doc.canvasW();
            float h = doc.canvasH();
            float sd;
            if (doc.mask() == StudioDoc.Mask.CIRCLE) {
                float r = Math.min(w, h) / 2f;
                sd = (float) Math.hypot(px - w / 2f, py - h / 2f) - r;
            } else {
                float r = doc.cornerRadius() * Math.min(w, h);
                float qx = Math.abs(px - w / 2f) - (w / 2f - r);
                float qy = Math.abs(py - h / 2f) - (h / 2f - r);
                float outside = (float) Math.hypot(Math.max(qx, 0f), Math.max(qy, 0f));
                sd = outside + Math.min(Math.max(qx, qy), 0f) - r;
            }
            return Math.max(0f, Math.min(1f, 0.5f - sd * pxPerCanvas));
        }

        // Row rendering
        void row(int y, int[] out) {
            float[] lab = new float[3];
            boolean single = offsets.length == 1;
            for (int x = 0; x < outW; x++) {
                float cov = coverage(x + 0.5f, y + 0.5f);
                if (cov <= 0f) {
                    out[y * outW + x] = 0;
                    continue;
                }
                // Take one sample or average the supersamples
                int color;
                if (single) {
                    color = sample(x + offsets[0], y + offsets[0], lab);
                } else {
                    float r = 0;
                    float g = 0;
                    float b = 0;
                    float a = 0;
                    for (float oy : offsets) {
                        for (float ox : offsets) {
                            int c = sample(x + ox, y + oy, lab);
                            float ca = (c >>> 24) / 255f;
                            r += Oklab.srgbToLinear(c >> 16) * ca;
                            g += Oklab.srgbToLinear(c >> 8) * ca;
                            b += Oklab.srgbToLinear(c) * ca;
                            a += ca;
                        }
                    }
                    if (a <= 0f) {
                        color = 0;
                    } else {
                        int n = offsets.length * offsets.length;
                        color = (Math.round(a / n * 255f) << 24) | (Oklab.linearToSrgb(r / a) << 16)
                                | (Oklab.linearToSrgb(g / a) << 8) | Oklab.linearToSrgb(b / a);
                    }
                }
                if (cov < 1f) {
                    int alpha = Math.round((color >>> 24) * cov);
                    color = (alpha << 24) | (color & 0xFFFFFF);
                }
                out[y * outW + x] = color;
            }
        }
    }

    // Alpha compositing
    static int over(int src, int dst) {
        float sa = (src >>> 24) / 255f;
        float da = (dst >>> 24) / 255f;
        float oa = sa + da * (1 - sa);
        if (oa <= 0f) {
            return 0;
        }
        int[] shifts = {16, 8, 0};
        int out = Math.round(oa * 255f) << 24;
        for (int s : shifts) {
            float sc = Oklab.srgbToLinear(src >> s);
            float dc = Oklab.srgbToLinear(dst >> s);
            float oc = (sc * sa + dc * da * (1 - sa)) / oa;
            out |= Oklab.linearToSrgb(oc) << s;
        }
        return out;
    }
}
