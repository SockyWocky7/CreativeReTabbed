package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import net.neoforged.fml.loading.FMLPaths;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class ClearCacheCooldown {

    // Settings
    public static final long COOLDOWN_MS = 10 * 60_000L;

    // File location
    private static final Path FILE = FMLPaths.CONFIGDIR.get()
            .resolve("creativeretabbed").resolve("clear_cache_cooldown.txt");

    // State
    private static long lastUsedMillis;
    private static boolean loaded;
    static boolean enforced;

    // Construction
    private ClearCacheCooldown() {}

    // Cooldown queries
    public static boolean ready() {
        return remainingMillis() <= 0L;
    }

    public static long remainingMillis() {
        if (DevMode.isUnlocked() && !enforced) {
            return 0L;
        }
        long last = lastUsed();
        if (last <= 0L) {
            return 0L;
        }
        long elapsed = System.currentTimeMillis() - last;
        if (elapsed < 0L) {
            return 0L;
        }
        return Math.max(0L, COOLDOWN_MS - elapsed);
    }

    public static String remainingLabel() {
        long seconds = (remainingMillis() + 999L) / 1000L;
        return String.format("%d:%02d", seconds / 60L, seconds % 60L);
    }

    // Recording use
    public static void markUsed() {
        lastUsedMillis = System.currentTimeMillis();
        loaded = true;
        try {
            AtomicFiles.writeString(FILE, Long.toString(lastUsedMillis));
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not record the clear-cache cooldown at {}", FILE, e);
        }
    }

    // Saving and loading
    private static long lastUsed() {
        if (!loaded) {
            loaded = true;
            lastUsedMillis = read();
        }
        return lastUsedMillis;
    }

    private static long read() {
        try {
            if (!Files.isRegularFile(FILE)) {
                return 0L;
            }
            return Long.parseLong(Files.readString(FILE, StandardCharsets.UTF_8).trim());
        } catch (IOException | NumberFormatException e) {
            ReTabbed.LOGGER.warn("[CRT] could not read the clear-cache cooldown at {}", FILE, e);
            return 0L;
        }
    }
}
