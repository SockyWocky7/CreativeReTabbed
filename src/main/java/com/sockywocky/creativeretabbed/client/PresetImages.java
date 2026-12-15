package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

final class PresetImages {
    private static final String FILE = "file:";
    private static final Pattern PNG_NAME = Pattern.compile("[^/\\\\:\\p{Cntrl}]+\\.png");

    private PresetImages() {}

    static Map<String, String> capture(Path directory, List<String> entries) throws IOException {
        Map<String, String> images = new LinkedHashMap<>();
        for (String entry : entries) {
            String ref = entry.substring(entry.indexOf('=') + 1).trim();
            if (!ref.startsWith(FILE)) {
                continue;
            }
            String name = ref.substring(FILE.length());
            Path path = imagePath(directory, name);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Missing Preset image: " + name);
            }

            if (!images.containsKey(name)) {
                images.put(name, Base64.getEncoder().encodeToString(Files.readAllBytes(path)));
            }
        }
        return images;
    }

    static Map<String, byte[]> decode(Path directory, Map<String, String> images) throws IOException {
        Map<String, byte[]> decoded = new LinkedHashMap<>();
        for (var image : images.entrySet()) {
            imagePath(directory, image.getKey());
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(image.getValue());
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid image data for " + image.getKey(), e);
            }
            if (!RemoteFetch.isReadablePng(bytes)) {
                throw new IOException("Unreadable PNG " + image.getKey());
            }
            decoded.put(image.getKey(), bytes);
        }
        return decoded;
    }

    static void validateRefs(List<String> entries) throws IOException {
        for (String entry : entries) {
            String ref = entry.substring(entry.indexOf('=') + 1).trim();
            if (ref.startsWith(FILE)) {
                validateName(ref.substring(FILE.length()));
            }
        }
    }

    static Map<String, String> restore(Path directory, Map<String, byte[]> images) throws IOException {
        try (Restoration files = new Restoration()) {
            Map<String, String> renamed = files.restore(directory, images);
            files.commit();
            return renamed;
        }
    }

    static final class Restoration implements AutoCloseable {
        private final List<Path> created = new ArrayList<>();

        void commit() {
            created.clear();
        }

        @Override
        public void close() throws IOException {
            IOException failure = null;
            for (Path file : created) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
            if (failure != null) {
                throw failure;
            }
        }

        Map<String, String> restore(Path directory, Map<String, byte[]> images) throws IOException {
            Map<String, String> renamed = new HashMap<>();
            if (images.isEmpty()) {
                return renamed;
            }
            Set<String> stems = new HashSet<>();
            if (Files.isDirectory(directory)) {
                try (var files = Files.list(directory)) {
                    files.map(p -> p.getFileName().toString()).map(BannerTextures::sanitizeStem).forEach(stems::add);
                }
            }
            for (var image : images.entrySet()) {
                String name = image.getKey();
                byte[] bytes = image.getValue();
                Path path = imagePath(directory, name);
                if (stems.contains(BannerTextures.sanitizeStem(path.getFileName().toString())) && !hasContents(path, bytes)) {
                    path = directory.resolve("preset_" + digest(bytes) + ".png");
                    if (stems.contains(BannerTextures.sanitizeStem(path.getFileName().toString())) && !hasContents(path, bytes)) {
                        throw new IOException("Cannot restore image " + name + " because its alternate filename is in use");
                    }
                    renamed.put(name, path.getFileName().toString());
                }
                if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                    AtomicFiles.write(path, bytes);
                    created.add(path);
                    stems.add(BannerTextures.sanitizeStem(path.getFileName().toString()));
                }
            }
            return renamed;
        }
    }

    static List<String> remapRefs(List<String> entries, Map<String, String> renamed) {
        return entries.stream().map(entry -> {
            int equals = entry.indexOf('=');
            String ref = entry.substring(equals + 1).trim();
            String name = ref.startsWith(FILE) ? renamed.get(ref.substring(FILE.length())) : null;
            return name == null ? entry : entry.substring(0, equals + 1) + " " + FILE + name;
        }).toList();
    }

    static List<String> remapAnimation(List<String> entries, Map<String, String> renamed) {
        Map<String, String> ids = new HashMap<>();
        String prefix = ReTabbed.MODID + ":custom_banner/";
        renamed.forEach((from, to) -> ids.put(prefix + BannerTextures.sanitizeStem(from),
                prefix + BannerTextures.sanitizeStem(to)));
        return entries.stream().map(entry -> {
            int equals = entry.indexOf('=');
            if (equals < 0) {
                return entry;
            }
            String id = ids.get(entry.substring(0, equals).trim());
            return id == null ? entry : id + " " + entry.substring(equals);
        }).toList();
    }

    private static Path imagePath(Path directory, String name) throws IOException {
        validateName(name);
        return directory.resolve(name);
    }

    private static void validateName(String name) throws IOException {
        if (!PNG_NAME.matcher(name).matches()) {
            throw new IOException("Invalid preset image filename " + name);
        }
    }

    private static boolean hasContents(Path path, byte[] bytes) throws IOException {
        return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                && Files.size(path) == bytes.length && Arrays.equals(Files.readAllBytes(path), bytes);
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
