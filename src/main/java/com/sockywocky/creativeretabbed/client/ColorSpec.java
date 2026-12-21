package com.sockywocky.creativeretabbed.client;

public record ColorSpec(int color1, Integer color2, Direction direction, Style style, GradientSpec ext) {

    // Gradient types
    public enum Direction { VERTICAL, HORIZONTAL, DIAGONAL_UP, DIAGONAL_DOWN }

    public enum Style { SMOOTH, DITHER_2X2, DITHER_4X4, DITHER_TRICOLOR, DITHER_QUADCOLOR }

    // Defaults for new gradients

    // Construction
    public ColorSpec(int color1, Integer color2, Direction direction, Style style) {
        this(color1, color2, direction, style, null);
    }

    // Queries
    public static ColorSpec solid(int argb) {
        return new ColorSpec(argb, null, Direction.VERTICAL, Style.SMOOTH);
    }

    public boolean isGradient() {
        return color2 != null;
    }

    public boolean isLayered() {
        return ext != null;
    }
}
