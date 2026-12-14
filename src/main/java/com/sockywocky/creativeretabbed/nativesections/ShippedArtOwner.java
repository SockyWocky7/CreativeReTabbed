package com.sockywocky.creativeretabbed.nativesections;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

public final class ShippedArtOwner {

    // Constants
    private static final Set<String> SHARED_NAMESPACES = Set.of("minecraft", "c", "neoforge", "forge", "fabric");
    private static final Set<String> PLACEHOLDER_STEMS = Set.of("default", "placeholder", "empty", "blank", "missing");

    // Construction
    private ShippedArtOwner() {}

    // Ownership
    public static String ownerOf(String fileNamespace, String path, Predicate<String> knownNamespace) {
        if (!inBannerFolder(path) || fileName(path).contains("banner")) {
            return fileNamespace;
        }
        String stem = stem(path);
        if (stem.isEmpty() || stem.equals(fileNamespace) || SHARED_NAMESPACES.contains(stem)
                || !knownNamespace.test(stem)) {
            return fileNamespace;
        }
        return stem;
    }

    public static boolean isPlaceholder(String path) {
        String file = fileName(path).replaceFirst("\\.png$", "");
        String bare = file.replaceFirst("^banner_", "").replaceFirst("_banner$", "");
        return PLACEHOLDER_STEMS.contains(bare);
    }

    // Name helpers
    public static String stem(String path) {
        return fileName(path).replaceFirst("\\.png$", "")
                .replaceFirst("^(section_banner_|banner_)", "")
                .replaceFirst("(_section_banner|_banner)$", "")
                .replaceAll("^[_-]+|[_-]+$", "");
    }

    private static boolean inBannerFolder(String path) {
        int cut = path.lastIndexOf('/');
        if (cut <= 0) {
            return false;
        }
        String parent = path.substring(path.lastIndexOf('/', cut - 1) + 1, cut).toLowerCase(Locale.ROOT);
        return parent.contains("banner");
    }

    private static String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
    }
}
