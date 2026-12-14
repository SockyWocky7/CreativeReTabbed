package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.LegacyIds;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class BannerPools {

    // Constants
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, List<String>>>() {}.getType();
    private static final ResourceLocation RESOURCE =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "banner_pools.json");

    // State
    private static Map<String, List<String>> cached;
    private static Map<String, List<String>> remoteAtLoad;
    private static final Map<ResourceLocation, List<String>> merged = new HashMap<>();
    private static List<RemoteBanners.RemoteContributor> indexAtMerge;

    // Construction
    private BannerPools() {}

    // Pool queries
    public static List<String> poolFor(ResourceLocation tabId) {
        Map<String, List<String>> explicit = load();
        List<RemoteBanners.RemoteContributor> index = RemoteBanners.contributors();
        if (indexAtMerge != index) {
            merged.clear();
            indexAtMerge = index;
        }
        return merged.computeIfAbsent(tabId, id -> withIndexAssignments(id, explicit.get(id.toString())));
    }

    // Merging index assignments
    private static List<String> withIndexAssignments(ResourceLocation tabId, List<String> explicit) {
        LinkedHashSet<String> refs = new LinkedHashSet<>();
        Set<String> names = new HashSet<>();
        if (explicit != null) {
            refs.addAll(explicit);
            explicit.forEach(ref -> names.add(fileName(ref)));
        }
        for (String ref : RemoteBanners.assignedRefs(tabId)) {
            if (names.add(fileName(ref))) {
                refs.add(ref);
            }
        }
        if (!refs.isEmpty() || BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(tabId)) {
            refs.addAll(ShippedBanners.allocatedTo(tabId, List.copyOf(refs)));
        }
        return List.copyOf(refs);
    }

    private static String fileName(String ref) {
        int cut = Math.max(ref.lastIndexOf('/'), ref.lastIndexOf(':'));
        return ref.substring(cut + 1).toLowerCase(Locale.ROOT);
    }

    // Loading
    public static void invalidate() {
        cached = null;
        remoteAtLoad = null;
        merged.clear();
    }

    private static Map<String, List<String>> load() {
        Map<String, List<String>> remote = RemoteBannerPools.hasEverCached()
                ? RemoteBannerPools.poolsSnapshot()
                : null;
        if (cached != null && remoteAtLoad == remote) {
            return cached;
        }
        remoteAtLoad = remote;
        cached = withCurrentIds(read());
        merged.clear();
        return cached;
    }

    private static Map<String, List<String>> withCurrentIds(Map<String, List<String>> pools) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : pools.entrySet()) {
            List<String> refs = entry.getValue();
            out.put(entry.getKey(), refs == null ? List.of() : refs.stream().map(LegacyIds::remapText).toList());
        }
        return out;
    }

    private static Map<String, List<String>> read() {
        Map<String, List<String>> fromSource = loadFromDevFile();
        if (fromSource != null) {
            return fromSource;
        }
        if (RemoteBannerPools.hasEverCached()) {
            return RemoteBannerPools.poolsSnapshot();
        }
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(RESOURCE);
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            Map<String, List<String>> data = GSON.fromJson(reader, MAP_TYPE);
            return data != null ? data : Map.of();
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }

    private static Map<String, List<String>> loadFromDevFile() {
        Path devFile = resolveDevFile();
        if (devFile == null || !Files.exists(devFile)) {
            return null;
        }
        try (Reader reader = Files.newBufferedReader(devFile, StandardCharsets.UTF_8)) {
            Map<String, List<String>> data = GSON.fromJson(reader, MAP_TYPE);
            return data != null ? data : Map.of();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    // Dev file writing
    public static final class DevWriteException extends Exception {
        public DevWriteException(String message) {
            super(message);
        }
    }

    public static void setPool(ResourceLocation tabId, List<String> refs) throws IOException, DevWriteException {
        Path devFile = resolveDevFile();
        if (devFile == null) {
            throw new DevWriteException("not running from source (gradlew runClient)");
        }
        Map<String, List<String>> data = new LinkedHashMap<>();
        if (Files.exists(devFile)) {
            try (Reader reader = Files.newBufferedReader(devFile, StandardCharsets.UTF_8)) {
                Map<String, List<String>> existing = GSON.fromJson(reader, MAP_TYPE);
                if (existing != null) {
                    data.putAll(existing);
                }
            }
        }
        if (refs.isEmpty()) {
            data.remove(tabId.toString());
        } else {
            data.put(tabId.toString(), refs);
        }
        AtomicFiles.writeString(devFile, new GsonBuilder().setPrettyPrinting().create().toJson(data));
        invalidate();
    }

    // Helpers
    private static Path resolveDevFile() {
        Path cwd = Path.of("").toAbsolutePath();
        Path projectRoot = cwd.getParent();
        if (projectRoot == null || !Files.isDirectory(projectRoot.resolve("src/main/resources"))) {
            return null;
        }
        return projectRoot.resolve("src/main/resources/assets/creativeretabbed/banner_pools.json");
    }
}

