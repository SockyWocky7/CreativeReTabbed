package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

public final class TitleThemes {
    // Paths and URLs
    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed");
    private static final Path LOCAL_OVERRIDE = CONFIG_DIR.resolve("title_themes.json");
    private static final Path REMOTE_DIR = CONFIG_DIR.resolve("remote_title_themes");
    private static final Path MANIFEST_CACHE = REMOTE_DIR.resolve("title_themes.json");
    private static final Path ETAG_FILE = REMOTE_DIR.resolve("title_themes.etag");
    private static final String PRIMARY_URL =
            Links.RAW + "title_themes.json";
    private static final String FALLBACK_URL =
            Links.CDN + "title_themes.json";
    private static final String BUNDLED = "/assets/creativeretabbed/title_themes.json";

    // Sync and version state
    private static final AtomicBoolean SYNC_STARTED = new AtomicBoolean(false);
    private static final AtomicInteger VERSION = new AtomicInteger();

    // Loaded themes
    private static volatile TitleThemeSet remote = TitleThemeSet.EMPTY;
    private static volatile TitleThemeSet local;

    public static final String AUTO = "auto";
    private static String picked = AUTO;

    // Construction
    private TitleThemes() {}

    static String picked() {
        return picked;
    }

    static void pick(String id) {
        picked = id;
        VERSION.incrementAndGet();
    }

    static List<String> choices() {
        List<String> out = new ArrayList<>(List.of(AUTO, "none", "default"));
        current().themes().forEach(theme -> out.add(theme.id()));
        return out;
    }

    private static TitleThemeSet current() {
        TitleThemeSet override = local;
        return override != null ? override : remote;
    }

    // Lookups
    public static int version() {
        return VERSION.get() * 2 + (Config.seasonalTitles() ? 1 : 0);
    }

    public static Component apply(String screen, Component base) {
        String template = Config.seasonalTitles() ? template(screen) : null;
        return template == null ? base : MiniTextComponent.of(TitleThemeSet.expand(template, base.getString()));
    }

    public static boolean hasLook(String screen) {
        String template = template(screen);
        return template != null && !template.strip().equals(TitleThemeSet.PLACEHOLDER);
    }

    private static String template(String screen) {
        TitleThemeSet set = current();
        TitleThemeSet.Theme theme = picked.equals(AUTO) ? set.active(LocalDate.now()) : set.named(picked);
        String template = theme == null ? null : theme.template(screen);
        return template == null || template.isBlank() ? null : template;
    }

    // Toggle
    public static void toggle() {
        Config.SEASONAL_TITLES.set(!Config.seasonalTitles());
        Config.save();
    }

    // Loading
    public static void reloadLocal() {
        Path file = RemoteBanners.isLocalTesting() ? projectFile() : null;
        if (file == null || !Files.exists(file)) {
            file = LOCAL_OVERRIDE;
        }
        TitleThemeSet before = local;
        if (!Files.exists(file)) {
            local = null;
        } else {
            try {
                local = parse(Files.readAllBytes(file), file.toString());
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to read local title themes {}", file, e);
                local = null;
            }
        }
        if (before != null || local != null) {
            VERSION.incrementAndGet();
        }
    }

    public static void loadCacheFromDisk() {
        reloadLocal();
        try {
            if (!Files.exists(MANIFEST_CACHE)) {
                remote = bundled();
            } else {
                TitleThemeSet parsed = parse(Files.readAllBytes(MANIFEST_CACHE), "cached title themes");
                remote = parsed != null ? parsed : bundled();
            }
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to load cached title themes", e);
            remote = bundled();
        }
        VERSION.incrementAndGet();
    }

    // Remote sync
    public static void syncAsync() {
        RemoteFetch.startSync("creativeretabbed-title-theme-sync", TitleThemes::sync, SYNC_STARTED);
    }

    public static int clearCache() {
        int removed = RemoteCache.wipe(REMOTE_DIR);
        remote = bundled();
        SYNC_STARTED.set(false);
        VERSION.incrementAndGet();
        return removed;
    }

    private static void sync() {
        try {
            if (!Config.fetchOnlineBanners()) {
                return;
            }
            HttpClient client = RemoteFetch.newClient();
            String etag = Files.exists(MANIFEST_CACHE) ? RemoteFetch.readEtag(ETAG_FILE, "title themes") : null;
            RemoteFetch.FetchResult result = RemoteFetch.fetchWithFallback(client, PRIMARY_URL, FALLBACK_URL, etag,
                    "title themes");
            if (result == null || result.notModified()) {
                return;
            }
            TitleThemeSet parsed = parse(result.body(), "remote title themes");
            if (parsed == null) {
                return;
            }
            RemoteFetch.writeAtomic(MANIFEST_CACHE, result.body());
            if (result.etag() != null) {
                RemoteFetch.writeAtomic(ETAG_FILE, result.etag().getBytes(StandardCharsets.UTF_8));
            }
            remote = parsed;
            VERSION.incrementAndGet();
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] title theme sync failed", e);
        }
    }

    // Parsing
    private static TitleThemeSet parse(byte[] bytes, String source) {
        TitleThemeSet parsed = TitleThemeSet.parse(new String(bytes, StandardCharsets.UTF_8));
        if (parsed == null) {
            ReTabbed.LOGGER.warn("[CRT] {} is not a valid title theme file; ignoring it", source);
            return null;
        }
        for (String problem : parsed.problems()) {
            ReTabbed.LOGGER.warn("[CRT] {}: {}", source, problem);
        }
        return parsed;
    }

    private static TitleThemeSet bundled() {
        try (InputStream in = TitleThemes.class.getResourceAsStream(BUNDLED)) {
            if (in == null) {
                return TitleThemeSet.EMPTY;
            }
            TitleThemeSet parsed = parse(in.readAllBytes(), "bundled title themes");
            return parsed != null ? parsed : TitleThemeSet.EMPTY;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to read bundled title themes", e);
            return TitleThemeSet.EMPTY;
        }
    }

    // Dev file
    private static Path projectFile() {
        Path projectRoot = Path.of("").toAbsolutePath().getParent();
        return projectRoot == null ? null : projectRoot.resolve("title_themes.json");
    }
}
