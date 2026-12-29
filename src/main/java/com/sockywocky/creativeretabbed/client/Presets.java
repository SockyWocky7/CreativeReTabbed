package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.AutoCombines;
import com.sockywocky.creativeretabbed.FamilyProfiles;
import com.sockywocky.creativeretabbed.HubHosts;
import com.sockywocky.creativeretabbed.LegacyIds;
import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.CustomTabRegistry;
import com.sockywocky.creativeretabbed.EmiPlusPlusCompat;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.mcexpanded.fancytabsections.creativetab.BannerRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.fml.loading.FMLPaths;

public final class Presets {
    // Constants
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PRESETS_DIR = FMLPaths.CONFIGDIR.get().resolve("creativeretabbed/presets");

    // Construction
    private Presets() {}

    // Preset data
    public record PresetData(String name, int bannerColor, String bannerGradient, List<String> sectionColors, List<String> banners,
            List<String> animatedBanners, boolean tintedBox, int boxColor, List<String> boxColors,
            List<String> boxTextures, int textColor, String textGradient, List<String> textColors, boolean twoTone,
            int textSecondaryColor, String textSecondaryGradient, List<String> textSecondaryColors,
            Integer textOutlineColor, String textOutlineGradient, List<String> textOutlineColors,
            Boolean titleTextShadow, List<String> titleTextShadowSections,
            Integer textShadowColor, List<String> textShadowColors,
            Double scrollCutoff, List<String> scrollCutoffs,
            Double twoToneSplit, List<String> textSplits,
            List<String> sectionOrder, List<String> sectionNames,
            List<String> forceInclude, List<String> forceExclude, List<String> routes, List<String> extraMainSections,
            List<String> highlightColors, boolean showAllBanners, List<String> extraBannerPool,
            boolean images, boolean barebones, List<String> textOutlineShapes, List<String> textShadowOffsets,
            List<String> hubMoves, StudioPreset studio) {
    }

    private static final List<String> CORE_FIELDS = List.of("bannerColor", "sectionColors", "banners", "tintedBox",
            "boxColor", "boxColors", "textColor", "textColors", "twoTone", "textSecondaryColor",
            "textSecondaryColors", "sectionOrder", "sectionNames");

    // Null-safe helpers
    private static List<String> orEmpty(List<String> list) {
        return Objects.requireNonNullElse(list, List.of());
    }

    private static String orEmptyStr(String s) {
        return Objects.requireNonNullElse(s, "");
    }

    // Gallery entry
    public record PresetRef(String ref, String name) {
        public boolean builtin() {
            return ref.startsWith("res:");
        }
    }

    // Capturing and applying
    public static PresetData captureCurrent(String name) throws IOException {
        List<String> bannerRefs = new ArrayList<>(Config.BANNERS.get());
        bannerRefs.addAll(Config.EXTRA_BANNER_POOL.get());
        StudioPreset studio = StudioPreset.capture(PresetImages.capture(BannerTextures.BANNERS_DIR, bannerRefs),
                PresetImages.capture(BoxTextures.BOX_DIR, List.copyOf(Config.BOX_TEXTURES.get())));
        return capture(name, studio);
    }

    private static PresetData capture(String name, StudioPreset studio) {
        return new PresetData(name,
                Config.DEFAULT_BANNER_COLOR.get(), Config.DEFAULT_BANNER_GRADIENT.get(),
                List.copyOf(Config.SECTION_COLORS.get()), List.copyOf(Config.BANNERS.get()),
                List.copyOf(Config.ANIMATED_BANNERS.get()), Config.tintedTextBox(), Config.DEFAULT_BOX_COLOR.get(),
                List.copyOf(Config.BOX_COLORS.get()), List.copyOf(Config.BOX_TEXTURES.get()),
                Config.DEFAULT_TEXT_COLOR.get(), Config.DEFAULT_TEXT_GRADIENT.get(), List.copyOf(Config.TEXT_COLORS.get()),
                Config.TWO_TONE_TEXT.get(), Config.DEFAULT_TEXT_SECONDARY_COLOR.get(), Config.DEFAULT_TEXT_SECONDARY_GRADIENT.get(),
                List.copyOf(Config.TEXT_SECONDARY_COLORS.get()),
                Config.DEFAULT_TEXT_OUTLINE_COLOR.get(), Config.DEFAULT_TEXT_OUTLINE_GRADIENT.get(),
                List.copyOf(Config.TEXT_OUTLINE_COLORS.get()),
                Config.TITLE_TEXT_SHADOW.get(), List.copyOf(Config.TITLE_TEXT_SHADOW_SECTIONS.get()),
                Config.DEFAULT_TEXT_SHADOW_COLOR.get(), List.copyOf(Config.TEXT_SHADOW_COLORS.get()),
                Config.DEFAULT_SCROLL_CUTOFF.get(), List.copyOf(Config.SCROLL_CUTOFFS.get()),
                Config.DEFAULT_TWO_TONE_SPLIT.get(), List.copyOf(Config.TEXT_SPLITS.get()),
                List.copyOf(Config.SECTION_ORDER.get()), List.copyOf(Config.SECTION_NAMES.get()),
                List.copyOf(Config.FORCE_INCLUDE.get()), List.copyOf(Config.FORCE_EXCLUDE.get()),
                List.copyOf(Config.ROUTES.get()), List.copyOf(Config.EXTRA_MAIN_SECTIONS.get()),
                List.copyOf(Config.HIGHLIGHT_COLORS.get()), Config.showAllBanners(),
                List.copyOf(Config.EXTRA_BANNER_POOL.get()), false, false,
                List.copyOf(Config.TEXT_OUTLINE_SHAPES.get()), List.copyOf(Config.TEXT_SHADOW_OFFSETS.get()),
                List.copyOf(Config.HUB_MOVES.get()), studio);
    }

    public static boolean applyAndRecompose(PresetData data) throws IOException {
        Set<ResourceLocation> changedTabs = apply(data);
        try {
            if (data.studio() != null && data.studio().requiredSlots() > TabLayoutStore.registeredSlotCount()) {
                invalidate(changedTabs);
                return true;
            }
            refresh(changedTabs);
        } catch (RuntimeException | LinkageError e) {
            ReTabbed.LOGGER.warn("[CRT] preset saved but could not refresh the creative tabs", e);
            return true;
        }
        return false;
    }

    private static void invalidate(Set<ResourceLocation> changedTabs) {
        changedTabs.forEach(CustomTabRegistry::invalidateIcon);
        BannerAnimation.invalidatePlayback();
    }

    static void refresh(Set<ResourceLocation> changedTabs) {
        invalidate(changedTabs);
        if (Minecraft.getInstance().level == null
                || !ReTabbed.organize(ClientRegistries.displayParams())) {
            applyLive();
        }
        recompose();
    }

    static Set<ResourceLocation> apply(PresetData data) throws IOException {
        if (data.studio() != null) {
            return applyStudio(data);
        }
        if (data.barebones()) {
            PresetData settings = capture("", StudioPreset.capture(Map.of(), Map.of()));
            List<TabLayout> previous = settings.studio().layouts();
            List<TabLayout> flattened = previous.stream().map(Presets::withoutSections).toList();
            if (!previous.equals(flattened)) {
                TabLayoutStore.replaceAll(flattened);
            }
            try {
                Config.batch(Presets::applyBarebones);
            } catch (RuntimeException e) {
                rollback(settings, e);
                throw e;
            }
            return Set.of();
        }
        Config.batch(() -> writeToConfig(data, Map.of(), Map.of()));
        return Set.of();
    }

    private static Set<ResourceLocation> applyStudio(PresetData data) throws IOException {
        StudioPreset studio = data.studio();
        var banners = PresetImages.decode(BannerTextures.BANNERS_DIR, studio.bannerImages());
        var boxes = PresetImages.decode(BoxTextures.BOX_DIR, studio.boxImages());
        try (var files = new PresetImages.Restoration()) {
            Map<String, String> renamedBanners = files.restore(BannerTextures.BANNERS_DIR, banners);
            Map<String, String> renamedBoxes = files.restore(BoxTextures.BOX_DIR, boxes);
            Set<ResourceLocation> changed = installStudio(data, renamedBanners, renamedBoxes);
            files.commit();
            return changed;
        }
    }

    private static Set<ResourceLocation> installStudio(PresetData data, Map<String, String> renamedBanners,
            Map<String, String> renamedBoxes) throws IOException {
        StudioPreset studio = data.studio();
        var banners = studio.bannerImages();
        var boxes = studio.boxImages();
        banners.keySet().forEach(name -> BannerTextures.invalidateUpload(renamedBanners.getOrDefault(name, name)));
        boxes.keySet().forEach(name -> BoxTextures.invalidateUpload(renamedBoxes.getOrDefault(name, name)));
        PresetData previous = capture("", StudioPreset.capture(Map.of(), Map.of()));
        TabLayoutStore.replaceAll(studio.layouts());
        try {
            Config.batch(() -> writeToConfig(data, renamedBanners, renamedBoxes));
        } catch (RuntimeException e) {
            rollback(previous, e);
            throw e;
        }
        Set<ResourceLocation> changedTabs = new HashSet<>();
        previous.studio().layouts().forEach(layout -> changedTabs.add(layout.id()));
        studio.layouts().forEach(layout -> changedTabs.add(layout.id()));
        return changedTabs;
    }

    private static void rollback(PresetData previous, RuntimeException failure) {
        try {
            TabLayoutStore.replaceAll(previous.studio().layouts());
        } catch (IOException | RuntimeException rollback) {
            failure.addSuppressed(rollback);
        }
        try {
            Config.batch(() -> writeToConfig(previous, Map.of(), Map.of()));
        } catch (RuntimeException rollback) {
            failure.addSuppressed(rollback);
        }
    }

    public static void recompose() {
        BannerRenderer.CURRENT_TAB = null;
        EmiPlusPlusCompat.refreshTabs();
    }

    // Config writing
    private static void writeToConfig(PresetData data, Map<String, String> renamedBanners,
            Map<String, String> renamedBoxes) {
        if (data.images()) {
            applyTopPoolImages();
            return;
        }
        Config.applyAppearance(data.bannerColor(), orEmptyStr(data.bannerGradient()), orEmpty(data.sectionColors()),
                PresetImages.remapRefs(orEmpty(data.banners()), renamedBanners),
                PresetImages.remapAnimation(orEmpty(data.animatedBanners()), renamedBanners),
                data.tintedBox(), data.boxColor(), orEmpty(data.boxColors()),
                PresetImages.remapRefs(orEmpty(data.boxTextures()), renamedBoxes),
                data.textColor(), orEmptyStr(data.textGradient()), orEmpty(data.textColors()), data.twoTone(),
                data.textSecondaryColor(), orEmptyStr(data.textSecondaryGradient()), orEmpty(data.textSecondaryColors()),
                orEmpty(data.highlightColors()), data.showAllBanners(),
                PresetImages.remapRefs(orEmpty(data.extraBannerPool()), renamedBanners));
        Config.applyTextOutlineDefaults(
                data.textOutlineColor() != null ? data.textOutlineColor() : Config.DEFAULT_TEXT_OUTLINE_COLOR.getDefault(),
                orEmptyStr(data.textOutlineGradient()), orEmpty(data.textOutlineColors()));
        Config.applyAppearanceExtras(
                data.titleTextShadow() != null ? data.titleTextShadow() : Config.TITLE_TEXT_SHADOW.getDefault(),
                orEmpty(data.titleTextShadowSections()),
                data.textShadowColor() != null ? data.textShadowColor() : Config.DEFAULT_TEXT_SHADOW_COLOR.getDefault(),
                orEmpty(data.textShadowColors()),
                data.scrollCutoff() != null ? data.scrollCutoff() : Config.DEFAULT_SCROLL_CUTOFF.getDefault(),
                orEmpty(data.scrollCutoffs()),
                data.twoToneSplit() != null ? data.twoToneSplit() : Config.DEFAULT_TWO_TONE_SPLIT.getDefault(),
                orEmpty(data.textSplits()));
        Config.applyTitleExtras(orEmpty(data.textOutlineShapes()), orEmpty(data.textShadowOffsets()));
        Config.applyOrganization(orEmpty(data.sectionOrder()), orEmpty(data.sectionNames()));
        Config.applyAbsorption(orEmpty(data.forceInclude()), orEmpty(data.forceExclude()),
                orEmpty(data.routes()), orEmpty(data.extraMainSections()));
        Config.applyHubMoves(orEmpty(data.hubMoves()));
        if (data.studio() != null) {
            data.studio().applySettings(renamedBanners);
        }
    }

    // Barebones preset
    private static void applyBarebones() {
        if (Minecraft.getInstance().level != null) {
            AutoCombines.refresh(ClientRegistries.displayParams());
        }
        List<String> autoMods = new ArrayList<>();
        AutoPlan plan = AutoCombines.current();
        if (AutoCombines.isPublished()) {
            for (AutoPlan.Hub hub : plan.hubs()) {
                if (hub.kind() != AutoPlan.HubKind.SAME_MOD) {
                    autoMods.add(hub.modId());
                }
            }
        } else {
            autoMods.addAll(FamilyProfiles.get().profiles().keySet());
        }
        Config.setSameModDetection(false);
        Config.turnOffHubs(autoMods);
        ResourceLocation header = null;
        for (SectionCatalog.Entry entry : SectionCatalog.colorables()) {
            ResourceLocation id = entry.id();
            if (entry.group() == SectionCatalog.HostGroup.OTHER) {
                continue;
            }
            if (entry.parent()) {
                header = id;
                for (ResourceLocation hubId : HubHosts.unwind(id)) {
                    Config.removeExtraMainSection(hubId);
                    Config.clearRoutesTo(hubId);
                    if (Config.isBuiltinHub(hubId)) {
                        Config.addForceExclude(hubId);
                    }
                    Config.removeForceInclude(hubId);
                    AbsorbedTabs.IDS.remove(hubId);
                }
                continue;
            }
            if (NativeRegistry.isNativeSection(id)) {
                Config.clearRoute(id);
                Config.removeForceInclude(id);
                Config.removeForceExclude(id);
                continue;
            }
            if (!HubHosts.isGroupOwnId(header, id)) {
                Config.addForceExclude(id);
                Config.clearRoute(id);
                Config.removeForceInclude(id);
            }
            AbsorbedTabs.IDS.remove(id);
            LiveColors.remove(id);
        }
        Config.applyHubMoves(List.of());
    }

    static TabLayout withoutSections(TabLayout layout) {
        if (layout.isCustom() || layout.sectionCount() == 0) {
            return layout;
        }
        List<TabLayout.Entry> items = new ArrayList<>();
        Set<String> borrowed = Set.of();
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isSection()) {
                ResourceLocation source = entry.sourceId();
                borrowed = source == null || source.equals(layout.id())
                        ? Set.of() : new HashSet<>(ReTabbed.sourceItemsOf(source));
            } else if (entry.isItem() && !borrowed.contains(entry.item())) {
                items.add(entry);
            }
        }
        return layout.withEntries(items);
    }

    // Image preset
    private static final String FALLBACK_IMAGE_REF = "res:creativeretabbed:textures/banner/basic.png";

    private static void applyTopPoolImages() {
        Map<ResourceLocation, String> assignments = new HashMap<>();
        for (SectionCatalog.Entry entry : SectionCatalog.colorables()) {
            if (entry.group() == SectionCatalog.HostGroup.OTHER) {
                continue;
            }
            assignments.put(entry.id(), imageRefFor(entry.id()));
        }
        Config.setSectionBanners(assignments);
    }

    private static String imageRefFor(ResourceLocation id) {
        String curated = SectionArt.curatedRef(id);
        if (curated != null) {
            return curated;
        }
        String ownArt = SectionArt.modSuppliedRef(id);
        return ownArt != null ? ownArt : FALLBACK_IMAGE_REF;
    }

    // Live refresh
    public static void applyLive() {
        ReTabbed.reapplyAbsorption(ClientRegistries.displayParams());
        for (ResourceLocation foreign : ReTabbed.restoreUnmanagedForeign()) {
            ReTabbed.rebuildTab(ClientRegistries.displayParams(), foreign);
        }
        List<SectionCatalog.Entry> entries = SectionCatalog.colorables();
        Map<ResourceLocation, String> namesById = new HashMap<>();
        for (SectionCatalog.Entry entry : entries) {
            if (entry.parent()) {
                continue;
            }
            namesById.put(entry.id(), entry.name().getString());
            if (entry.group() == SectionCatalog.HostGroup.OTHER) {
                continue;
            }
            LiveColors.applyTitle(entry.id(), entry.name());

            ResourceLocation texture = SectionArt.textureFor(entry.id());
            if (texture != null) {
                LiveColors.applyTexture(entry.id(), texture);
            } else {
                LiveColors.apply(entry.id(), Config.bannerColorFor(entry.id()));
            }
            LiveColors.applyTextColor(entry.id(), Config.textColorFor(entry.id()));
        }

        ResourceLocation currentParent = null;
        List<ResourceLocation> group = new ArrayList<>();
        for (SectionCatalog.Entry entry : entries) {
            if (entry.parent()) {
                applyOrderedGroup(currentParent, group, namesById);
                currentParent = entry.id();
                group = new ArrayList<>();
            } else if (entry.group() != SectionCatalog.HostGroup.OTHER && !entry.tabOwned()) {
                group.add(entry.id());
            }
        }
        applyOrderedGroup(currentParent, group, namesById);

        ReTabbed.refreshTabLayout(ClientRegistries.displayParams());
    }

    private static void applyOrderedGroup(ResourceLocation parent, List<ResourceLocation> group,
            Map<ResourceLocation, String> namesById) {
        if (parent == null || group.isEmpty()) {
            return;
        }
        List<ResourceLocation> ordered = HubHosts.order(parent, group, id -> namesById.getOrDefault(id, id.toString()));
        LiveColors.applyOrder(parent, ordered);
    }

    // Gallery listing
    private static int pinnedRank(String name) {
        return "Images".equalsIgnoreCase(name) ? 0 : 1;
    }

    public static List<PresetRef> gallery() {
        List<PresetRef> bundled = new ArrayList<>();
        Map<ResourceLocation, Resource> found = Minecraft.getInstance().getResourceManager()
                .listResources("presets", p -> p.getPath().endsWith(".json"));
        for (ResourceLocation res : found.keySet()) {
            String ref = "res:" + res;
            PresetData data = load(ref);
            if (data != null) {
                bundled.add(new PresetRef(ref, data.name()));
            }
        }
        bundled.sort((a, b) -> {
            int aRank = pinnedRank(a.name());
            int bRank = pinnedRank(b.name());
            if (aRank != bRank) {
                return Integer.compare(aRank, bRank);
            }
            return a.name().compareToIgnoreCase(b.name());
        });

        List<PresetRef> user = new ArrayList<>();
        if (Files.isDirectory(PRESETS_DIR)) {
            try (var files = Files.list(PRESETS_DIR)) {
                files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                    String ref = "file:" + p.getFileName();
                    try (JsonReader json = new JsonReader(Files.newBufferedReader(p, StandardCharsets.UTF_8))) {
                        String name = readName(json);
                        user.add(new PresetRef(ref, name != null ? name
                                : p.getFileName().toString().replaceFirst("\\.json$", "")));
                    } catch (IOException | RuntimeException e) {
                        ReTabbed.LOGGER.warn("[CRT] failed to read preset name {}", p, e);
                    }
                });
            } catch (IOException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to list user presets", e);
            }
        }
        user.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));

        List<PresetRef> out = new ArrayList<>(bundled.size() + user.size());
        out.addAll(bundled);
        out.addAll(user);
        return out;
    }

    static String readName(JsonReader json) throws IOException {
        json.beginObject();
        while (json.hasNext()) {
            if ("name".equals(json.nextName()) && json.peek() == JsonToken.STRING) {
                return json.nextString();
            }
            json.skipValue();
        }
        return null;
    }

    // Loading
    static PresetData parse(Reader reader) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        for (int read = reader.read(buffer); read >= 0; read = reader.read(buffer)) {
            text.append(buffer, 0, read);
        }
        String json = text.toString();
        PresetData data = decode(json);
        if (data == null) {
            return null;
        }
        if (data.studio() == null) {
            String migrated = LegacyIds.remapText(json);
            if (!migrated.equals(json)) {
                data = decode(migrated);
            }
        } else if (data.barebones() || data.images()) {
            throw new IOException("A Tab Studio preset cannot use a built-in preset mode");
        }
        if (!data.barebones() && !data.images()) {
            requireCoreFields(json);
        }
        PresetImages.validateRefs(orEmpty(data.banners()));
        PresetImages.validateRefs(orEmpty(data.boxTextures()));
        PresetImages.validateRefs(orEmpty(data.extraBannerPool()));
        return data;
    }

    private static void requireCoreFields(String json) throws IOException {
        JsonObject fields = GSON.fromJson(json, JsonObject.class);
        List<String> missing = CORE_FIELDS.stream()
                .filter(field -> !fields.has(field) || fields.get(field).isJsonNull()).toList();
        if (!missing.isEmpty()) {
            throw new IOException("Incomplete preset, missing " + String.join(", ", missing));
        }
    }

    private static PresetData decode(String json) throws IOException {
        try {
            return GSON.fromJson(json, PresetData.class);
        } catch (RuntimeException e) {
            throw new IOException("Invalid preset data", e);
        }
    }

    public static PresetData load(String ref) {
        if (ref == null) {
            return null;
        }
        if (ref.startsWith("res:")) {
            ResourceLocation res = ResourceLocation.tryParse(ref.substring(4));
            if (res == null) {
                return null;
            }
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(res);
                    Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return parse(reader);
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to load bundled preset {}", ref, e);
                return null;
            }
        }
        if (ref.startsWith("file:")) {
            Path path = PRESETS_DIR.resolve(ref.substring(5));
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                return parse(reader);
            } catch (IOException | RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] failed to load user preset {}", ref, e);
                return null;
            }
        }
        return null;
    }

    // Saving and deleting
    public static String save(PresetData data) throws IOException {
        Files.createDirectories(PRESETS_DIR);
        String fileName = dedupedName(sanitizeStem(data.name()));
        writeFile(PRESETS_DIR.resolve(fileName), data);
        return "file:" + fileName;
    }

    public static void overwrite(String ref, PresetData data) throws IOException {
        if (ref == null || !ref.startsWith("file:")) {
            return;
        }
        writeFile(PRESETS_DIR.resolve(ref.substring(5)), data);
    }

    public static boolean rename(String ref, String newName) {
        if (ref == null || !ref.startsWith("file:")) {
            return false;
        }
        PresetData data = load(ref);
        if (data == null) {
            return false;
        }
        PresetData renamed = new PresetData(newName, data.bannerColor(), data.bannerGradient(), data.sectionColors(), data.banners(),
                data.animatedBanners(), data.tintedBox(), data.boxColor(), data.boxColors(), data.boxTextures(),
                data.textColor(), data.textGradient(), data.textColors(), data.twoTone(), data.textSecondaryColor(),
                data.textSecondaryGradient(), data.textSecondaryColors(),
                data.textOutlineColor(), data.textOutlineGradient(), data.textOutlineColors(),
                data.titleTextShadow(), data.titleTextShadowSections(),
                data.textShadowColor(), data.textShadowColors(),
                data.scrollCutoff(), data.scrollCutoffs(),
                data.twoToneSplit(), data.textSplits(),
                data.sectionOrder(), data.sectionNames(),
                data.forceInclude(), data.forceExclude(), data.routes(), data.extraMainSections(),
                data.highlightColors(), data.showAllBanners(), data.extraBannerPool(), data.images(),
                data.barebones(), data.textOutlineShapes(), data.textShadowOffsets(), data.hubMoves(), data.studio());
        try {
            overwrite(ref, renamed);
            return true;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to rename preset {}", ref, e);
            return false;
        }
    }

    // Developer writes
    public static final class DevWriteException extends Exception {
        public DevWriteException(String message) {
            super(message);
        }
    }

    public static void overwriteBuiltin(String ref, PresetData data) throws IOException, DevWriteException {
        if (ref == null || !ref.startsWith("res:")) {
            return;
        }
        ResourceLocation res = ResourceLocation.tryParse(ref.substring(4));
        if (res == null) {
            throw new DevWriteException("invalid built-in preset ref: " + ref);
        }
        Path devDir = resolveDevPresetsDir();
        if (devDir == null || !Files.isDirectory(devDir)) {
            throw new DevWriteException("not running from source (gradlew runClient)");
        }
        String path = res.getPath();
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        writeFile(devDir.resolve(fileName), data);
    }

    private static Path resolveDevPresetsDir() {
        Path cwd = Path.of("").toAbsolutePath();
        Path projectRoot = cwd.getParent();
        return projectRoot == null ? null
                : projectRoot.resolve("src/main/resources/assets/creativeretabbed/presets");
    }

    public static boolean delete(String ref) {
        if (ref == null || !ref.startsWith("file:")) {
            return false;
        }
        try {
            Files.deleteIfExists(PRESETS_DIR.resolve(ref.substring(5)));
            return true;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to delete preset {}", ref, e);
            return false;
        }
    }

    private static void writeFile(Path path, PresetData data) throws IOException {
        AtomicFiles.writeString(path, GSON.toJson(data));
    }

    // File dialogs and external files
    public static Optional<Path> chooseImportFile() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            String result = TinyFileDialogs.tinyfd_openFileDialog(
                    "Choose a preset JSON file to import", "", filters, "Preset JSON (*.json)", false);
            if (result == null || result.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(Path.of(result));
        } catch (Throwable t) {
            ReTabbed.LOGGER.warn("[CRT] native file dialog unavailable", t);
            return Optional.empty();
        }
    }

    public static Optional<Path> chooseExportFile(String suggestedName) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            String result = TinyFileDialogs.tinyfd_saveFileDialog(
                    "Export preset to...", suggestedName, filters, "Preset JSON (*.json)");
            if (result == null || result.isBlank()) {
                return Optional.empty();
            }
            String path = result.toLowerCase(Locale.ROOT).endsWith(".json") ? result : result + ".json";
            return Optional.of(Path.of(path));
        } catch (Throwable t) {
            ReTabbed.LOGGER.warn("[CRT] native file dialog unavailable", t);
            return Optional.empty();
        }
    }

    public static String suggestedFileName(String presetName) {
        return sanitizeStem(presetName) + ".json";
    }

    public static PresetData loadExternal(Path path) {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return parse(reader);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to load external preset {}", path, e);
            return null;
        } catch (RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] malformed external preset {}", path, e);
            return null;
        }
    }

    public static void exportToFile(Path destination, PresetData data) throws IOException {
        writeFile(destination, data);
    }

    // File names
    private static String sanitizeStem(String rawName) {
        String stem = rawName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return stem.isEmpty() ? "preset" : stem;
    }

    private static String dedupedName(String stem) {
        String name = stem + ".json";
        int suffix = 2;
        while (Files.exists(PRESETS_DIR.resolve(name))) {
            name = stem + "_" + suffix + ".json";
            suffix++;
        }
        return name;
    }
}
