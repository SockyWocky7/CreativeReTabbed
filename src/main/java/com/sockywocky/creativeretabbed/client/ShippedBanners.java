package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.sockywocky.creativeretabbed.PackDefaults;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.nativesections.ShippedArtOwner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

public final class ShippedBanners {

    // Constants
    private static final String MARKER = "banner";
    private static final String ROOT = "textures/gui";
    private static final int MIN_WIDTH = 160;
    private static final int MAX_WIDTH = 164;
    private static final int[] FALLBACK_FRAME_HEIGHTS = {18, 19, 17, 16};

    // State
    private static final Map<String, List<ResourceLocation>> BY_NAMESPACE = new LinkedHashMap<>();

    private static boolean swept = false;

    // Construction
    private ShippedBanners() {}

    // Cache reset
    public static void invalidate() {
        BY_NAMESPACE.clear();
        swept = false;
    }

    // Lookups
    public static String shippedLookRef(ResourceLocation tabId) {
        if (PackDefaults.bannerFor(tabId) != null || PackDefaults.nameFor(tabId) != null) {
            return null;
        }
        ResourceLocation art = bestFor(tabId.getNamespace());
        if (art == null) {
            return null;
        }
        String ref = BannerTextures.shippedRef(art);
        return BannerTextures.resolve(ref) != null ? ref : null;
    }

    public static List<String> galleryRefs() {
        sweep();
        Set<String> refs = new LinkedHashSet<>();
        for (List<ResourceLocation> found : BY_NAMESPACE.values()) {
            for (ResourceLocation art : found) {
                refs.add(BannerTextures.shippedRef(art));
            }
        }
        return List.copyOf(refs);
    }

    public static List<String> allocatedTo(ResourceLocation id, List<String> pool) {
        List<ResourceLocation> art = candidatesFor(id.getNamespace());
        if (art.isEmpty()) {
            return List.of();
        }
        Set<ResourceLocation> held = new java.util.HashSet<>();
        for (String ref : pool) {
            ResourceLocation sprite = BannerTextures.nativeSpriteOf(ref);
            if (sprite != null) {
                held.add(BannerTextures.nativeTexturePath(sprite));
            }
            ResourceLocation shipped = BannerTextures.shippedArtOf(ref);
            if (shipped != null) {
                held.add(shipped);
            }
        }
        List<String> out = new ArrayList<>();
        art.stream()
                .sorted(Comparator.comparingInt((ResourceLocation a) ->
                        ShippedArtOwner.stem(a.getPath()).equals(id.getPath()) ? 0 : 1))
                .filter(a -> !held.contains(a))
                .forEach(a -> out.add(BannerTextures.shippedRef(a)));
        return out;
    }

    private static ResourceLocation bestFor(String namespace) {
        List<ResourceLocation> found = candidatesFor(namespace);
        return found.isEmpty() ? null : found.get(0);
    }

    public static List<ResourceLocation> candidatesFor(String namespace) {
        sweep();
        return BY_NAMESPACE.getOrDefault(namespace, List.of());
    }

    // Resource sweep
    private static synchronized void sweep() {
        if (swept) {
            return;
        }
        swept = true;
        Map<ResourceLocation, Resource> found = Minecraft.getInstance().getResourceManager()
                .listResources(ROOT, p -> p.getPath().endsWith(".png")
                        && p.getPath().toLowerCase(Locale.ROOT).contains(MARKER));
        Set<String> namespaces = Minecraft.getInstance().getResourceManager().getNamespaces();
        for (Map.Entry<ResourceLocation, Resource> entry : found.entrySet()) {
            ResourceLocation art = entry.getKey();
            if (ShippedArtOwner.isPlaceholder(art.getPath()) || !isBannerShaped(art, entry.getValue())) {
                continue;
            }
            String owner = ShippedArtOwner.ownerOf(art.getNamespace(), art.getPath(), namespaces::contains);
            BY_NAMESPACE.computeIfAbsent(owner, k -> new ArrayList<>()).add(art);
        }
        for (List<ResourceLocation> usable : BY_NAMESPACE.values()) {
            usable.sort(Comparator.comparingInt(ShippedBanners::nameRank).thenComparing(ResourceLocation::toString));
        }
        ReTabbed.LOGGER.debug("[CRT] {} mod(s) ship a banner-shaped image of their own: {}",
                BY_NAMESPACE.size(), BY_NAMESPACE.keySet());
    }

    // Shape checks
    private static int nameRank(ResourceLocation art) {
        String stem = art.getPath().substring(art.getPath().lastIndexOf('/') + 1).replace(".png", "")
                .toLowerCase(Locale.ROOT);
        if (stem.equals(MARKER)) {
            return 0;
        }
        return stem.endsWith(MARKER) ? 1 : 2;
    }

    private static boolean isBannerShaped(ResourceLocation art, Resource resource) {
        int[] size = readSize(art, resource);
        if (size == null) {
            return false;
        }
        int width = size[0];
        int height = size[1];
        if (width < MIN_WIDTH || width > MAX_WIDTH || height <= 0) {
            return false;
        }
        Integer declared = declaredFrameHeight(resource, width, height);
        if (declared != null) {
            return declared > 0 && height % declared == 0;
        }
        for (int candidate : FALLBACK_FRAME_HEIGHTS) {
            if (height % candidate == 0) {
                return true;
            }
        }
        return false;
    }

    private static Integer declaredFrameHeight(Resource resource, int width, int height) {
        try {
            Optional<AnimationMetadataSection> anim = resource.metadata().getSection(AnimationMetadataSection.SERIALIZER);
            return anim.map(a -> a.calculateFrameSize(width, height).height()).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    // Animation timing
    public static int frameTicksOf(ResourceLocation art) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(art);
        if (resource.isEmpty()) {
            return 1;
        }
        try {
            return resource.get().metadata().getSection(AnimationMetadataSection.SERIALIZER)
                    .map(a -> Math.max(1, a.getDefaultFrameTime())).orElse(1);
        } catch (IOException e) {
            return 1;
        }
    }

    // PNG header reading
    private static int[] readSize(ResourceLocation art, Resource resource) {
        try (InputStream in = resource.open()) {
            byte[] header = in.readNBytes(24);
            if (header.length < 24) {
                return null;
            }
            return new int[] {intAt(header, 16), intAt(header, 20)};
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not measure the image {}", art, e);
            return null;
        }
    }

    private static int intAt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }
}
