package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.List;

public final class ColorField {

    // Point data
    public record Point(float x, float y, int argb, float spread) {}

    public enum Blend { OKLAB, HUE }

    // Point arrays
    private final float[] xs;
    private final float[] ys;
    private final float[] spreads;
    private final float[][] labs;
    private final float[][] hsvs;

    // Settings
    private final Blend blend;
    private final float smoothness;
    private final float sx;
    private final float sy;

    // Construction
    public ColorField(List<Point> points, float smoothness, int canvasW, int canvasH) {
        this(points, smoothness, canvasW, canvasH, Blend.OKLAB);
    }

    public ColorField(List<Point> points, float smoothness, int canvasW, int canvasH, Blend blend) {
        this.blend = blend;
        int n = points.size();
        hsvs = new float[n][];
        xs = new float[n];
        ys = new float[n];
        spreads = new float[n];
        labs = new float[n][];
        for (int i = 0; i < n; i++) {
            Point p = points.get(i);
            xs[i] = p.x();
            ys[i] = p.y();
            spreads[i] = p.spread();
            labs[i] = Oklab.toLab(p.argb());
            hsvs[i] = Hsv.of(p.argb());
        }
        this.smoothness = smoothness;
        float shortSide = Math.max(1, Math.min(canvasW, canvasH));
        sx = canvasW / shortSide;
        sy = canvasH / shortSide;
    }

    // Sampling
    public float[] labAt(float nx, float ny) {
        float[] out = new float[3];
        labInto(nx, ny, out);
        return out;
    }

    public void labInto(float nx, float ny, float[] out) {
        if (blend == Blend.HUE) {
            hueInto(nx, ny, out);
            return;
        }
        double wsum = 0;
        double l = 0;
        double a = 0;
        double b = 0;
        for (int i = 0; i < xs.length; i++) {
            double d = Math.hypot((nx - xs[i]) * sx, (ny - ys[i]) * sy);
            double w = Math.pow(spreads[i] / Math.max(d, 1e-4), smoothness);
            wsum += w;
            l += labs[i][0] * w;
            a += labs[i][1] * w;
            b += labs[i][2] * w;
        }
        if (wsum <= 0 || !Double.isFinite(wsum)) {
            out[0] = 0.5f;
            out[1] = 0f;
            out[2] = 0f;
            return;
        }
        out[0] = (float) (l / wsum);
        out[1] = (float) (a / wsum);
        out[2] = (float) (b / wsum);
    }

    // Hue blending
    private void hueInto(float nx, float ny, float[] out) {
        double wsum = 0;
        double hx = 0;
        double hy = 0;
        double sat = 0;
        double val = 0;
        for (int i = 0; i < xs.length; i++) {
            double d = Math.hypot((nx - xs[i]) * sx, (ny - ys[i]) * sy);
            double w = Math.pow(spreads[i] / Math.max(d, 1e-4), smoothness);
            double angle = hsvs[i][0] * Math.PI * 2;
            double hw = w * hsvs[i][1];
            hx += Math.cos(angle) * hw;
            hy += Math.sin(angle) * hw;
            sat += hsvs[i][1] * w;
            val += hsvs[i][2] * w;
            wsum += w;
        }
        if (wsum <= 0 || !Double.isFinite(wsum)) {
            out[0] = 0.5f;
            out[1] = 0f;
            out[2] = 0f;
            return;
        }
        double h = Math.atan2(hy, hx) / (Math.PI * 2);
        if (h < 0) {
            h += 1;
        }
        float[] lab = Oklab.toLab(Hsv.toArgb((float) h, (float) (sat / wsum), (float) (val / wsum)));
        out[0] = lab[0];
        out[1] = lab[1];
        out[2] = lab[2];
    }

    // Color output
    public int argbAt(float nx, float ny) {
        float[] lab = labAt(nx, ny);
        return Oklab.toArgb(lab[0], lab[1], lab[2], 255);
    }
}
