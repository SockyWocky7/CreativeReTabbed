package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.network.chat.Component;

public final class RemoteCache {

    // Construction
    private RemoteCache() {}

    // Cache wiping
    public static int wipe(Path dir) {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        int removed = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                try {
                    Files.delete(file);
                    removed++;
                } catch (IOException e) {
                    ReTabbed.LOGGER.warn("[CRT] could not delete cached file {}", file, e);
                }
            }
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not list the cache at {}", dir, e);
        }
        return removed;
    }

    static Component blocked() {
        if (RemoteBanners.isLocalTesting()) {
            return Component.translatable("creativeretabbed.colors.credits.clearCache.localTesting");
        }
        if (!ClearCacheCooldown.ready()) {
            return Component.translatable("creativeretabbed.colors.credits.clearCache.cooldown",
                    ClearCacheCooldown.remainingLabel());
        }
        return null;
    }

    // Clear button handling
    public static void clearAllReporting() {
        Component blocked = blocked();
        if (blocked != null) {
            Feedback.error(blocked);
            return;
        }
        ClearCacheCooldown.markUsed();
        RemoteFetch.clearWhenIdle(RemoteCache::clearAndReport);
    }

    public static void tick() {
        RemoteFetch.runPendingClear();
    }

    private static void clearAndReport() {
        if (RemoteBanners.isLocalTesting()) {
            Feedback.error(Component.translatable("creativeretabbed.colors.credits.clearCache.localTesting"));
            return;
        }
        int removed = clearAll();
        if (!Config.fetchOnlineBanners()) {
            Feedback.error(Component.translatable("creativeretabbed.colors.credits.clearCache.offline", removed));
            return;
        }
        Feedback.info(Component.translatable("creativeretabbed.colors.credits.clearCache.done", removed));
    }

    // Clearing and resync
    private static int clearAll() {
        int removed = RemoteBanners.clearCache() + RemoteBannerPools.clearCache() + RemoteBoxTextures.clearCache()
                + TitleThemes.clearCache();
        BannerTextures.invalidateRemoteCache();
        BoxTextures.invalidateRemoteCache();
        ReTabbed.LOGGER.info("[CRT] cleared {} cached remote file(s); fetching them again", removed);
        syncAll();
        return removed;
    }

    static void syncAll() {
        RemoteBanners.syncAsync();
        RemoteBannerPools.syncAsync();
        RemoteBoxTextures.syncAsync();
        TitleThemes.syncAsync();
    }
}
