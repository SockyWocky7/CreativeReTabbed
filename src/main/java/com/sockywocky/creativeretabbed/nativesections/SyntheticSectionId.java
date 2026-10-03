package com.sockywocky.creativeretabbed.nativesections;

import java.util.Locale;
import java.util.function.Predicate;

public final class SyntheticSectionId {

    // Construction
    private SyntheticSectionId() {
    }

    // Id building
    public static String of(String tabId, String firstItemId, Predicate<String> taken) {
        int colon = tabId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : tabId.substring(0, colon);
        String path = colon < 0 ? tabId : tabId.substring(colon + 1);
        String base = namespace + ":" + path + "_" + sanitize(firstItemId);
        String candidate = base;
        for (int n = 2; taken.test(candidate); n++) {
            candidate = base + "_" + n;
        }
        return candidate;
    }

    // Helpers
    private static String sanitize(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return "section";
        }
        return itemId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }
}
