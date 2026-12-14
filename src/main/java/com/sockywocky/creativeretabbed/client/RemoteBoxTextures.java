package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.neoforged.fml.loading.FMLPaths;

public final class RemoteBoxTextures {
    // Constants
    private static final Gson GSON = new Gson();
    private static final Path REMOTE_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed/remote_text_banners");
    static final BannerSeen HISTORY = new BannerSeen(REMOTE_DIR.resolveSibling("seen_text_banners.json"));
    private static final Path LEGACY_MANIFEST_CACHE = REMOTE_DIR.resolve("manifest.json");
    private static final Path MANIFEST_CACHE = REMOTE_DIR.resolve("manifest-v2.json");
    private static final Path ETAG_FILE = REMOTE_DIR.resolve("manifest-v2.etag");
    private static final String MANIFEST_PATH = "text_banners/index.json";

    // Sync state
    private static final AtomicBoolean SYNC_STARTED = new AtomicBoolean(false);
    private static final ConcurrentLinkedQueue<String> changedFiles = new ConcurrentLinkedQueue<>();

    static String pollChangedFile() {
        return changedFiles.poll();
    }

    // Cached state
    private static volatile List<RemoteContributor> contributors = List.of();
    private static volatile Set<String> availableFiles = Set.of();
    private static volatile boolean everCached = false;
    private static volatile boolean localTesting = false;

    // Construction
    private RemoteBoxTextures() {}

    // Manifest types
    public record RemoteBoxFile(String file, int v) {}

    public record RemoteContributor(String name, String color, List<RemoteBoxFile> textures) {}

    // Cache loading
    public static void loadCacheFromDisk() {
        if (localTesting) {
            refreshLocal();
            return;
        }
        try {
            Path cached = Files.isRegularFile(MANIFEST_CACHE) ? MANIFEST_CACHE : LEGACY_MANIFEST_CACHE;
            if (!Files.isRegularFile(cached)) {
                everCached = false;
                return;
            }
            List<RemoteContributor> parsed = parseManifest(Files.readAllBytes(cached));
            if (parsed == null) {
                contributors = List.of();
                availableFiles = Set.of();
                everCached = false;
                return;
            }
            contributors = parsed;
            HISTORY.baseline(versionsOf(parsed).keySet());
            publishAvailable(parsed);
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to load cached remote box-texture manifest", e);
            contributors = List.of();
            availableFiles = Set.of();
            everCached = false;
        }
    }

    // Cache clearing
    public static int clearCache() {
        int removed = RemoteCache.wipe(REMOTE_DIR);
        contributors = List.of();
        availableFiles = Set.of();
        everCached = false;
        HISTORY.available(Set.of());
        changedFiles.clear();
        SYNC_STARTED.set(false);
        return removed;
    }

    // Sync entry point
    public static void syncAsync() {
        RemoteFetch.startDaemon("creativeretabbed-box-texture-sync", RemoteBoxTextures::sync, SYNC_STARTED);
    }

    // Accessors
    public static List<RemoteContributor> contributors() {
        return contributors;
    }

    public static boolean isAvailable(String filename) {
        return availableFiles.contains(filename);
    }

    public static boolean isCachedOnDisk(String filename) {
        return Files.exists(resolveDir().resolve(filename));
    }

    public static Path fileFor(String filename) {
        return resolveDir().resolve(filename);
    }

    public static Set<String> availableFilenames() {
        return availableFiles;
    }

    public static boolean hasEverCached() {
        return everCached;
    }

    // Local testing
    public static boolean isLocalTesting() {
        return localTesting;
    }

    public static void setLocalTesting(boolean enabled) {
        localTesting = enabled;
        if (enabled) {
            refreshLocal();
        } else {
            loadCacheFromDisk();
        }
    }

    public static void refreshLocal() {
        Path dir = localDir();
        if (dir == null) {
            ReTabbed.LOGGER.warn("[CRT] local testing: could not resolve project root (not running from source)");
            return;
        }
        Path manifest = dir.resolve("index.json");
        if (!Files.exists(manifest)) {
            ReTabbed.LOGGER.warn("[CRT] local testing: no index.json found at {}", manifest);
            contributors = List.of();
            availableFiles = Set.of();
            everCached = true;
            return;
        }
        try {
            List<RemoteContributor> parsed = parseManifest(Files.readAllBytes(manifest));
            if (parsed == null) {
                return;
            }
            contributors = parsed;
            availableFiles = computeAvailable(parsed, dir);
            everCached = true;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] local testing: failed to read {}", manifest, e);
        }
    }

    // Paths
    private static Path resolveDir() {
        if (localTesting) {
            Path dir = localDir();
            if (dir != null) {
                return dir;
            }
        }
        return REMOTE_DIR;
    }

    private static Path localDir() {
        Path cwd = Path.of("").toAbsolutePath();
        Path projectRoot = cwd.getParent();
        return projectRoot == null ? null : projectRoot.resolve("text_banners");
    }

    // Remote sync
    private static void sync() {
        try {
            if (!Config.fetchOnlineBoxTextures()) {
                return;
            }
            HttpClient client = RemoteFetch.newClient();
            List<RemoteContributor> saved = Files.isRegularFile(MANIFEST_CACHE)
                    ? parseManifest(Files.readAllBytes(MANIFEST_CACHE)) : null;
            var feed = CommunityFeed.fetch(client, CommunityFeed.sources(Config.boxManifestUrl(), MANIFEST_PATH),
                    ETAG_FILE, saved, RemoteBoxTextures::parseManifest,
                    list -> list.stream().anyMatch(c -> !c.textures().isEmpty()), "box-texture manifest");
            if (feed == null) {
                ReTabbed.LOGGER.debug("[CRT] remote box-texture manifest fetch failed (primary and fallback)");
                return;
            }
            var result = feed.response();

            Map<String, Integer> previousVersions = saved == null ? Map.of() : versionsOf(saved);

            if (result.notModified()) {
                if (saved == null) {
                    return;
                }
                downloadMissingOrChanged(client, result.baseUrl(), saved, previousVersions);
                if (localTesting) {
                    return;
                }
                contributors = saved;
                HISTORY.baseline(previousVersions.keySet());
                publishAvailable(saved);
                return;
            }

            List<RemoteContributor> newContributors = feed.data();
            HISTORY.baseline(versionsOf(newContributors).keySet());
            Set<String> failed = downloadMissingOrChanged(client, result.baseUrl(), newContributors, previousVersions);

            Files.deleteIfExists(ETAG_FILE);
            if (failed.isEmpty()) {
                RemoteFetch.writeAtomic(MANIFEST_CACHE, result.body());
            } else {
                newContributors = checkpoint(saved, newContributors, failed);
                RemoteFetch.writeAtomic(MANIFEST_CACHE, GSON.toJson(newContributors).getBytes(StandardCharsets.UTF_8));
            }

            feed.saveValidator(ETAG_FILE, failed.isEmpty());
            if (localTesting) {
                return;
            }
            contributors = newContributors;
            publishAvailable(newContributors);
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] remote box-texture sync failed", e);
        }
    }

    // Downloads
    private static Set<String> downloadMissingOrChanged(HttpClient client, String baseUrl,
            List<RemoteContributor> targetContributors, Map<String, Integer> previousVersions) {
        Set<String> failed = new HashSet<>();
        var images = new CommunityFeed.Images(client, baseUrl, MANIFEST_PATH, bytes -> {
            var parsed = parseManifest(bytes);
            return parsed == null ? Map.of() : versionsOf(parsed);
        });
        for (RemoteContributor contributor : targetContributors) {
            for (RemoteBoxFile file : contributor.textures()) {
                Path target = REMOTE_DIR.resolve(file.file());
                boolean missing = !Files.exists(target);
                boolean changed = previousVersions.getOrDefault(file.file(), -1) != file.v();
                if (!missing && !changed) {
                    continue;
                }
                boolean downloaded = images.download(file.file(), file.v(), target, "box texture");
                if (downloaded) {
                    changedFiles.add(file.file());
                } else {
                    failed.add(file.file());
                }
            }
        }
        if (!failed.isEmpty()) {
            ReTabbed.LOGGER.warn("[CRT] Could not fetch {} text banner image(s) after retries. Will retry on next sync.",
                    failed.size());
        }
        return failed;
    }

    static List<RemoteContributor> checkpoint(List<RemoteContributor> saved, List<RemoteContributor> incoming,
            Set<String> failed) {
        Map<String, RemoteBoxFile> previous = new HashMap<>();
        if (saved != null) {
            for (RemoteContributor contributor : saved) {
                for (RemoteBoxFile file : contributor.textures()) {
                    previous.put(file.file(), file);
                }
            }
        }
        List<RemoteContributor> result = new ArrayList<>();
        for (RemoteContributor contributor : incoming) {
            List<RemoteBoxFile> files = new ArrayList<>();
            for (RemoteBoxFile file : contributor.textures()) {
                RemoteBoxFile available = failed.contains(file.file()) ? previous.get(file.file()) : file;
                if (available != null) {
                    files.add(available);
                }
            }
            result.add(new RemoteContributor(contributor.name(), contributor.color(), List.copyOf(files)));
        }
        return List.copyOf(result);
    }

    // Manifest parsing
    private static List<RemoteContributor> parseManifest(byte[] bytes) {
        String json = new String(bytes, StandardCharsets.UTF_8);
        RemoteContributor[] parsed;
        try {
            parsed = GSON.fromJson(json, RemoteContributor[].class);
        } catch (JsonSyntaxException e) {
            ReTabbed.LOGGER.warn("[CRT] remote box-texture manifest is not valid JSON; ignoring it", e);
            return null;
        }
        if (parsed == null) {
            return List.of();
        }
        List<RemoteContributor> sanitized = new ArrayList<>(parsed.length);
        for (RemoteContributor contributor : parsed) {
            if (contributor == null || contributor.name() == null || contributor.textures() == null) {
                ReTabbed.LOGGER.warn("[CRT] skipping malformed contributor entry in box-texture manifest: {}", contributor);
                continue;
            }
            List<RemoteBoxFile> files = new ArrayList<>(contributor.textures().size());
            for (RemoteBoxFile file : contributor.textures()) {
                if (file == null || file.file() == null || !isSafeFilename(file.file())) {
                    ReTabbed.LOGGER.warn("[CRT] skipping malformed box-texture entry {} for contributor \"{}\"",
                            file, contributor.name());
                    continue;
                }
                files.add(file);
            }
            sanitized.add(files.size() == contributor.textures().size() ? contributor
                    : new RemoteContributor(contributor.name(), contributor.color(), files));
        }
        return List.copyOf(sanitized);
    }

    private static boolean isSafeFilename(String name) {
        return name.matches("[A-Za-z0-9._-]+\\.png");
    }

    // Availability
    private static void publishAvailable(List<RemoteContributor> manifest) {
        Set<String> files = computeAvailable(manifest, REMOTE_DIR);
        HISTORY.available(files);
        everCached = true;
        availableFiles = files;
    }

    private static Set<String> computeAvailable(List<RemoteContributor> manifestContributors, Path dir) {
        Set<String> listed = new HashSet<>();
        for (RemoteContributor contributor : manifestContributors) {
            for (RemoteBoxFile file : contributor.textures()) {
                listed.add(file.file());
            }
        }
        Set<String> present = new HashSet<>();
        if (Files.isDirectory(dir)) {
            try (var files = Files.list(dir)) {
                files.map(p -> p.getFileName().toString())
                        .filter(listed::contains)
                        .forEach(present::add);
            } catch (IOException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to list cached remote box textures", e);
            }
        }
        return present;
    }

    private static Map<String, Integer> versionsOf(List<RemoteContributor> list) {
        Map<String, Integer> map = new HashMap<>();
        for (RemoteContributor contributor : list) {
            for (RemoteBoxFile file : contributor.textures()) {
                map.put(file.file(), file.v());
            }
        }
        return map;
    }
}
