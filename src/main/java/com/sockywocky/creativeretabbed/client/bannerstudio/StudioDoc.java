package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

public record StudioDoc(String name, int canvasW, int canvasH, Mask mask, float cornerRadius,
        Background background, int backgroundColor, TileLook look, Sampling sampling, float scale,
        float rotation, float originX, float originY, float rowGap, float colGap, float stagger, long seed,
        boolean onePerMod, List<ColorField.Point> points, float smoothness, Recolor.Adjust adjust,
        ColorField.Blend blend, Pool pool) {

    // Option enums
    public enum Mask { RECT, ROUNDED, CIRCLE }

    public enum Background { TRANSPARENT, SOLID, FIELD }

    public enum Sampling { PER_BANNER, CONTINUOUS }

    public enum Pool { ALL, INSTALLED }

    // Constants
    public static final float DEFAULT_SPREAD = 0.35f;
    public static final int MIN_CANVAS = 16;
    public static final int MAX_CANVAS = 8192;

    // Serialisation and fallbacks
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final ColorField.Point FALLBACK_POINT = new ColorField.Point(0.5f, 0.5f, 0xFFFFFFFF, DEFAULT_SPREAD);

    // Construction
    public StudioDoc {
        points = List.copyOf(points);
    }

    // Defaults
    public static StudioDoc defaults(long seed) {
        List<ColorField.Point> points = List.of(
                new ColorField.Point(0.05f, 0.1f, 0xFF8C3131, DEFAULT_SPREAD),
                new ColorField.Point(0.4f, 0.05f, 0xFF8C6831, DEFAULT_SPREAD),
                new ColorField.Point(0.85f, 0.15f, 0xFF338C31, DEFAULT_SPREAD),
                new ColorField.Point(0.9f, 0.8f, 0xFF31568C, DEFAULT_SPREAD),
                new ColorField.Point(0.25f, 0.9f, 0xFF6F318C, DEFAULT_SPREAD));
        return new StudioDoc("untitled", 1920, 1080, Mask.RECT, 0.12f, Background.SOLID, 0xFF101010,
                TileLook.DEFAULT, Sampling.PER_BANNER, 4.5f, -15f, 0f, 0f, 1f, 1f, 0.6f, seed, true, points, 2.2f,
                Recolor.Adjust.NEUTRAL, ColorField.Blend.HUE, Pool.ALL);
    }

    // Clamping
    private static float clamp(float v, float min, float max, float fallback) {
        if (!Float.isFinite(v)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, v));
    }

    public StudioDoc clamped() {
        List<ColorField.Point> pts = new ArrayList<>(points.size());
        for (ColorField.Point p : points) {
            pts.add(new ColorField.Point(clamp(p.x(), 0f, 1f, 0.5f), clamp(p.y(), 0f, 1f, 0.5f),
                    p.argb() | 0xFF000000, clamp(p.spread(), 0.05f, 2f, DEFAULT_SPREAD)));
        }
        if (pts.isEmpty()) {
            pts.add(FALLBACK_POINT);
        }
        float snappedScale = Math.round(clamp(scale, 1f, 16f, 4.5f) * 10f) / 10f;
        Recolor.Adjust clampedAdjust = new Recolor.Adjust(clamp(adjust.hue(), -180f, 180f, 0f),
                clamp(adjust.saturation(), 0f, 2f, 1f), clamp(adjust.brightness(), -0.5f, 0.5f, 0f),
                clamp(adjust.contrast(), 0.5f, 1.5f, 1f));
        String docName = name == null || name.isBlank() ? "untitled" : name.trim();
        TileLook clampedLook = look == null ? TileLook.DEFAULT : look.clamped();
        return new StudioDoc(docName, Math.max(MIN_CANVAS, Math.min(MAX_CANVAS, canvasW)),
                Math.max(MIN_CANVAS, Math.min(MAX_CANVAS, canvasH)), mask, clamp(cornerRadius, 0f, 0.5f, 0.12f),
                background, backgroundColor | 0xFF000000, clampedLook, sampling, snappedScale,
                clamp(rotation, -90f, 90f, -15f), clamp(originX, -100000f, 100000f, 0f),
                clamp(originY, -100000f, 100000f, 0f), clamp(rowGap, 0f, 8f, 1f), clamp(colGap, 0f, 8f, 1f),
                clamp(stagger, 0f, 1f, 0.6f), seed, onePerMod, pts, clamp(smoothness, 1f, 6f, 2.2f), clampedAdjust,
                blend == null ? ColorField.Blend.HUE : blend,
                pool == null ? Pool.ALL : pool);
    }

    // JSON writing
    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("name", name);
        o.addProperty("canvasW", canvasW);
        o.addProperty("canvasH", canvasH);
        o.addProperty("mask", mask.name());
        o.addProperty("cornerRadius", cornerRadius);
        o.addProperty("background", background.name());
        o.addProperty("backgroundColor", hex(backgroundColor));
        o.add("look", lookJson(look));
        o.addProperty("sampling", sampling.name());
        o.addProperty("scale", scale);
        o.addProperty("rotation", rotation);
        o.addProperty("originX", originX);
        o.addProperty("originY", originY);
        o.addProperty("rowGap", rowGap);
        o.addProperty("colGap", colGap);
        o.addProperty("stagger", stagger);
        o.addProperty("seed", seed);
        o.addProperty("onePerMod", onePerMod);
        JsonArray arr = new JsonArray();
        for (ColorField.Point p : points) {
            JsonObject po = new JsonObject();
            po.addProperty("x", p.x());
            po.addProperty("y", p.y());
            po.addProperty("color", hex(p.argb()));
            po.addProperty("spread", p.spread());
            arr.add(po);
        }
        o.add("points", arr);
        o.addProperty("smoothness", smoothness);
        JsonObject ad = new JsonObject();
        ad.addProperty("hue", adjust.hue());
        ad.addProperty("saturation", adjust.saturation());
        ad.addProperty("brightness", adjust.brightness());
        ad.addProperty("contrast", adjust.contrast());
        o.add("adjust", ad);
        o.addProperty("blend", blend.name());
        o.addProperty("pool", pool.name());
        return GSON.toJson(o);
    }

    // JSON reading
    public static StudioDoc fromJson(String json, long fallbackSeed) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException("unreadable banner studio document", e);
        }
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("banner studio document is not an object");
        }
        JsonObject o = root.getAsJsonObject();
        StudioDoc d = defaults(fallbackSeed);
        List<ColorField.Point> pts = d.points;
        if (o.has("points") && o.get("points").isJsonArray()) {
            pts = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("points")) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject po = e.getAsJsonObject();
                pts.add(new ColorField.Point(num(po, "x", 0.5f), num(po, "y", 0.5f),
                        color(po, "color", 0xFFFFFFFF), num(po, "spread", DEFAULT_SPREAD)));
            }
        }
        Recolor.Adjust a = d.adjust;
        if (o.has("adjust") && o.get("adjust").isJsonObject()) {
            JsonObject ao = o.getAsJsonObject("adjust");
            a = new Recolor.Adjust(num(ao, "hue", 0f), num(ao, "saturation", 1f), num(ao, "brightness", 0f),
                    num(ao, "contrast", 1f));
        }
        return new StudioDoc(str(o, "name", d.name), (int) num(o, "canvasW", d.canvasW),
                (int) num(o, "canvasH", d.canvasH), enumOf(o, "mask", Mask.class, d.mask),
                num(o, "cornerRadius", d.cornerRadius), enumOf(o, "background", Background.class, d.background),
                color(o, "backgroundColor", d.backgroundColor),
                o.has("look") && o.get("look").isJsonObject() ? lookOf(o.getAsJsonObject("look")) : d.look,
                enumOf(o, "sampling", Sampling.class, d.sampling), num(o, "scale", d.scale),
                num(o, "rotation", d.rotation), num(o, "originX", d.originX), num(o, "originY", d.originY),
                num(o, "rowGap", d.rowGap), num(o, "colGap", d.colGap), num(o, "stagger", d.stagger),
                lng(o, "seed", d.seed), bool(o, "onePerMod", d.onePerMod), pts,
                num(o, "smoothness", d.smoothness), a, enumOf(o, "blend", ColorField.Blend.class, d.blend),
                enumOf(o, "pool", Pool.class, d.pool)).clamped();
    }

    // Value helpers
    private static JsonObject lookJson(TileLook l) {
        JsonObject o = new JsonObject();
        o.addProperty("fill", l.fill().name());
        o.addProperty("pattern", l.pattern().name());
        o.addProperty("shade", l.shade());
        o.addProperty("shadeHue", l.shadeHue());
        o.addProperty("box", l.box());
        o.addProperty("boxColor", hex(l.boxColor()));
        o.addProperty("boxOpacity", l.boxOpacity());
        o.addProperty("textMode", l.textMode().name());
        o.addProperty("textTint", l.textTint());
        o.addProperty("textBrightness", l.textBrightness());
        o.addProperty("textColor", hex(l.textColor()));
        o.addProperty("lowerText", l.lowerText());
        o.addProperty("lowerMode", l.lowerMode().name());
        o.addProperty("lowerTint", l.lowerTint());
        o.addProperty("lowerBrightness", l.lowerBrightness());
        o.addProperty("lowerColor", hex(l.lowerColor()));
        o.addProperty("shadow", l.shadow());
        return o;
    }

    private static TileLook lookOf(JsonObject o) {
        TileLook d = TileLook.DEFAULT;
        return new TileLook(enumOf(o, "fill", TileLook.Fill.class, d.fill()),
                enumOf(o, "pattern", TileLook.Pattern.class, d.pattern()), num(o, "shade", d.shade()),
                num(o, "shadeHue", d.shadeHue()),
                bool(o, "box", d.box()), color(o, "boxColor", d.boxColor()), num(o, "boxOpacity", d.boxOpacity()),
                enumOf(o, "textMode", TileLook.TextMode.class, d.textMode()), num(o, "textTint", d.textTint()),
                num(o, "textBrightness", d.textBrightness()), color(o, "textColor", d.textColor()),
                bool(o, "lowerText", d.lowerText()), enumOf(o, "lowerMode", TileLook.TextMode.class, d.lowerMode()),
                num(o, "lowerTint", d.lowerTint()), num(o, "lowerBrightness", d.lowerBrightness()),
                color(o, "lowerColor", d.lowerColor()), bool(o, "shadow", d.shadow())).clamped();
    }

    private static String hex(int argb) {
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    private static float num(JsonObject o, String key, float fallback) {
        try {
            return o.has(key) ? o.get(key).getAsFloat() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static long lng(JsonObject o, String key, long fallback) {
        try {
            return o.has(key) ? o.get(key).getAsLong() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        try {
            return o.has(key) ? o.get(key).getAsBoolean() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String str(JsonObject o, String key, String fallback) {
        try {
            return o.has(key) ? o.get(key).getAsString() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static int color(JsonObject o, String key, int fallback) {
        String s = str(o, key, null);
        if (s == null) {
            return fallback;
        }
        s = s.startsWith("#") ? s.substring(1) : s;
        try {
            long v = Long.parseLong(s, 16);
            return s.length() <= 6 ? (int) (0xFF000000L | v) : (int) v;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E enumOf(JsonObject o, String key, Class<E> type, E fallback) {
        String s = str(o, key, null);
        if (s == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    // Copy-with setters
    public StudioDoc withName(String v) {
        return new StudioDoc(v, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withCanvas(int w, int h) {
        return new StudioDoc(name, w, h, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withMask(Mask v) {
        return new StudioDoc(name, canvasW, canvasH, v, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withCornerRadius(float v) {
        return new StudioDoc(name, canvasW, canvasH, mask, v, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withBackground(Background v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, v, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withLook(TileLook v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, v,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withSampling(Sampling v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                v, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withScale(float v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, v, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withRotation(float v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, v, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withOrigin(float x, float y) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, x, y, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withGaps(float row, float col) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, row, col, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withStagger(float v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, v, seed, onePerMod, points,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withSeed(long v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, v, onePerMod, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withOnePerMod(boolean v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, v, points,
                smoothness, adjust, blend, pool);
    }

    public StudioDoc withPoints(List<ColorField.Point> v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, v,
                smoothness, adjust, blend, pool).clamped();
    }

    public StudioDoc withSmoothness(float v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                v, adjust, blend, pool).clamped();
    }

    public StudioDoc withBlend(ColorField.Blend v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, v, pool);
    }

    public StudioDoc withPool(Pool v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, adjust, blend, v);
    }

    public StudioDoc withAdjust(Recolor.Adjust v) {
        return new StudioDoc(name, canvasW, canvasH, mask, cornerRadius, background, backgroundColor, look,
                sampling, scale, rotation, originX, originY, rowGap, colGap, stagger, seed, onePerMod, points,
                smoothness, v, blend, pool).clamped();
    }
}
