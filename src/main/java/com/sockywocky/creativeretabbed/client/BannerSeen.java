package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;
import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

final class BannerSeen {
    private static final Gson GSON = new Gson();
    private final Path file;
    private final Set<String> seen = new HashSet<>();
    private volatile Set<String> pending = Set.of();
    private boolean initialized;
    private CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);

    BannerSeen(Path file) {
        this.file = file;
    }

    synchronized void baseline(Set<String> listed) {
        if (initialized || listed.isEmpty()) return;
        if (Files.isRegularFile(file)) {
            try {
                seen.addAll(Set.of(GSON.fromJson(Files.readString(file), String[].class)));
                initialized = true;
                return;
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] Cannot read banner history {}", file, e);
                AtomicFiles.keepCopy(file);
            }
        }
        seen.addAll(listed);
        initialized = true;
        save();
    }

    synchronized void available(Set<String> files) {
        Set<String> next = new HashSet<>(files);
        next.removeAll(seen);
        pending = Set.copyOf(next);
    }

    Set<String> pending() {
        return pending;
    }

    synchronized void unavailable(String filename) {
        if (!pending.contains(filename)) return;
        Set<String> next = new HashSet<>(pending);
        next.remove(filename);
        pending = Set.copyOf(next);
    }

    synchronized void hover(String filename) {
        if (!pending.contains(filename)) return;
        seen.add(filename);
        available(pending);
        save();
    }

    // Ordered background writes
    private void save() {
        Set<String> snapshot = Set.copyOf(seen);
        writes = writes.thenRunAsync(() -> {
            try {
                AtomicFiles.writeString(file, GSON.toJson(snapshot));
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] Cannot save banner history {}", file, e);
            }
        });
    }

    synchronized CompletableFuture<Void> saved() {
        return writes;
    }
}
