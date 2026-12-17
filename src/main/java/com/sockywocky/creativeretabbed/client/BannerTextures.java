package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.LegacyIds;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.fml.loading.FMLPaths;

public final class BannerTextures {

    // Size
    public static final int WIDTH = 160;
    public static final int HEIGHT = 17;

    // Drawing
    public static void blitCropped(net.minecraft.client.gui.GuiGraphics g, ResourceLocation tex,
            int x, int y, int w, int h, int textureTotalHeight) {
        blitCropped(g, tex, x, y, w, h, 0, textureTotalHeight);
    }

    public static void blitCropped(net.minecraft.client.gui.GuiGraphics g, ResourceLocation tex,
            int x, int y, int w, int h, int frame, int textureTotalHeight) {
        int u = Math.max(0, (WIDTH - w) / 2);
        g.blit(tex, x, y, w, h, u, frame * HEIGHT, w, h, WIDTH, textureTotalHeight);
    }

    // Paths
    static final Path BANNERS_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed/banners");

    // Texture caches
    private static final Map<String, ResourceLocation> FILE_REGISTERED = new HashMap<>();
    private static final Map<String, ResourceLocation> REMOTE_REGISTERED = new HashMap<>();
    private static final Set<String> FILE_FAILED = new HashSet<>();
    private static final Set<String> REMOTE_FAILED = new HashSet<>();
    private static final Map<ResourceLocation, Integer> FILE_HEIGHTS = new HashMap<>();
    private static final Set<ResourceLocation> BUNDLED_REGISTERED = new HashSet<>();
    private static final Map<String, ResourceLocation> NATIVE_REGISTERED = new HashMap<>();
    private static final Set<String> NATIVE_FAILED = new HashSet<>();
    private static final Map<String, ResourceLocation> SHIPPED_REGISTERED = new HashMap<>();
    private static final Set<String> SHIPPED_FAILED = new HashSet<>();
    private static final Map<ResourceLocation, Integer> SOURCE_FRAME_TICKS = new HashMap<>();
    private static final Set<ResourceLocation> SOURCE_ALWAYS_ANIMATES = new HashSet<>();

    private static final Map<ResourceLocation, BakedTitle.Style> CLEANED = new HashMap<>();
    private static BakedTitle detector;

    // Frame sizes and reference prefixes
    private static final int NATIVE_FRAME_HEIGHT = 18;
    private static final int CONTENT_HEIGHT = 16;
    private static final int MAX_CROP_WIDTH = WIDTH + 4;
    private static final int MAX_CROP_FRAME_HEIGHT = CONTENT_HEIGHT + 4;

    private static final int[] FALLBACK_FRAME_HEIGHTS = {NATIVE_FRAME_HEIGHT, 19, HEIGHT, CONTENT_HEIGHT};
    private static final String NATIVE_PREFIX = "native:";
    private static final String SHIPPED_PREFIX = "shipped:";

    // Construction
    private BannerTextures() {}

    // Shipped reference helpers
    public static String animatedSectionRef(ResourceLocation art, float millis) {
        String ref = shippedRef(art);
        ResourceLocation texture = resolve(ref);
        if (texture != null) {
            int ticks = Math.max(1, Math.round(millis / 50f));
            if (!Integer.valueOf(ticks).equals(SOURCE_FRAME_TICKS.put(texture, ticks))) {
                BannerAnimation.invalidate(texture);
            }
        }
        return ref;
    }

    public static String shippedRef(ResourceLocation art) {
        return SHIPPED_PREFIX + art;
    }

    public static boolean isShippedRef(String ref) {
        return ref != null && ref.startsWith(SHIPPED_PREFIX);
    }

    public static ResourceLocation shippedArtOf(String ref) {
        return isShippedRef(ref) ? ResourceLocation.tryParse(ref.substring(SHIPPED_PREFIX.length())) : null;
    }

    // Native reference helpers
    public static String nativeRef(ResourceLocation sprite) {
        return NATIVE_PREFIX + sprite;
    }

    public static boolean isNativeRef(String ref) {
        return ref != null && ref.startsWith(NATIVE_PREFIX);
    }

    public static ResourceLocation nativeSpriteOf(String ref) {
        return isNativeRef(ref) ? ResourceLocation.tryParse(ref.substring(NATIVE_PREFIX.length())) : null;
    }

    // Native sprite paths and frame timing
    public static ResourceLocation nativeTexturePath(ResourceLocation sprite) {
        return ResourceLocation.fromNamespaceAndPath(sprite.getNamespace(),
                "textures/gui/sprites/" + sprite.getPath() + ".png");
    }

    public static int nativeFrameTicks(ResourceLocation sprite) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
                .getResource(nativeTexturePath(sprite));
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

    public static Integer sourceFrameTicks(ResourceLocation texture) {
        return SOURCE_FRAME_TICKS.get(texture);
    }

    public static boolean sourceAlwaysAnimates(ResourceLocation texture) {
        return SOURCE_ALWAYS_ANIMATES.contains(texture);
    }

    // Resolving references to textures
    public static ResourceLocation resolve(String ref) {
        if (ref == null) {
            return null;
        }
        // Bundled resource
        if (ref.startsWith("res:")) {
            ResourceLocation rl = LegacyIds.tryParse(ref.substring(4));
            if (rl != null) {
                ensureBundledRegistered(rl);
            }
            return rl;
        }
        // Uploaded file
        if (ref.startsWith("file:")) {
            String fileName = ref.substring(5);
            ResourceLocation cached = FILE_REGISTERED.get(fileName);
            if (cached != null || FILE_FAILED.contains(fileName)) {
                return cached;
            }
            return loadFileAndCache(BANNERS_DIR.resolve(fileName), fileName);
        }
        // Native sprite
        if (ref.startsWith(NATIVE_PREFIX)) {
            ResourceLocation cached = NATIVE_REGISTERED.get(ref);
            if (cached != null) {
                return cached;
            }
            ResourceLocation sprite = nativeSpriteOf(ref);
            return sprite != null && !NATIVE_FAILED.contains(ref) ? loadNativeAndCache(ref, sprite) : null;
        }
        // Shipped texture
        if (ref.startsWith(SHIPPED_PREFIX)) {
            ResourceLocation cached = SHIPPED_REGISTERED.get(ref);
            if (cached != null) {
                return cached;
            }
            ResourceLocation art = shippedArtOf(ref);
            return art != null && !SHIPPED_FAILED.contains(ref) ? loadShippedAndCache(ref, art) : null;
        }
        // Remote download
        if (ref.startsWith("remote:")) {
            String fileName = ref.substring(7);
            ResourceLocation cached = REMOTE_REGISTERED.get(fileName);
            if (cached != null || REMOTE_FAILED.contains(fileName)) {
                return cached;
            }
            return RemoteBanners.isCachedOnDisk(fileName)
                    ? loadRemoteAndCache(RemoteBanners.fileFor(fileName), fileName)
                    : null;
        }
        return LegacyIds.tryParse(ref);
    }

    // Gallery listing
    public static List<String> gallery() {
        Map<ResourceLocation, Resource> found = Minecraft.getInstance().getResourceManager()
                .listResources("textures/banner", p -> p.getPath().endsWith(".png"));
        List<String> bundled = new ArrayList<>();
        Set<String> bundledFileNames = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ResourceLocation tex : found.keySet()) {
            bundled.add(resRef(tex));
            bundledFileNames.add(tex.getPath().substring(tex.getPath().lastIndexOf('/') + 1));
        }
        bundled.sort(String.CASE_INSENSITIVE_ORDER);

        List<String> uploads = new ArrayList<>();
        if (Files.isDirectory(BANNERS_DIR)) {
            try (var files = Files.list(BANNERS_DIR)) {
                files.filter(p -> p.getFileName().toString().endsWith(".png"))
                        .forEach(p -> uploads.add("file:" + p.getFileName()));
            } catch (IOException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to list uploaded banners", e);
            }
        }
        uploads.sort(String.CASE_INSENSITIVE_ORDER);

        List<String> remotes = RemoteBanners.availableFilenames().stream()
                .filter(f -> !bundledFileNames.contains(f))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .map(f -> "remote:" + f)
                .toList();

        List<String> natives = NativeRegistry.galleryRefs();
        Set<ResourceLocation> nativeArt = new HashSet<>();
        for (String ref : natives) {
            ResourceLocation sprite = nativeSpriteOf(ref);
            if (sprite != null) {
                nativeArt.add(nativeTexturePath(sprite));
            }
        }
        List<String> shipped = ShippedBanners.galleryRefs().stream()
                .filter(ref -> !nativeArt.contains(shippedArtOf(ref)))
                .toList();

        List<String> out = new ArrayList<>(bundled.size() + uploads.size() + remotes.size()
                + natives.size() + shipped.size());
        out.addAll(bundled);
        out.addAll(natives);
        out.addAll(shipped);
        out.addAll(uploads);
        out.addAll(remotes);
        return out;
    }

    public static String resRef(ResourceLocation texture) {
        return "res:" + texture;
    }

    public static Optional<Integer> frameHeightFor(ResourceLocation texture) {
        return Optional.ofNullable(FILE_HEIGHTS.get(texture));
    }

    // File dialog
    public static Optional<Path> chooseFile() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.png"));
            filters.flip();
            String result = TinyFileDialogs.tinyfd_openFileDialog(
                    "Choose a banner PNG (160 wide; a multiple of 17 tall for animation)", "", filters, "PNG image (*.png)", false);
            if (result == null || result.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(Path.of(result));
        } catch (Throwable t) {
            ReTabbed.LOGGER.warn("[CRT] native file dialog unavailable", t);
            return Optional.empty();
        }
    }

    private static int previewsLeft;

    public static void beginFrame() {
        previewsLeft = 8;
        refreshChangedFiles();
        BoxTextures.refreshChangedFiles();
    }

    static boolean takePreview() {
        if (previewsLeft <= 0) {
            return false;
        }
        previewsLeft--;
        return true;
    }

    static boolean available(String ref) {
        if (ref == null) {
            return false;
        }
        if (ref.startsWith("remote:")) {
            String file = ref.substring(7);
            return !REMOTE_FAILED.contains(file) && (RemoteBanners.isAvailable(file)
                    || RemoteBanners.isCachedOnDisk(file));
        }
        if (ref.startsWith("file:")) {
            String file = ref.substring(5);
            return !FILE_FAILED.contains(file) && Files.isRegularFile(BANNERS_DIR.resolve(file));
        }
        if (isNativeRef(ref) || isShippedRef(ref)) {
            ResourceLocation source = isNativeRef(ref) ? nativeSpriteOf(ref) : shippedArtOf(ref);
            return source != null && !NATIVE_FAILED.contains(ref) && !SHIPPED_FAILED.contains(ref)
                    && Minecraft.getInstance().getResourceManager()
                            .getResource(isNativeRef(ref) ? nativeTexturePath(source) : source).isPresent();
        }
        return LegacyIds.tryParse(ref.startsWith("res:") ? ref.substring(4) : ref) != null;
    }

    static ResourceLocation preview(String ref) {
        boolean cold = ref.startsWith("remote:") && !REMOTE_REGISTERED.containsKey(ref.substring(7))
                        && !REMOTE_FAILED.contains(ref.substring(7))
                || ref.startsWith("file:") && !FILE_REGISTERED.containsKey(ref.substring(5))
                        && !FILE_FAILED.contains(ref.substring(5))
                || isNativeRef(ref) && !NATIVE_REGISTERED.containsKey(ref) && !NATIVE_FAILED.contains(ref)
                || isShippedRef(ref) && !SHIPPED_REGISTERED.containsKey(ref) && !SHIPPED_FAILED.contains(ref)
                || ref.startsWith("res:") && !BUNDLED_REGISTERED.contains(LegacyIds.tryParse(ref.substring(4)));
        return !cold || takePreview() ? resolve(ref) : null;
    }

    public static void reloadResources() {
        Set<String> converted = new HashSet<>(NATIVE_REGISTERED.keySet());
        converted.addAll(SHIPPED_REGISTERED.keySet());
        Set<ResourceLocation> bundled = Set.copyOf(BUNDLED_REGISTERED);
        Set<ResourceLocation> release = new HashSet<>(NATIVE_REGISTERED.values());
        release.addAll(SHIPPED_REGISTERED.values());
        release.addAll(bundled);
        for (ResourceLocation texture : release) {
            Minecraft.getInstance().getTextureManager().release(texture);
            SOURCE_FRAME_TICKS.remove(texture);
            SOURCE_ALWAYS_ANIMATES.remove(texture);
            FILE_HEIGHTS.remove(texture);
        }
        detector = null;
        CLEANED.clear();
        NATIVE_REGISTERED.clear();
        SHIPPED_REGISTERED.clear();
        BUNDLED_REGISTERED.clear();
        NATIVE_FAILED.clear();
        SHIPPED_FAILED.clear();
        FILE_FAILED.clear();
        REMOTE_FAILED.clear();
        BannerAnimation.invalidateAll();
        BannerPools.invalidate();
        BoxTextures.reloadResources();
        bundled.forEach(BannerTextures::ensureBundledRegistered);
        converted.forEach(BannerTextures::resolve);
    }

    // Cache and file management
    static void refreshChangedFiles() {
        String file;
        while ((file = RemoteBanners.pollChangedFile()) != null) {
            REMOTE_FAILED.remove(file);
            ResourceLocation old = REMOTE_REGISTERED.remove(file);
            if (old != null) {
                Minecraft.getInstance().getTextureManager().release(old);
                FILE_HEIGHTS.remove(old);
                SOURCE_FRAME_TICKS.remove(old);
                BannerAnimation.invalidate(old);
                loadRemoteAndCache(RemoteBanners.fileFor(file), file);
            }
        }
    }

    public static void invalidateRemoteCache() {
        for (ResourceLocation rl : REMOTE_REGISTERED.values()) {
            Minecraft.getInstance().getTextureManager().release(rl);
            FILE_HEIGHTS.remove(rl);
            SOURCE_FRAME_TICKS.remove(rl);
            BannerAnimation.invalidate(rl);
        }
        REMOTE_REGISTERED.clear();
        REMOTE_FAILED.clear();
    }

    public static boolean deleteFile(String ref) {
        if (ref == null || !ref.startsWith("file:")) {
            return false;
        }
        String fileName = ref.substring(5);
        if (fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")
                || !fileName.toLowerCase(Locale.ROOT).endsWith(".png")) {
            return false;
        }
        try {
            Files.deleteIfExists(BANNERS_DIR.resolve(fileName));
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to delete banner image {}", fileName, e);
            return false;
        }
        invalidateUpload(fileName);
        return true;
    }

    static void invalidateUpload(String fileName) {
        FILE_FAILED.remove(fileName);
        ResourceLocation registered = FILE_REGISTERED.remove(fileName);
        if (registered != null) {
            Minecraft.getInstance().getTextureManager().release(registered);
            FILE_HEIGHTS.remove(registered);
            BannerAnimation.invalidate(registered);
        }
    }

    public static String importFile(Path source) throws IOException {
        Files.createDirectories(BANNERS_DIR);
        String fileName = dedupedName(sanitizeStem(source.getFileName().toString()));
        Path dst = BANNERS_DIR.resolve(fileName);
        Files.copy(source, dst, StandardCopyOption.REPLACE_EXISTING);
        FILE_FAILED.remove(fileName);
        loadFileAndCache(dst, fileName);
        return "file:" + fileName;
    }

    // Texture loading
    private static void ensureBundledRegistered(ResourceLocation rl) {
        if (BUNDLED_REGISTERED.contains(rl)) {
            return;
        }
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(rl);
        if (resource.isEmpty()) {
            return;
        }
        try (InputStream in = resource.get().open()) {
            NativeImage image = NativeImage.read(in);
            FILE_HEIGHTS.put(rl, image.getHeight());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(image));
            BUNDLED_REGISTERED.add(rl);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to register bundled banner texture {}", rl, e);
        }
    }

    static ResourceLocation uploadId(String fileName) {
        return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "custom_banner/" + sanitizeStem(fileName));
    }

    private static ResourceLocation loadFileAndCache(Path path, String fileName) {
        ResourceLocation rl = uploadId(fileName);
        try (InputStream in = Files.newInputStream(path)) {
            NativeImage resized = resizeForImport(NativeImage.read(in));
            FILE_HEIGHTS.put(rl, resized.getHeight());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(resized));
            FILE_REGISTERED.put(fileName, rl);
            BannerAnimation.invalidate(rl);
            return rl;
        } catch (IOException e) {
            FILE_FAILED.add(fileName);
            ReTabbed.LOGGER.warn("[CRT] failed to load banner image {}", path, e);
            return null;
        }
    }

    private static ResourceLocation loadRemoteAndCache(Path path, String fileName) {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "custom_banner/remote/" + sanitizeStem(fileName));
        try (InputStream in = Files.newInputStream(path)) {
            NativeImage resized = resizeForImport(NativeImage.read(in));
            FILE_HEIGHTS.put(rl, resized.getHeight());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(resized));
            REMOTE_REGISTERED.put(fileName, rl);
            Integer ticks = RemoteBanners.frameTicks(fileName);
            if (ticks != null) {
                SOURCE_FRAME_TICKS.put(rl, ticks);
            }
            BannerAnimation.invalidate(rl);
            return rl;
        } catch (IOException e) {
            REMOTE_FAILED.add(fileName);
            ReTabbed.LOGGER.warn("[CRT] failed to load remote banner image {}", path, e);
            return null;
        }
    }

    private static ResourceLocation loadNativeAndCache(String ref, ResourceLocation sprite) {
        ResourceLocation source = nativeTexturePath(sprite);
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(source);
        if (resource.isEmpty()) {
            NATIVE_FAILED.add(ref);
            ReTabbed.LOGGER.warn("[CRT] no image behind the sprite {}, so its banner cannot be reused", sprite);
            return null;
        }
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "native_banner/" + sanitizeStem(sprite.getNamespace() + "_" + sprite.getPath()));
        ResourceLocation registered = convertAndRegister(resource.get(), rl);
        if (registered == null) {
            NATIVE_FAILED.add(ref);
            ReTabbed.LOGGER.warn("[CRT] failed to convert the banner sprite {}", sprite);
            return null;
        }
        SOURCE_FRAME_TICKS.put(registered, nativeFrameTicks(sprite));
        BannerAnimation.invalidate(registered);
        NATIVE_REGISTERED.put(ref, registered);
        return registered;
    }

    private static ResourceLocation loadShippedAndCache(String ref, ResourceLocation art) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(art);
        if (resource.isEmpty()) {
            SHIPPED_FAILED.add(ref);
            ReTabbed.LOGGER.warn("[CRT] the banner image {} is gone, so it cannot be reused", art);
            return null;
        }
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                "shipped_banner/" + sanitizeStem(art.getNamespace() + "_" + art.getPath()));
        ResourceLocation registered = convertAndRegister(resource.get(), rl);
        if (registered == null) {
            SHIPPED_FAILED.add(ref);
            ReTabbed.LOGGER.warn("[CRT] failed to convert the banner image {}", art);
            return null;
        }
        SOURCE_FRAME_TICKS.put(registered, ShippedBanners.frameTicksOf(art));
        SOURCE_ALWAYS_ANIMATES.add(registered);
        BannerAnimation.invalidate(registered);
        SHIPPED_REGISTERED.put(ref, registered);
        return registered;
    }

    private static ResourceLocation convertAndRegister(Resource resource, ResourceLocation rl) {
        try (InputStream in = resource.open()) {
            NativeImage converted = convertNative(NativeImage.read(in), resource, rl);
            FILE_HEIGHTS.put(rl, converted.getHeight());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(converted));
            BannerAnimation.invalidate(rl);
            return rl;
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] could not read a banner image for {}", rl, e);
            return null;
        }
    }

    private static int frameHeightOf(Resource resource, NativeImage src) {
        try {
            Optional<AnimationMetadataSection> anim = resource.metadata().getSection(AnimationMetadataSection.SERIALIZER);
            if (anim.isPresent()) {
                int declared = anim.get().calculateFrameSize(src.getWidth(), src.getHeight()).height();
                if (declared > 0 && src.getHeight() % declared == 0) {
                    return declared;
                }
            }
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] unreadable animation metadata on a banner sprite", e);
        }
        for (int candidate : FALLBACK_FRAME_HEIGHTS) {
            if (src.getHeight() % candidate == 0) {
                return candidate;
            }
        }
        return src.getHeight();
    }

    // Bitmap fonts
    private static BakedTitle titleDetector() {
        if (detector == null) {
            detector = new BakedTitle();
            var font = ResourceLocation.withDefaultNamespace("textures/font/ascii.png");
            for (Resource resource : Minecraft.getInstance().getResourceManager().getResourceStack(font)) {
                try (InputStream stream = resource.open(); NativeImage image = NativeImage.read(stream)) {
                    if (image.getWidth() == 128 && image.getHeight() == 128) detector.addFont(image::getPixelRGBA);
                } catch (IOException | RuntimeException e) {
                    ReTabbed.LOGGER.warn("[CRT] Could not read bitmap font for banner detection", e);
                }
            }
        }
        return detector;
    }

    public static boolean hasCleanedTitle(String ref) {
        return CLEANED.containsKey(resolve(ref));
    }

    static BakedTitle.Style detectedTitle(ResourceLocation texture) {
        return CLEANED.get(texture);
    }

    public static boolean hasDetectedTitle(DeclaredLook look) {
        if (look == null) return false;
        String ref = look.bannerRef();
        return CLEANED.containsKey(isNativeRef(ref) ? NATIVE_REGISTERED.get(ref) : SHIPPED_REGISTERED.get(ref));
    }

    private static int argb(int abgr) {
        return Integer.reverseBytes(abgr << 8 | abgr >>> 24);
    }

    public static DeclaredLook withDetectedTitle(DeclaredLook look) {
        if (look == null || (!isNativeRef(look.bannerRef()) && !isShippedRef(look.bannerRef()))) return look;
        BakedTitle.Style style = CLEANED.get(resolve(look.bannerRef()));
        if (style == null) return look;
        Component title = look.title();
        if (title == null || title.getString().isBlank()) title = Component.literal(style.text());
        return new DeclaredLook(title, look.bannerRef(), look.hoverOnly(), look.bannerColor(),
                argb(style.primary()), style.secondary() == null ? null : argb(style.secondary()), style.split(),
                style.shadow() != null, style.shadow() == null ? null : argb(style.shadow()), look.boxColor());
    }

    // Image conversion
    private static NativeImage convertNative(NativeImage src, Resource resource, ResourceLocation texture) {
        int frameHeight = Math.max(1, frameHeightOf(resource, src));
        int frames = Math.max(1, src.getHeight() / frameHeight);
        boolean croppable = src.getWidth() >= WIDTH && src.getWidth() <= MAX_CROP_WIDTH
                && frameHeight >= CONTENT_HEIGHT && frameHeight <= MAX_CROP_FRAME_HEIGHT;
        int insetX = croppable ? (src.getWidth() - WIDTH) / 2 : 0;
        int insetY = croppable ? Math.min(1, frameHeight - CONTENT_HEIGHT) : 0;

        int[][] sheet = new int[frames][WIDTH * CONTENT_HEIGHT];
        NativeImage dst = new NativeImage(WIDTH, HEIGHT * frames, false);
        for (int frame = 0; frame < frames; frame++) {
            int srcTop = frame * frameHeight;
            int[] pixels = sheet[frame];
            for (int y = 0; y < CONTENT_HEIGHT; y++) {
                int sy = croppable ? srcTop + insetY + y : srcTop + y * frameHeight / CONTENT_HEIGHT;
                for (int x = 0; x < WIDTH; x++) {
                    int sx = croppable ? insetX + x : x * src.getWidth() / WIDTH;
                    pixels[y * WIDTH + x] = src.getPixelRGBA(sx, Math.min(sy, src.getHeight() - 1));
                }
            }
        }
        src.close();
        BakedTitle.Style style = croppable ? titleDetector().clean(sheet) : null;
        if (style != null) CLEANED.put(texture, style);
        for (int frame = 0; frame < frames; frame++) {
            int dstTop = frame * HEIGHT;
            int[] pixels = sheet[frame];
            for (int i = 0; i < pixels.length; i++) {
                dst.setPixelRGBA(i % WIDTH, dstTop + i / WIDTH, pixels[i]);
            }
            for (int x = 0; x < WIDTH; x++) {
                dst.setPixelRGBA(x, dstTop + HEIGHT - 1, dst.getPixelRGBA(x, dstTop + CONTENT_HEIGHT - 1));
            }
        }
        return dst;
    }

    private static NativeImage resizeForImport(NativeImage src) {
        int targetHeight = (src.getHeight() % HEIGHT == 0 && src.getHeight() > 0) ? src.getHeight() : HEIGHT;
        if (src.getWidth() == WIDTH && src.getHeight() == targetHeight) {
            return src;
        }
        NativeImage dst = new NativeImage(WIDTH, targetHeight, false);
        for (int y = 0; y < targetHeight; y++) {
            int sy = y * src.getHeight() / targetHeight;
            for (int x = 0; x < WIDTH; x++) {
                int sx = x * src.getWidth() / WIDTH;
                dst.setPixelRGBA(x, y, src.getPixelRGBA(sx, sy));
            }
        }
        src.close();
        return dst;
    }

    // File name helpers
    static String sanitizeStem(String rawFileName) {
        String stem = rawFileName.replaceFirst("(?i)\\.png$", "");
        return stem.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    private static String dedupedName(String stem) {
        String name = stem + ".png";
        int suffix = 2;
        while (Files.exists(BANNERS_DIR.resolve(name))) {
            name = stem + "_" + suffix + ".png";
            suffix++;
        }
        return name;
    }
}

