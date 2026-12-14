package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.lang.reflect.Type;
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
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;

public final class RemoteBanners {
    // Constants
    private static final Type STRING_LIST = new TypeToken<List<String>>() {}.getType();
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(STRING_LIST, (JsonDeserializer<List<String>>) (json, type, context) -> {
                if (json.isJsonArray()) {
                    List<String> out = new ArrayList<>();
                    for (JsonElement element : json.getAsJsonArray()) {
                        if (element.isJsonPrimitive()) {
                            out.add(element.getAsString());
                        }
                    }
                    return out;
                }
                return json.isJsonPrimitive() ? List.of(json.getAsString()) : null;
            })
            .create();
    // Paths
    private static final Path REMOTE_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed/remote_banners");
    static final BannerSeen HISTORY = new BannerSeen(REMOTE_DIR.resolveSibling("seen_banners.json"));
    private static final Path LEGACY_MANIFEST_CACHE = REMOTE_DIR.resolve("manifest.json");
    private static final Path MANIFEST_CACHE = REMOTE_DIR.resolve("manifest-v2.json");
    private static final Path ETAG_FILE = REMOTE_DIR.resolve("manifest-v2.etag");
    private static final String MANIFEST_PATH = "banners/index.json";

    // Sync flags
    private static final AtomicBoolean SYNC_STARTED = new AtomicBoolean(false);
    private static final ConcurrentLinkedQueue<String> changedFiles = new ConcurrentLinkedQueue<>();

    static String pollChangedFile() {
        return changedFiles.poll();
    }

    // State
    private static volatile List<RemoteContributor> contributors = List.of();
    private static volatile Set<String> availableFiles = Set.of();
    private static volatile boolean everCached = false;
    private static volatile boolean localTesting = false;

    // Construction
    private RemoteBanners() {}

    // Tab matching
    public static final String ALL_MODS = "*";

    public enum Match { NONE, ALL, PATTERN, MOD }

    public record RemoteBannerFile(String file, int v, List<String> mod, List<String> tabs, Integer frameTicks) {
        public RemoteBannerFile(String file, int v, List<String> mod, List<String> tabs) {
            this(file, v, mod, tabs, null);
        }

        public Match matchFor(ResourceLocation tabId) {
            String namespace = tabId.getNamespace();
            if (tabs != null) {
                if (tabs.contains(tabId.toString())) {
                    return Match.MOD;
                }
                for (String tab : tabs) {
                    if (tab != null && tab.startsWith(namespace + ":")) {
                        return Match.NONE;
                    }
                }
            }
            if (mod == null) {
                return Match.NONE;
            }
            Match best = Match.NONE;
            for (String pattern : mod) {
                if (pattern == null) {
                    continue;
                }
                if (pattern.equals(namespace)) {
                    return Match.MOD;
                }
                if (pattern.indexOf('*') >= 0 && globMatches(pattern, namespace)) {
                    Match found = pattern.equals(ALL_MODS) ? Match.ALL : Match.PATTERN;
                    if (found.compareTo(best) > 0) {
                        best = found;
                    }
                }
            }
            return best;
        }
    }

    static boolean globMatches(String pattern, String text) {
        String[] parts = pattern.split("\\*", -1);
        if (!text.startsWith(parts[0])) {
            return false;
        }
        int at = parts[0].length();
        for (int i = 1; i < parts.length - 1; i++) {
            int found = text.indexOf(parts[i], at);
            if (found < 0) {
                return false;
            }
            at = found + parts[i].length();
        }
        String last = parts[parts.length - 1];
        return text.length() - last.length() >= at && text.endsWith(last);
    }

    // Manifest records
    public record RemoteContributor(String name, String color, List<RemoteBannerFile> banners) {}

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
            ReTabbed.LOGGER.warn("[CRT] failed to load cached remote banner manifest", e);
            contributors = List.of();
            availableFiles = Set.of();
            everCached = false;
        }
    }

    // Sync
    public static void syncAsync() {
        RemoteFetch.startDaemon("creativeretabbed-banner-sync", RemoteBanners::sync, SYNC_STARTED);
    }

    // Queries
    public static List<RemoteContributor> contributors() {
        return contributors;
    }

    public static List<String> assignedRefs(ResourceLocation tabId) {
        List<String> refs = new ArrayList<>();
        List<String> byPattern = new ArrayList<>();
        List<String> forAll = new ArrayList<>();
        for (RemoteContributor contributor : contributors) {
            for (RemoteBannerFile file : contributor.banners()) {
                switch (file.matchFor(tabId)) {
                    case MOD -> refs.add("remote:" + file.file());
                    case PATTERN -> byPattern.add("remote:" + file.file());
                    case ALL -> forAll.add("remote:" + file.file());
                    case NONE -> {}
                }
            }
        }
        refs.addAll(byPattern);
        refs.addAll(forAll);
        return refs;
    }

    static Integer frameTicks(String filename) {
        for (RemoteContributor contributor : contributors) {
            for (RemoteBannerFile file : contributor.banners()) {
                if (file.file().equals(filename)) {
                    return file.frameTicks() != null && file.frameTicks() > 0 ? file.frameTicks() : null;
                }
            }
        }
        return null;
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

    // Local banner folder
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
        return projectRoot == null ? null : projectRoot.resolve("banners");
    }

    // Remote sync
    private static void sync() {
        try {
            if (!Config.fetchOnlineBanners()) {
                return;
            }
            HttpClient client = RemoteFetch.newClient();
            List<RemoteContributor> saved = Files.isRegularFile(MANIFEST_CACHE)
                    ? parseManifest(Files.readAllBytes(MANIFEST_CACHE)) : null;
            var feed = CommunityFeed.fetch(client, CommunityFeed.sources(Config.bannerManifestUrl(), MANIFEST_PATH),
                    ETAG_FILE, saved, RemoteBanners::parseManifest,
                    list -> list.stream().anyMatch(c -> !c.banners().isEmpty()), "banner manifest");
            if (feed == null) {
                ReTabbed.LOGGER.debug("[CRT] remote banner manifest fetch failed (primary and fallback)");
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
            List<RemoteContributor> previous = contributors;
            contributors = newContributors;
            if (!previous.equals(newContributors)) {
                Map<String, Integer> oldTiming = new HashMap<>();
                for (RemoteContributor c : previous) {
                    for (RemoteBannerFile f : c.banners()) {
                        oldTiming.put(f.file(), f.frameTicks());
                    }
                }
                for (RemoteContributor c : newContributors) {
                    for (RemoteBannerFile f : c.banners()) {
                        if (!java.util.Objects.equals(oldTiming.get(f.file()), f.frameTicks())) {
                            changedFiles.add(f.file());
                        }
                    }
                }
            }
            publishAvailable(newContributors);
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] remote banner sync failed", e);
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
            for (RemoteBannerFile file : contributor.banners()) {
                Path target = REMOTE_DIR.resolve(file.file());
                boolean missing = !Files.exists(target);
                boolean changed = previousVersions.getOrDefault(file.file(), -1) != file.v();
                if (!missing && !changed) {
                    continue;
                }
                boolean downloaded = images.download(file.file(), file.v(), target, "banner");
                if (downloaded) {
                    changedFiles.add(file.file());
                } else {
                    failed.add(file.file());
                }
            }
        }
        if (!failed.isEmpty()) {
            ReTabbed.LOGGER.warn("[CRT] Could not fetch {} banner image(s) after retries. Will retry on next sync.",
                    failed.size());
        }
        return failed;
    }

    static List<RemoteContributor> checkpoint(List<RemoteContributor> saved, List<RemoteContributor> incoming,
            Set<String> failed) {
        Map<String, RemoteBannerFile> previous = new HashMap<>();
        if (saved != null) {
            for (RemoteContributor contributor : saved) {
                for (RemoteBannerFile file : contributor.banners()) {
                    previous.put(file.file(), file);
                }
            }
        }
        List<RemoteContributor> result = new ArrayList<>();
        for (RemoteContributor contributor : incoming) {
            List<RemoteBannerFile> files = new ArrayList<>();
            for (RemoteBannerFile file : contributor.banners()) {
                RemoteBannerFile available = failed.contains(file.file()) ? previous.get(file.file()) : file;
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
            ReTabbed.LOGGER.warn("[CRT] remote banner manifest is not valid JSON; ignoring it", e);
            return null;
        }
        if (parsed == null) {
            return List.of();
        }
        List<RemoteContributor> sanitized = new ArrayList<>(parsed.length);
        for (RemoteContributor contributor : parsed) {
            if (contributor == null || contributor.name() == null || contributor.banners() == null) {
                ReTabbed.LOGGER.warn("[CRT] skipping malformed contributor entry in banner manifest: {}", contributor);
                continue;
            }
            List<RemoteBannerFile> files = new ArrayList<>(contributor.banners().size());
            for (RemoteBannerFile file : contributor.banners()) {
                if (file == null || file.file() == null || !isSafeFilename(file.file())) {
                    ReTabbed.LOGGER.warn("[CRT] skipping malformed banner entry {} for contributor \"{}\"",
                            file, contributor.name());
                    continue;
                }
                files.add(file);
            }
            sanitized.add(files.size() == contributor.banners().size() ? contributor
                    : new RemoteContributor(contributor.name(), contributor.color(), files));
        }
        return List.copyOf(sanitized);
    }

    private static boolean isSafeFilename(String name) {
        return name.matches("[A-Za-z0-9._-]+\\.png");
    }

    // Helpers
    private static void publishAvailable(List<RemoteContributor> manifest) {
        Set<String> files = computeAvailable(manifest, REMOTE_DIR);
        HISTORY.available(files);
        everCached = true;
        availableFiles = files;
    }

    private static Set<String> computeAvailable(List<RemoteContributor> manifestContributors, Path dir) {
        Set<String> listed = new HashSet<>();
        for (RemoteContributor contributor : manifestContributors) {
            for (RemoteBannerFile file : contributor.banners()) {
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
                ReTabbed.LOGGER.warn("[CRT] failed to list cached remote banners", e);
            }
        }
        return present;
    }

    private static Map<String, Integer> versionsOf(List<RemoteContributor> list) {
        Map<String, Integer> map = new HashMap<>();
        for (RemoteContributor contributor : list) {
            for (RemoteBannerFile file : contributor.banners()) {
                map.put(file.file(), file.v());
            }
        }
        return map;
    }
}

