package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.ToIntFunction;

public final class WallLayout {

    // Types
    public record Placed(String name, float x, float y, int w) {}

    public record Hit(Placed tile, float localX, float localY) {}

    // Constants
    public static final int ROW_H = 16;
    private static final float SLACK_X = 200f;
    private static final float STAGGER_SPAN = 120f;
    private static final long ROW_MIX = 0x9E3779B97F4A7C15L;

    // State
    private final float cx;
    private final float cy;
    private final float cos;
    private final float sin;
    private final float scale;
    private final float originX;
    private final float originY;
    private final float pitch;
    private final int firstRow;
    private final List<List<Placed>> rows;
    private final List<Placed> tiles;
    private Set<String> names;

    // Construction
    private WallLayout(StudioDoc doc, int firstRow, List<List<Placed>> rows) {
        this.cx = doc.canvasW() / 2f;
        this.cy = doc.canvasH() / 2f;
        double theta = Math.toRadians(doc.rotation());
        this.cos = (float) Math.cos(theta);
        this.sin = (float) Math.sin(theta);
        this.scale = doc.scale();
        this.originX = doc.originX();
        this.originY = doc.originY();
        this.pitch = ROW_H + doc.rowGap();
        this.firstRow = firstRow;
        this.rows = rows;
        List<Placed> all = new ArrayList<>();
        for (List<Placed> row : rows) {
            all.addAll(row);
        }
        this.tiles = Collections.unmodifiableList(all);
    }

    // Building
    public static WallLayout build(StudioDoc doc, List<String> order, ToIntFunction<String> tileWidth) {
        // Wall bounds from the canvas corners
        WallLayout probe = new WallLayout(doc, 0, List.of());
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float[][] corners = {{0, 0}, {doc.canvasW(), 0}, {0, doc.canvasH()}, {doc.canvasW(), doc.canvasH()}};
        for (float[] c : corners) {
            float[] w = probe.toWall(c[0], c[1]);
            minX = Math.min(minX, w[0]);
            maxX = Math.max(maxX, w[0]);
            minY = Math.min(minY, w[1]);
            maxY = Math.max(maxY, w[1]);
        }
        minX -= SLACK_X;
        maxX += SLACK_X;
        float pitch = ROW_H + doc.rowGap();
        int first = (int) Math.floor(minY / pitch) - 1;
        int last = (int) Math.ceil(maxY / pitch) + 1;
        List<List<Placed>> rows = new ArrayList<>(last - first + 1);
        int n = order.size();
        for (int r = first; r <= last; r++) {
            List<Placed> row = new ArrayList<>();
            if (n > 0) {
                SplittableRandom rnd = new SplittableRandom(doc.seed() ^ (r * ROW_MIX));
                float anchor = -doc.stagger() * rnd.nextFloat() * STAGGER_SPAN;
                int start = rnd.nextInt(n);
                float y = r * pitch;
                List<Placed> left = new ArrayList<>();
                float x = anchor;
                for (int i = 1; x > minX; i++) {
                    String name = order.get(Math.floorMod(start - i, n));
                    int w = Math.max(1, tileWidth.applyAsInt(name));
                    x -= doc.colGap() + w;
                    left.add(new Placed(name, x, y, w));
                }
                Collections.reverse(left);
                row.addAll(left);
                x = anchor;
                for (int i = 0; x < maxX; i++) {
                    String name = order.get(Math.floorMod(start + i, n));
                    int w = Math.max(1, tileWidth.applyAsInt(name));
                    row.add(new Placed(name, x, y, w));
                    x += w + doc.colGap();
                }
            }
            rows.add(Collections.unmodifiableList(row));
        }
        return new WallLayout(doc, first, rows);
    }

    // Coordinate conversion
    public float[] toWall(float canvasX, float canvasY) {
        float dx = canvasX - cx;
        float dy = canvasY - cy;
        float rx = dx * cos + dy * sin;
        float ry = -dx * sin + dy * cos;
        return new float[] {rx / scale - originX, ry / scale - originY};
    }

    public float[] toCanvas(float wallX, float wallY) {
        float rx = (wallX + originX) * scale;
        float ry = (wallY + originY) * scale;
        return new float[] {rx * cos - ry * sin + cx, rx * sin + ry * cos + cy};
    }

    // Hit testing
    public Hit hit(float canvasX, float canvasY) {
        float[] w = toWall(canvasX, canvasY);
        return hitWall(w[0], w[1]);
    }

    public Hit hitWall(float wx, float wy) {
        int r = (int) Math.floor(wy / pitch);
        float localY = wy - r * pitch;
        if (localY >= ROW_H) {
            return null;
        }
        int index = r - firstRow;
        if (index < 0 || index >= rows.size()) {
            return null;
        }
        List<Placed> row = rows.get(index);
        int lo = 0;
        int hi = row.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Placed t = row.get(mid);
            if (wx < t.x()) {
                hi = mid - 1;
            } else if (wx >= t.x() + t.w()) {
                lo = mid + 1;
            } else {
                return new Hit(t, wx - t.x(), localY);
            }
        }
        return null;
    }

    // Queries
    public List<Placed> tiles() {
        return tiles;
    }

    public Set<String> names() {
        Set<String> out = names;
        if (out == null) {
            Set<String> built = new LinkedHashSet<>();
            for (Placed t : tiles) {
                built.add(t.name());
            }
            out = Collections.unmodifiableSet(built);
            names = out;
        }
        return out;
    }
}
