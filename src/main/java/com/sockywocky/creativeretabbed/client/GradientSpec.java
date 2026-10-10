package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public record GradientSpec(List<Stop> stops, Shape shape, float ax, float ay, float bx, float by,
        Pattern pattern, int tones, boolean fine, Blend blend) {

    // Stop and option types
    public record Stop(float pos, int argb) {}

    public enum Shape { LINEAR, MIRROR, RADIAL }

    public enum Pattern { SMOOTH, BANDS, BAYER_2, BAYER_4, BAYER_8, NOISE }

    public enum Blend { RGB, OKLAB, HUE }

    // Constants
    public static final int MAX_STOPS = 6;
    private static final String PREFIX = "v2:";

    // Construction
    public GradientSpec {
        List<Stop> copy = new ArrayList<>(stops.size());
        for (Stop s : stops) {
            copy.add(new Stop(round(clamp01(s.pos())), s.argb()));
        }
        copy.sort(Comparator.comparingDouble(Stop::pos));
        if (copy.isEmpty()) {
            copy.add(new Stop(0f, 0xFFFFFFFF));
        }
        if (copy.size() == 1) {
            copy.add(new Stop(1f, copy.get(0).argb()));
        }
        stops = List.copyOf(copy);
        ax = round(clampEnd(ax));
        ay = round(clampEnd(ay));
        bx = round(clampEnd(bx));
        by = round(clampEnd(by));
        tones = tones <= 0 ? 0 : Math.max(2, Math.min(16, tones));
    }

    // Factories
    public static GradientSpec of(List<Stop> stops) {
        return new GradientSpec(stops, Shape.LINEAR, 0f, 0.5f, 1f, 0.5f, Pattern.SMOOTH, 0, false, Blend.RGB);
    }

    // Queries
    public int firstColor() {
        return stops.get(0).argb();
    }

    public int lastColor() {
        return stops.get(stops.size() - 1).argb();
    }

    public boolean needsPixelText() {
        return fine || (pattern != Pattern.SMOOTH && pattern != Pattern.BANDS);
    }

    public boolean variesVertically() {
        return shape != Shape.LINEAR || Math.abs(by - ay) > 1e-4f;
    }

    public float angleDegrees() {
        double deg = Math.toDegrees(Math.atan2(by - ay, bx - ax));
        return (float) ((deg % 360 + 360) % 360);
    }

    public float spread() {
        double th = Math.atan2(by - ay, bx - ax);
        double len = Math.hypot(bx - ax, by - ay);
        return (float) switch (shape) {
            case LINEAR -> len / span(th);
            case MIRROR -> len / (span(th) / 2);
            case RADIAL -> len / 0.5;
        };
    }

    // Copy with one field changed
    public GradientSpec withStops(List<Stop> value) {
        return new GradientSpec(value, shape, ax, ay, bx, by, pattern, tones, fine, blend);
    }

    public GradientSpec withEnds(float nax, float nay, float nbx, float nby) {
        return new GradientSpec(stops, shape, nax, nay, nbx, nby, pattern, tones, fine, blend);
    }

    public GradientSpec withPattern(Pattern value) {
        return new GradientSpec(stops, shape, ax, ay, bx, by, value, tones, fine, blend);
    }

    public GradientSpec withTones(int value) {
        return new GradientSpec(stops, shape, ax, ay, bx, by, pattern, value, fine, blend);
    }

    public GradientSpec withFine(boolean value) {
        return new GradientSpec(stops, shape, ax, ay, bx, by, pattern, tones, value, blend);
    }

    public GradientSpec withBlend(Blend value) {
        return new GradientSpec(stops, shape, ax, ay, bx, by, pattern, tones, fine, value);
    }

    public GradientSpec withShape(Shape value) {
        if (value == shape) {
            return this;
        }
        boolean wasCentered = shape != Shape.LINEAR;
        boolean centered = value != Shape.LINEAR;
        float nax = ax;
        float nay = ay;
        if (!wasCentered && centered) {
            nax = (ax + bx) / 2f;
            nay = (ay + by) / 2f;
        } else if (wasCentered && !centered) {
            nax = 2 * ax - bx;
            nay = 2 * ay - by;
        }
        return new GradientSpec(stops, value, nax, nay, bx, by, pattern, tones, fine, blend);
    }

    // Placement
    public GradientSpec withAngle(float degrees) {
        float s = spread();
        return placed(Math.toRadians(degrees), s > 0.01f ? s : 1f);
    }

    public GradientSpec withSpread(float value) {
        return placed(Math.atan2(by - ay, bx - ax), value);
    }

    public GradientSpec pointing(float degrees) {
        Shape s = shape == Shape.RADIAL ? Shape.LINEAR : shape;
        GradientSpec centered = new GradientSpec(stops, s, 0.5f, 0.5f, 0.5f, 0.5f, pattern, tones, fine, blend);
        return centered.placed(Math.toRadians(degrees), 1f);
    }

    public GradientSpec reversed() {
        List<Stop> flipped = new ArrayList<>(stops.size());
        for (Stop s : stops) {
            flipped.add(new Stop(1f - s.pos(), s.argb()));
        }
        return withStops(flipped);
    }

    // Helpers
    private GradientSpec placed(double th, float spread) {
        float ux = (float) Math.cos(th);
        float uy = (float) Math.sin(th);
        if (shape == Shape.LINEAR) {
            float cx = (ax + bx) / 2f;
            float cy = (ay + by) / 2f;
            float half = (float) (spread * span(th) / 2);
            return withEnds(cx - ux * half, cy - uy * half, cx + ux * half, cy + uy * half);
        }
        float r = shape == Shape.MIRROR ? (float) (spread * span(th) / 2) : spread * 0.5f;
        return withEnds(ax, ay, ax + ux * r, ay + uy * r);
    }

    private static double span(double th) {
        return Math.abs(Math.cos(th)) + Math.abs(Math.sin(th));
    }

    // Conversion to and from ColorSpec
    public static GradientSpec fromLegacy(ColorSpec spec) {
        if (spec.ext() != null) {
            return spec.ext();
        }
        int c2 = spec.isGradient() ? spec.color2() : spec.color1();
        List<Stop> stops = List.of(new Stop(0f, spec.color1()), new Stop(1f, c2));
        float[] ends = switch (spec.direction()) {
            case VERTICAL -> new float[] {0.5f, 0f, 0.5f, 1f};
            case HORIZONTAL -> new float[] {0f, 0.5f, 1f, 0.5f};
            case DIAGONAL_DOWN -> new float[] {0f, 0f, 1f, 1f};
            case DIAGONAL_UP -> new float[] {0f, 1f, 1f, 0f};
        };
        Pattern pattern;
        int tones;
        switch (spec.style()) {
            case DITHER_2X2 -> { pattern = Pattern.BAYER_2; tones = 2; }
            case DITHER_4X4 -> { pattern = Pattern.BAYER_4; tones = 2; }
            case DITHER_TRICOLOR -> { pattern = Pattern.BAYER_4; tones = 3; }
            case DITHER_QUADCOLOR -> { pattern = Pattern.BAYER_4; tones = 4; }
            default -> { pattern = Pattern.SMOOTH; tones = 4; }
        }
        return new GradientSpec(stops, Shape.LINEAR, ends[0], ends[1], ends[2], ends[3], pattern, tones, false,
                Blend.RGB);
    }

    // Legacy style mapping
    public ColorSpec toColorSpec() {
        return new ColorSpec(firstColor(), lastColor(), nearestDirection(), nearestStyle(), this);
    }

    private ColorSpec.Direction nearestDirection() {
        int octant = Math.round(angleDegrees() / 45f) % 8;
        return switch (octant) {
            case 1, 5 -> ColorSpec.Direction.DIAGONAL_DOWN;
            case 2, 6 -> ColorSpec.Direction.VERTICAL;
            case 3, 7 -> ColorSpec.Direction.DIAGONAL_UP;
            default -> ColorSpec.Direction.HORIZONTAL;
        };
    }

    private ColorSpec.Style nearestStyle() {
        return switch (pattern) {
            case SMOOTH -> ColorSpec.Style.SMOOTH;
            case BAYER_2 -> ColorSpec.Style.DITHER_2X2;
            default -> tones == 3 ? ColorSpec.Style.DITHER_TRICOLOR
                    : tones >= 4 || tones == 0 ? ColorSpec.Style.DITHER_QUADCOLOR
                    : ColorSpec.Style.DITHER_4X4;
        };
    }

    // Token encoding
    public static boolean isToken(String raw) {
        return raw != null && raw.trim().startsWith(PREFIX);
    }

    public String encode() {
        StringBuilder out = new StringBuilder(PREFIX);
        out.append("s:").append(shape.name().charAt(0));
        out.append(";a:").append(num(ax)).append(',').append(num(ay));
        out.append(";b:").append(num(bx)).append(',').append(num(by));
        out.append(";p:").append(pattern.name());
        out.append(";n:").append(tones);
        out.append(";f:").append(fine ? 1 : 0);
        out.append(";m:").append(blend.name());
        out.append(";c:");
        for (int i = 0; i < stops.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(String.format(Locale.ROOT, "%08X", stops.get(i).argb())).append('@').append(num(stops.get(i).pos()));
        }
        return out.toString();
    }

    public static GradientSpec decode(String raw) {
        if (!isToken(raw)) {
            return null;
        }
        // Defaults
        Shape shape = Shape.LINEAR;
        float[] a = {0f, 0.5f};
        float[] b = {1f, 0.5f};
        Pattern pattern = Pattern.SMOOTH;
        int tones = 0;
        boolean fine = false;
        Blend blend = Blend.RGB;
        List<Stop> stops = new ArrayList<>();
        try {
            for (String part : raw.trim().substring(PREFIX.length()).split(";")) {
                int at = part.indexOf(':');
                if (at < 0) {
                    return null;
                }
                String key = part.substring(0, at).trim();
                String value = part.substring(at + 1).trim();
                switch (key) {
                    case "s" -> shape = switch (value) {
                        case "M" -> Shape.MIRROR;
                        case "R" -> Shape.RADIAL;
                        default -> Shape.LINEAR;
                    };
                    case "a" -> a = pair(value);
                    case "b" -> b = pair(value);
                    case "p" -> pattern = Pattern.valueOf(value.toUpperCase(Locale.ROOT));
                    case "n" -> tones = Integer.parseInt(value);
                    case "f" -> fine = "1".equals(value);
                    case "m" -> blend = Blend.valueOf(value.toUpperCase(Locale.ROOT));
                    case "c" -> {
                        for (String stop : value.split(",")) {
                            int sep = stop.indexOf('@');
                            if (sep < 0) {
                                return null;
                            }
                            Integer argb = ColorUtil.parseHex(stop.substring(0, sep));
                            if (argb == null) {
                                return null;
                            }
                            stops.add(new Stop(Float.parseFloat(stop.substring(sep + 1).trim()), argb));
                        }
                    }
                    default -> { }
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        // Reject empty or oversized gradients
        if (stops.isEmpty() || stops.size() > MAX_STOPS || a == null || b == null) {
            return null;
        }
        return new GradientSpec(stops, shape, a[0], a[1], b[0], b[1], pattern, tones, fine, blend);
    }

    // Token parsing helpers
    private static float[] pair(String value) {
        String[] xy = value.split(",");
        if (xy.length != 2) {
            return null;
        }
        return new float[] {Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim())};
    }

    private static String num(float f) {
        String s = String.format(Locale.ROOT, "%.4f", f);
        s = s.indexOf('.') >= 0 ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
        return "-0".equals(s) ? "0" : s;
    }

    private static float round(float f) {
        return Math.round(f * 10000f) / 10000f;
    }

    private static float clamp01(float f) {
        return Math.max(0f, Math.min(1f, f));
    }

    private static float clampEnd(float f) {
        return Math.max(-4f, Math.min(5f, f));
    }
}
