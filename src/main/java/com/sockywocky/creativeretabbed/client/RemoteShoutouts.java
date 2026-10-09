package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

public final class RemoteShoutouts {
    // Paths
    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed");
    private static final Path LOCAL_OVERRIDE = CONFIG_DIR.resolve("shoutouts.json");
    private static final Path REMOTE_DIR = CONFIG_DIR.resolve("remote_shoutouts");
    private static final Path MANIFEST_CACHE = REMOTE_DIR.resolve("shoutouts.json");
    private static final Path ETAG_FILE = REMOTE_DIR.resolve("shoutouts.etag");
    // Remote URLs
    private static final String PRIMARY_URL =
            Links.RAW + "shoutouts.json";
    private static final String FALLBACK_URL =
            Links.CDN + "shoutouts.json";
    // Constants
    private static final int DEFAULT_COLOR = 0;
    private static final String BUNDLED = "/assets/creativeretabbed/shoutouts.json";
    private static final String SAMPLE = "/assets/creativeretabbed/dev/shoutouts_sample.json";

    // Sync state
    private static final AtomicBoolean SYNC_STARTED = new AtomicBoolean(false);

    private static final Set<String> WARNED_ICONS = ConcurrentHashMap.newKeySet();

    // Board state
    private static volatile Board remote = Board.EMPTY;
    private static volatile Board local;
    private static volatile Board sample;

    // Construction
    private RemoteShoutouts() {}

    // Types
    public record Shoutout(Component name, Component tooltip, int color, ShoutoutIcons icon, int[] iconTint) {}

    private record Board(boolean enabled, List<Shoutout> entries) {
        static final Board EMPTY = new Board(true, List.of());
    }

    // Queries
    public static List<Shoutout> entries() {
        if (!DevMode.isUnlocked()) {
            return List.of();
        }
        switch (Config.devShoutouts()) {
            case SAMPLE -> {
                return sample().entries();
            }
            case DISABLED -> {
                return List.of();
            }
            default -> {
            }
        }
        Board override = local;
        Board board = override != null ? override : remote;
        return board.enabled() ? board.entries() : List.of();
    }

    // Local loading
    public static void reloadLocal() {
        Path file = RemoteBanners.isLocalTesting() ? projectFile() : null;
        if (file == null || !Files.exists(file)) {
            file = LOCAL_OVERRIDE;
        }
        if (!Files.exists(file)) {
            local = null;
            return;
        }
        try {
            local = parse(Files.readAllBytes(file));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to read local shoutouts {}", file, e);
            local = null;
        }
    }

    // Cache loading
    public static void loadCacheFromDisk() {
        reloadLocal();
        try {
            if (!Files.exists(MANIFEST_CACHE)) {
                remote = bundled();
                return;
            }
            Board parsed = parse(Files.readAllBytes(MANIFEST_CACHE));
            remote = parsed != null ? parsed : Board.EMPTY;
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to load cached shoutouts", e);
            remote = Board.EMPTY;
        }
    }

    // Syncing
    public static void syncAsync() {
        RemoteFetch.startDaemon("creativeretabbed-shoutout-sync", RemoteShoutouts::sync, SYNC_STARTED);
    }

    // Cache reset
    public static int clearCache() {
        int removed = RemoteCache.wipe(REMOTE_DIR);
        remote = bundled();
        SYNC_STARTED.set(false);
        return removed;
    }

    // Remote sync
    private static void sync() {
        try {
            if (!Config.fetchOnlineBanners()) {
                return;
            }
            HttpClient client = RemoteFetch.newClient();
            String etag = Files.exists(MANIFEST_CACHE) ? RemoteFetch.readEtag(ETAG_FILE, "shoutouts") : null;
            RemoteFetch.FetchResult result = RemoteFetch.fetchWithFallback(client, PRIMARY_URL, FALLBACK_URL, etag,
                    "shoutouts");
            if (result == null || result.notModified()) {
                return;
            }
            Board parsed = parse(result.body());
            if (parsed == null) {
                return;
            }
            RemoteFetch.writeAtomic(MANIFEST_CACHE, result.body());
            if (result.etag() != null) {
                RemoteFetch.writeAtomic(ETAG_FILE, result.etag().getBytes(StandardCharsets.UTF_8));
            }
            remote = parsed;
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] shoutout sync failed", e);
        }
    }

    // Parsing
    private static Board parse(byte[] bytes) {
        JsonElement root;
        try {
            root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (JsonParseException e) {
            ReTabbed.LOGGER.warn("[CRT] shoutouts file is not valid JSON; ignoring it", e);
            return null;
        }
        boolean enabled = true;
        JsonArray list;
        if (root.isJsonArray()) {
            list = root.getAsJsonArray();
        } else if (root.isJsonObject()) {
            JsonObject object = root.getAsJsonObject();
            if (object.has("enabled") && object.get("enabled").isJsonPrimitive()) {
                enabled = object.get("enabled").getAsBoolean();
            }
            list = object.has("shoutouts") && object.get("shoutouts").isJsonArray()
                    ? object.getAsJsonArray("shoutouts") : new JsonArray();
        } else {
            return new Board(true, List.of());
        }
        List<Shoutout> out = new ArrayList<>(list.size());
        for (JsonElement element : list) {
            if (!element.isJsonObject()) {
                continue;
            }
            try {
                Shoutout shoutout = entry(element.getAsJsonObject());
                if (shoutout != null) {
                    out.add(shoutout);
                }
            } catch (RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] skipping a shoutout entry that failed to parse: {}", element, e);
            }
        }
        return new Board(enabled, List.copyOf(out));
    }

    private static Shoutout entry(JsonObject entry) {
        String name = string(entry, "name");
        if (name == null || MiniText.plain(name).isBlank()) {
            return null;
        }
        String tooltip = string(entry, "tooltip");
        String colorText = string(entry, "color");
        Integer color = colorText == null ? null : Config.parseColor(colorText);
        String iconName = string(entry, "icon");
        ShoutoutIcons icon = ShoutoutIcons.fromName(iconName);
        if (icon == null && iconName != null && !iconName.isBlank() && WARNED_ICONS.add(iconName)) {
            ReTabbed.LOGGER.warn("[CRT] unknown shoutout icon '{}'; known icons are {}", iconName,
                    List.of(ShoutoutIcons.values()));
        }
        MiniText.Led led = MiniText.parseLed(name.strip(), icon != null ? 1 : 0);
        int fallback = color == null ? DEFAULT_COLOR : 0xFF000000 | color;
        return new Shoutout(MiniTextComponent.of(led.spans()),
                tooltip == null || tooltip.isBlank() ? null : MiniTextComponent.of(tooltip),
                fallback, icon, icon == null ? null : iconTint(string(entry, "iconColor"), led, fallback));
    }

    // Sample and resource loading
    private static Board sample() {
        Board board = sample;
        if (board == null) {
            board = resource(SAMPLE);
            sample = board;
        }
        return board;
    }

    private static Board bundled() {
        return resource(BUNDLED);
    }

    private static Board resource(String path) {
        try (InputStream in = RemoteShoutouts.class.getResourceAsStream(path)) {
            if (in == null) {
                return Board.EMPTY;
            }
            Board parsed = parse(in.readAllBytes());
            return parsed != null ? parsed : Board.EMPTY;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to read shoutouts resource {}", path, e);
            return Board.EMPTY;
        }
    }

    // Helpers
    private static int[] iconTint(String iconColor, MiniText.Led led, int fallback) {
        if (iconColor != null && !iconColor.isBlank()) {
            String raw = iconColor.strip();
            int[] columns = MiniText.parseLed(raw.startsWith("<") ? raw : "<" + raw + ">", ShoutoutIcons.SIZE)
                    .leadColors();
            boolean complete = true;
            for (int rgb : columns) {
                complete &= rgb != MiniText.NO_COLOR;
            }
            if (complete) {
                return columns;
            }
        }
        int lead = led.leadColors().length > 0 ? led.leadColors()[0] : MiniText.NO_COLOR;
        if (lead != MiniText.NO_COLOR) {
            return new int[] {lead};
        }
        return fallback != DEFAULT_COLOR ? new int[] {fallback & 0xFFFFFF} : null;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static Path projectFile() {
        Path projectRoot = Path.of("").toAbsolutePath().getParent();
        return projectRoot == null ? null : projectRoot.resolve("shoutouts.json");
    }
}
