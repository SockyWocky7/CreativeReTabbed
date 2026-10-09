package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.client.bannerstudio.StudioDoc;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.neoforged.fml.loading.FMLPaths;

final class BannerStudioStore {

    // Constants
    static final String AUTOSAVE = "_autosave";
    private static final String EXT = ".json";

    // Construction
    private BannerStudioStore() {}

    // File paths
    static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve("creativeretabbed").resolve("banner_studio");
    }

    static String fileStem(String name) {
        String stem = name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        if (stem.isEmpty()) {
            return "untitled";
        }
        return AUTOSAVE.equals(stem) ? stem + "_doc" : stem;
    }

    private static Path fileFor(String name) {
        return dir().resolve(fileStem(name) + EXT);
    }

    private static Path autosaveFile() {
        return dir().resolve(AUTOSAVE + EXT);
    }

    // Naming
    static String freeName(String name, String currentName) {
        if (fileStem(name).equals(fileStem(currentName)) || !Files.exists(fileFor(name))) {
            return name;
        }
        for (int i = 2; ; i++) {
            String candidate = name + " " + i;
            if (!Files.exists(fileFor(candidate))) {
                return candidate;
            }
        }
    }

    // Loading and saving documents
    static StudioDoc load(String name) {
        return load(fileFor(name));
    }

    private static StudioDoc load(Path file) {
        long seed = ThreadLocalRandom.current().nextLong();
        if (!Files.isRegularFile(file)) {
            return StudioDoc.defaults(seed);
        }
        try {
            return StudioDoc.fromJson(Files.readString(file, StandardCharsets.UTF_8), seed);
        } catch (IOException | IllegalArgumentException e) {
            ReTabbed.LOGGER.warn("[CRT] banner studio document {} is unreadable; starting fresh", file, e);
            AtomicFiles.quarantine(file);
            return StudioDoc.defaults(seed);
        }
    }

    static boolean save(StudioDoc doc) {
        return write(fileFor(doc.name()), doc);
    }

    // Autosave
    static StudioDoc loadAutosave() {
        return load(autosaveFile());
    }

    static boolean saveAutosave(StudioDoc doc) {
        return write(autosaveFile(), doc);
    }

    // Writing
    private static boolean write(Path file, StudioDoc doc) {
        try {
            AtomicFiles.writeString(file, doc.toJson());
            return true;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to save banner studio document {}", file, e);
            return false;
        }
    }

    // Listing
    static List<String> list() {
        List<String> out = new ArrayList<>();
        Path d = dir();
        if (!Files.isDirectory(d)) {
            return out;
        }
        try (Stream<Path> files = Files.list(d)) {
            files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(EXT))
                    .map(n -> n.substring(0, n.length() - EXT.length()))
                    .filter(n -> !AUTOSAVE.equals(n))
                    .sorted()
                    .forEach(out::add);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to list banner studio documents", e);
        }
        return out;
    }
}
