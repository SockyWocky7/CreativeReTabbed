package com.sockywocky.creativeretabbed.nativesections;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

public final class NativeSeedCleanup {

    // Constants
    private static final String NATIVE_ANIMATION_PREFIX = "creativeretabbed:native_banner/";

    // Entry type
    public record Entry(String store, String id, String value) {
    }

    // Construction
    private NativeSeedCleanup() {
    }

    // Comparing stored and seeded values
    public static Set<Entry> toDrop(Collection<Entry> stored, Collection<Entry> seeded) {
        Set<Entry> drop = new LinkedHashSet<>();
        for (Entry s : stored) {
            for (Entry seed : seeded) {
                if (s.store().equals(seed.store()) && s.id().equals(seed.id()) && sameValue(s.value(), seed.value())) {
                    drop.add(s);
                    break;
                }
            }
        }
        return drop;
    }

    public static boolean sameValue(String a, String b) {
        if (a == null || b == null) return a == b;
        String x = a.trim();
        String y = b.trim();
        Float fx = parseFloat(x);
        Float fy = parseFloat(y);
        if (fx != null && fy != null) return Math.abs(fx - fy) < 1e-4f;
        return x.equalsIgnoreCase(y);
    }

    public static boolean isNativeAnimationKey(String key) {
        return key != null && key.trim().startsWith(NATIVE_ANIMATION_PREFIX);
    }

    // Helpers
    private static Float parseFloat(String s) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
