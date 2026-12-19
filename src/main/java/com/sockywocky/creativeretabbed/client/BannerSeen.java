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
    private final Path visitedFile;
    private final Set<String> seen = new HashSet<>();
    private volatile Set<String> pending = Set.of();
    private volatile Set<String> test = Set.of();
    private volatile Set<String> visited = Set.of();
    private volatile boolean testVisited;
    private boolean initialized;
    private CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);

    BannerSeen(Path file) {
        this.file = file;
        this.visitedFile = file.resolveSibling("visited_" + file.getFileName());
    }

    synchronized void baseline(Set<String> listed) {
        if (initialized || listed.isEmpty()) return;
        loadVisited();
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
        Set<String> marked = test;
        return marked.isEmpty() ? pending : marked;
    }

    synchronized void test(Set<String> files) {
        test = Set.copyOf(files);
        testVisited = false;
    }

    boolean testing() {
        return !test.isEmpty();
    }

    int unvisited() {
        if (testing()) return testVisited ? 0 : test.size();
        Set<String> known = visited;
        return (int) pending.stream().filter(name -> !known.contains(name)).count();
    }

    synchronized void visit() {
        if (testing()) {
            testVisited = true;
            return;
        }
        if (unvisited() == 0) return;
        Set<String> next = new HashSet<>(visited);
        next.removeAll(seen);
        next.addAll(pending);
        visited = Set.copyOf(next);
        write(visitedFile, visited);
    }

    private void loadVisited() {
        if (!Files.isRegularFile(visitedFile)) return;
        try {
            visited = Set.copyOf(Set.of(GSON.fromJson(Files.readString(visitedFile), String[].class)));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] Cannot read banner history {}", visitedFile, e);
        }
    }

    synchronized void unavailable(String filename) {
        if (!pending.contains(filename)) return;
        Set<String> next = new HashSet<>(pending);
        next.remove(filename);
        pending = Set.copyOf(next);
    }

    synchronized void hover(String filename) {
        if (testing()) {
            Set<String> next = new HashSet<>(test);
            next.remove(filename);
            test = Set.copyOf(next);
            return;
        }
        if (!pending.contains(filename)) return;
        seen.add(filename);
        available(pending);
        save();
    }

    // Ordered background writes
    private void save() {
        write(file, Set.copyOf(seen));
    }

    private void write(Path target, Set<String> snapshot) {
        writes = writes.thenRunAsync(() -> {
            try {
                AtomicFiles.writeString(target, GSON.toJson(snapshot));
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] Cannot save banner history {}", target, e);
            }
        });
    }

    synchronized CompletableFuture<Void> saved() {
        return writes;
    }
}
