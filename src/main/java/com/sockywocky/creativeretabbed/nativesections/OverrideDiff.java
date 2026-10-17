package com.sockywocky.creativeretabbed.nativesections;

import java.util.Objects;

import com.sockywocky.creativeretabbed.client.ColorSpec;

public final class OverrideDiff {

    // Construction
    private OverrideDiff() {
    }

    // Comparisons
    public static boolean sameSpec(ColorSpec a, ColorSpec b) {
        if (a == null || b == null) {
            return a == b;
        }
        if (!Objects.equals(a.ext(), b.ext())) {
            return false;
        }
        if (a.color1() != b.color1() || a.isGradient() != b.isGradient()) {
            return false;
        }
        if (!a.isGradient()) {
            return true;
        }
        return Objects.equals(a.color2(), b.color2()) && a.direction() == b.direction() && a.style() == b.style();
    }

    public static boolean sameFloat(float a, float b) {
        return Math.abs(a - b) < 1e-4f;
    }
}
