package com.sockywocky.creativeretabbed.nativesections;

import java.util.List;

public final class BannerMatcher {
    private BannerMatcher() {}

    public record Match(String path, String key) {}

    public static Match unique(List<String> paths, List<String> items) {
        Match result = null;
        for (String path : paths) {
            String file = path.substring(path.lastIndexOf('/') + 1);
            String key = file.replaceFirst("\\.png$", "")
                    .replaceFirst("^(section_banner_|banner_)", "")
                    .replaceFirst("(_section_banner|_banner)$", "");
            if (key.isEmpty() || key.equals("banner") || key.equals("section")) continue;
            if (items.stream().noneMatch(item -> item.equals(key) || item.startsWith(key + "_")
                    || item.endsWith("_" + key))) continue;
            if (result != null) return null;
            result = new Match(path, key);
        }
        return result;
    }
}
