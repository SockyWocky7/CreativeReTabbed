package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.Gson;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PresetsTest {
    private static final JsonObject CORE_FIELDS = JsonParser.parseString("""
            {"bannerColor":0,"sectionColors":[],"banners":[],"tintedBox":false,"boxColor":0,"boxColors":[],
             "textColor":0,"textColors":[],"twoTone":false,"textSecondaryColor":0,"textSecondaryColors":[],
             "sectionOrder":[],"sectionNames":[]}
            """).getAsJsonObject();

    @TempDir
    static Path gameDir;

    @BeforeAll
    static void configureGameDirectory() {
        FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void legacyAndBuiltInPresetsStillLoad() throws IOException {
        for (String name : List.of("default", "default_gradient", "colored", "colored_gradient", "images", "barebones")) {
            try (var stream = getClass().getResourceAsStream("/assets/creativeretabbed/presets/" + name + ".json");
                 var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var preset = Presets.parse(reader);
                assertNull(preset.studio(), name);
                assertEquals(name.equals("images"), preset.images(), name);
                assertEquals(name.equals("barebones"), preset.barebones(), name);
            }
        }

        var preset = Presets.parse(new StringReader(complete("""
                {"name":"Old preset","banners":["createaddonorganizer:custom_0 = file:banner.png"]}
                """)));
        assertNull(preset.studio());
        assertEquals(List.of("creativeretabbed:custom_0 = file:banner.png"), preset.banners());
    }

    @Test
    void incompletePresetsAreRejected() throws IOException {
        String whole = complete("{\"name\":\"Whole\"}");
        assertEquals("Whole", Presets.parse(new StringReader(whole)).name());

        assertThrows(IOException.class, () -> Presets.parse(new StringReader("{\"name\":\"Only a name\"}")));
        for (String field : CORE_FIELDS.keySet()) {
            JsonObject json = JsonParser.parseString(whole).getAsJsonObject();
            json.remove(field);
            assertThrows(IOException.class, () -> Presets.parse(new StringReader(json.toString())), field);
            json.add(field, JsonNull.INSTANCE);
            assertThrows(IOException.class, () -> Presets.parse(new StringReader(json.toString())), field);
        }
    }

    @Test
    void studioDataSurvivesExportImportAndRename() throws IOException {
        var preset = Presets.parse(new StringReader(complete("""
                {
                  "name": "Studio preset",
                  "banners": ["creativeretabbed:custom_9/s0 = file:wall.png"],
                  "boxTextures": ["creativeretabbed:custom_9/s0 = file:cloth.png"],
                  "animatedBanners": ["creativeretabbed:custom_banner/wall = 4"],
                  "textOutlineColors": ["creativeretabbed:custom_9/s0 = #FF000000"],
                  "studio": {
                    "version": 1,
                    "layouts": [
                      {"tab":"creativeretabbed:custom_9","name":"createaddonorganizer","icon":"minecraft:oak_log",
                       "nextSectionId":1,"entries":[{"section":0,"title":"Wood"},{"item":"minecraft:oak_planks"}],
                       "removed":[],"seeded":true},
                      {"tab":"minecraft:building_blocks","name":"Building","icon":"minecraft:stone",
                       "nextSectionId":0,"entries":[{"item":"minecraft:stone"}],"removed":["minecraft:dirt"],
                       "seeded":true}
                    ],
                    "tabOrder":["minecraft:building_blocks","creativeretabbed:gap","creativeretabbed:custom_9"],
                    "collapsedSections":["creativeretabbed:custom_9/s0"],
                    "boxDarken":0.30,"boxOpacity":0.70,
                    "boxDarkens":["creativeretabbed:custom_9/s0 = 0.5"],
                    "boxOpacities":["creativeretabbed:custom_9/s0 = 0.25"],
                    "textBoxSections":["creativeretabbed:custom_9/s0 = true"],
                    "alwaysAnimatedBanners":["creativeretabbed:custom_banner/wall = true"],
                    "sameModDetection":false,"classicCreateOnlyCombines":true,
                    "hubsOff":["create"],"hubsOn":[],"hubPicks":[],
                    "bannerImages":{"wall.png":"aW1hZ2U="},
                    "boxImages":{"cloth.png":"dGV4dHVyZQ=="}
                  }
                }
                """)));
        var studio = preset.studio();
        assertEquals(10, studio.requiredSlots());
        assertEquals("createaddonorganizer", studio.layouts().getFirst().name());
        assertEquals("minecraft:oak_log", studio.layouts().getFirst().icon());
        assertEquals(List.of("minecraft:dirt"), studio.layouts().getLast().removed());
        assertEquals("creativeretabbed:gap", studio.tabOrder().get(1));
        assertTrue(studio.classicCreateOnlyCombines());
        assertFalse(studio.sameModDetection());

        Path export = gameDir.resolve("export.json");
        Presets.exportToFile(export, preset);
        assertEquals(preset, Presets.loadExternal(export));
        String serialized = new Gson().toJson(preset);
        String duplicate = serialized
                .replace("{\"item\":\"minecraft:oak_planks\"}", "{\"section\":0,\"title\":\"Second\"}");
        assertNotEquals(serialized, duplicate);
        assertThrows(IOException.class, () -> Presets.parse(new StringReader(duplicate)));
        assertThrows(IOException.class, () -> Presets.parse(new StringReader(
                serialized.replace("\"nextSectionId\":1", "\"nextSectionId\":0"))));

        String ref = Presets.save(Presets.loadExternal(export));
        Presets.rename(ref, "Renamed");
        var renamed = Presets.load(ref);
        assertEquals("Renamed", renamed.name());
        assertEquals(studio, renamed.studio());
        assertEquals(preset.banners(), renamed.banners());
        assertEquals(preset.boxTextures(), renamed.boxTextures());
    }

    @Test
    void layoutReplacementWritesTheSnapshotAndClearsOldTabs() throws IOException {
        TabLayoutStore.load();
        var first = TabLayout.empty(TabLayout.idForSlot(0), "First", "minecraft:stone");
        var second = TabLayout.empty(TabLayout.idForSlot(9), "Second", "minecraft:oak_log");
        TabLayoutStore.replaceAll(List.of(first));
        TabLayoutStore.replaceAll(List.of(second));
        assertNull(TabLayoutStore.byId(first.id()));
        assertEquals(List.of(second), TabLayoutStore.customTabs());

        Path file = gameDir.resolve("config/creativeretabbed/tab_layouts.json");
        var saved = new Gson().fromJson(Files.readString(file), SavedLayouts.class);
        assertEquals(List.of(second), saved.tabs());

        Path blockedWrite = Files.createDirectory(file.resolveSibling("tab_layouts.json.tmp"));
        try {
            assertThrows(IOException.class, () -> TabLayoutStore.replaceAll(List.of(first)));
            assertEquals(List.of(second), TabLayoutStore.all());
            assertEquals(saved, new Gson().fromJson(Files.readString(file), SavedLayouts.class));
        } finally {
            Files.delete(blockedWrite);
        }
        TabLayoutStore.replaceAll(List.of());
        assertTrue(TabLayoutStore.all().isEmpty());
    }

    private static String complete(String json) {
        JsonObject out = CORE_FIELDS.deepCopy();
        JsonParser.parseString(json).getAsJsonObject().asMap().forEach(out::add);
        return out.toString();
    }

    static ConfigTracker loadConfig() {
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(),
                new Class<?>[]{IModInfo.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getModId")) {
                        return "creativeretabbed";
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        ModContainer container = new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
        ConfigTracker tracker = new ConfigTracker();
        tracker.registerConfig(ModConfig.Type.SERVER, Config.spec(), container);
        tracker.loadDefaultServerConfigs();
        return tracker;
    }

    @Test
    void deletingSharedUploadsClearsOnlyMatchingReferences() throws IOException {
        ConfigTracker tracker = loadConfig();
        try {
            String ref = "file:shared.png";
            String keep = "test:other = file:shared.png.bak.png";
            var entries = List.of("test:first = " + ref, "test:second=" + ref, keep);
            Config.BANNERS.set(entries);
            Config.EXTRA_BANNER_POOL.set(entries);
            Config.BOX_TEXTURES.set(entries);
            var texture = ResourceLocation.parse("creativeretabbed:custom_banner/shared");
            Config.setAnimatedBanner(texture, 4);
            Config.setBannerAlwaysAnimates(texture, true);
            Path banner = Files.createDirectories(BannerTextures.BANNERS_DIR).resolve("shared.png");
            Path box = Files.createDirectories(BoxTextures.BOX_DIR).resolve("shared.png");
            Files.createFile(banner);
            Files.createFile(box);

            EditorImageImports.deleteSavedImages(Set.of(ref), Set.of());
            assertFalse(Files.exists(banner));
            assertTrue(Files.exists(box));
            assertEquals(List.of("test:first = none", "test:second = none", keep), Config.BANNERS.get());
            assertEquals(List.of(keep), Config.EXTRA_BANNER_POOL.get());
            assertEquals(entries, Config.BOX_TEXTURES.get());
            assertNull(Config.animatedFrameTicks(texture));
            assertFalse(Config.bannerAlwaysAnimates(texture));

            EditorImageImports.deleteSavedImages(Set.of(), Set.of(ref));
            assertFalse(Files.exists(box));
            assertEquals(List.of(keep), Config.BOX_TEXTURES.get());
        } finally {
            tracker.unloadConfigs(ModConfig.Type.SERVER);
        }
    }

    @Test
    void applyingExportRestoresCapturedStudioSettingsAndLayouts() throws IOException {
        ConfigTracker tracker = loadConfig();
        TabLayoutStore.load();
        try {
            var tab = TabLayout.empty(TabLayout.idForSlot(9), "Wood", "minecraft:oak_log")
                    .withSectionAdded("Planks").withEntryInserted(TabLayout.Entry.item("minecraft:oak_planks"), 1);
            TabLayoutStore.replaceAll(List.of(tab));
            String section = tab.sectionId(0).toString();
            Config.TAB_ORDER.set(List.of("minecraft:building_blocks", "creativeretabbed:gap", tab.tab()));
            Config.BOX_OPACITIES.set(List.of(section + " = 0.25"));
            Config.TEXT_BOX_SECTIONS.set(List.of(section + " = true"));
            Config.TEXT_COLORS.set(List.of(section + " = #FF007755"));
            Config.BANNERS.set(List.of(section + " = file:planks sample.png"));
            var texture = ResourceLocation.parse("creativeretabbed:custom_banner/planks_sample");
            Config.setAnimatedBanner(texture, 0);
            Config.setBannerAlwaysAnimates(texture, true);
            Config.COLLAPSED_SECTIONS.set(List.of(section));
            Config.HUBS_OFF.set(List.of("create"));
            Path image = Files.createDirectories(BannerTextures.BANNERS_DIR).resolve("planks sample.png");
            try (var stream = getClass().getResourceAsStream("/assets/creativeretabbed/textures/banner/basic.png")) {
                Files.copy(stream, image);
            }

            var captured = Presets.captureCurrent("Woodworking");
            Path file = gameDir.resolve("captured.json");
            Presets.exportToFile(file, captured);
            TabLayoutStore.replaceAll(List.of(TabLayout.empty(TabLayout.idForSlot(0), "Other", null)));
            Config.TAB_ORDER.set(List.of());
            Config.BOX_OPACITIES.set(List.of());
            Config.TEXT_BOX_SECTIONS.set(List.of());
            Config.TEXT_COLORS.set(List.of());
            Config.BANNERS.set(List.of());
            Config.COLLAPSED_SECTIONS.set(List.of());
            Config.HUBS_OFF.set(List.of());
            Files.delete(image);

            Path tmp = Files.createDirectory(image.getParent().getParent().resolve("tab_layouts.json.tmp"));
            try {
                assertThrows(IOException.class, () -> Presets.apply(Presets.loadExternal(file)));
                assertFalse(Files.exists(image));
            } finally {
                Files.delete(tmp);
            }
            Config.clearAnimatedBanner(texture);
            Presets.apply(Presets.loadExternal(file));
            assertTrue(Files.isRegularFile(image));
            assertEquals(0, Config.animatedFrameTicks(texture));
            assertEquals(0, BannerAnimation.currentFrame(texture, new BannerAnimation.AnimInfo(3, 1, false), true));
            assertEquals(captured, Presets.captureCurrent("Woodworking"));
            Presets.apply(Presets.parse(new StringReader(complete("""
                    {"name":"Legacy style","sectionColors":["minecraft:building_blocks = #FF606060"]}
                    """))));
            assertEquals(List.of(tab), TabLayoutStore.all());
            assertEquals(captured.studio().tabOrder(), Config.TAB_ORDER.get());
            assertEquals(List.of("minecraft:building_blocks = #FF606060"), Config.SECTION_COLORS.get());
            Config.setBannerAlwaysAnimates(texture, true);
            Config.SAME_MOD_DETECTION.set(false);
            Config.CLASSIC_CREATE_ONLY_COMBINES.set(true);
            Config.resetAllToDefault();
            assertEquals(Config.TAB_ORDER.getDefault(), Config.TAB_ORDER.get());
            assertFalse(Config.bannerAlwaysAnimates(texture));
            assertFalse(Config.SAME_MOD_DETECTION.get());
            assertTrue(Config.CLASSIC_CREATE_ONLY_COMBINES.get());
        } finally {
            TabLayoutStore.replaceAll(List.of());
            tracker.unloadConfigs(ModConfig.Type.SERVER);
        }
    }

    @Test
    void resetCanBeUndoneAndRedoneWithoutLosingLaterEdits() throws IOException {
        ConfigTracker tracker = loadConfig();
        TabLayoutStore.load();
        try {
            var tab = TabLayout.empty(TabLayout.idForSlot(3), "Wood", "minecraft:oak_log").withSectionAdded("Planks");
            var other = TabLayout.empty(ResourceLocation.parse("minecraft:building_blocks"), "Building", null);
            var colors = List.of("test:first = #FF606060");
            TabLayoutStore.replaceAll(List.of(tab));
            Config.SECTION_COLORS.set(colors);
            Config.SECTION_NAMES.set(List.of("test:first = One"));
            Config.TAB_ORDER.set(List.of("minecraft:building_blocks"));
            SetupHistory.begin();
            assertFalse(SetupHistory.canUndo());

            Config.SECTION_NAMES.set(List.of("test:first = Two"));
            SetupHistory.record();
            TabLayoutStore.replaceAll(List.of());
            Config.resetAllToDefault();
            SetupHistory.record();
            SetupHistory.record();

            TabLayoutStore.put(other);
            Config.MENU_ACCENT_HUE.set(90);
            SetupHistory.begin();

            assertTrue(SetupHistory.undo(changed -> assertEquals(Set.of(tab.id()), changed)));
            assertEquals(Set.of(tab, other), Set.copyOf(TabLayoutStore.all()));
            assertEquals(colors, Config.SECTION_COLORS.get());
            assertEquals(List.of("test:first = Two"), Config.SECTION_NAMES.get());
            assertEquals(List.of("minecraft:building_blocks"), Config.TAB_ORDER.get());
            assertEquals(90, Config.MENU_ACCENT_HUE.get());

            assertTrue(SetupHistory.undo(changed -> {}));
            assertEquals(List.of("test:first = One"), Config.SECTION_NAMES.get());
            assertFalse(SetupHistory.undo(changed -> {}));

            assertTrue(SetupHistory.redo(changed -> {}));
            assertTrue(SetupHistory.redo(changed -> {}));
            assertEquals(List.of(other), TabLayoutStore.all());
            assertEquals(List.of(), Config.SECTION_COLORS.get());
            assertFalse(SetupHistory.canRedo());

            assertTrue(SetupHistory.undo(changed -> {}));
            Config.SECTION_NAMES.set(List.of("test:first = Three"));
            SetupHistory.record();
            assertFalse(SetupHistory.canRedo());
        } finally {
            TabLayoutStore.replaceAll(List.of());
            tracker.unloadConfigs(ModConfig.Type.SERVER);
        }
    }

    @Test
    void missingPresetImageIsRejected(@TempDir Path folder) {
        List<String> entries = List.of(
                "minecraft:building_blocks = file:missing.png"
        );

        assertThrows(IOException.class, () -> {
            PresetImages.capture(folder, entries);
        });
    }

    @Test
    void imageCollisionsPreserveExistingFilesAndRemapTiming(@TempDir Path folder) throws IOException {
        byte[] imported;
        try (var image = getClass().getResourceAsStream("/assets/creativeretabbed/textures/banner/basic.png")) {
            imported = image.readAllBytes();
        }
        Path existing = Files.writeString(folder.resolve("wall.png"), "existing banner");
        var images = PresetImages.decode(folder, Map.of("wall.png", Base64.getEncoder().encodeToString(imported)));
        var renamed = PresetImages.restore(folder, images);
        String alternative = renamed.get("wall.png");
        assertNotEquals("wall.png", alternative);
        assertEquals("existing banner", Files.readString(existing));
        assertArrayEquals(imported, Files.readAllBytes(folder.resolve(alternative)));
        assertEquals(renamed, PresetImages.restore(folder, images));

        assertEquals(List.of("minecraft:building_blocks = file:" + alternative),
                PresetImages.remapRefs(List.of("minecraft:building_blocks = file:wall.png"), renamed));
        assertEquals(List.of("creativeretabbed:custom_banner/" + alternative.replace(".png", "") + " = 4"),
                PresetImages.remapAnimation(List.of("creativeretabbed:custom_banner/wall = 4"), renamed));
        assertEquals(Map.of(alternative, Base64.getEncoder().encodeToString(imported)),
                PresetImages.capture(folder, List.of("minecraft:building_blocks = file:" + alternative)));
    }

    @Test
    void invalidSnapshotAndUnsupportedVersionsAreRejected() {
        assertThrows(IOException.class,
                () -> Presets.parse(new StringReader(complete("""
                        {"name":"Broken","studio":{"version":1,"layouts":[]}}
                        """))));
        assertThrows(IOException.class,
                () -> Presets.parse(new StringReader(complete("""
                        {"name":"Future","studio":{"version":2}}
                        """))));
    }

    @Test
    void flushRetriesAndUnregisteredSlotsDoNotConsumeSpace() throws IOException {
        TabLayoutStore.load();
        int slots = TabLayoutStore.registeredSlotCount();
        var high = TabLayout.empty(TabLayout.idForSlot(slots + 1), "High", null);
        TabLayoutStore.replaceAll(List.of(high));
        assertEquals(slots, TabLayoutStore.freeSlotCount());
        Path file = gameDir.resolve("config/creativeretabbed/tab_layouts.json");
        var pending = high.withName("Pending");
        TabLayoutStore.putQuiet(pending);
        Path block = Files.createDirectory(file.resolveSibling("tab_layouts.json.tmp"));
        try {
            assertFalse(TabLayoutStore.flush());
            assertTrue(TabLayoutStore.consumeSaveFailure());
            assertFalse(TabLayoutStore.consumeSaveFailure());
            assertEquals(List.of(high), new Gson().fromJson(Files.readString(file), SavedLayouts.class).tabs());
        } finally {
            Files.delete(block);
        }
        assertTrue(TabLayoutStore.flush());
        assertEquals(List.of(pending), new Gson().fromJson(Files.readString(file), SavedLayouts.class).tabs());
        TabLayoutStore.replaceAll(List.of());
    }

    @Test
    void barebonesKeepsTabEditsAndCustomLayouts() {
        var items = List.of(TabLayout.Entry.section(0, "Wood"), TabLayout.Entry.item("minecraft:oak_planks"));
        var edited = new TabLayout("minecraft:building_blocks", "Building", "minecraft:stone", 1,
                items, List.of("minecraft:dirt"), true);
        assertEquals(edited.withEntries(List.of(items.getLast())), Presets.withoutSections(edited));
        var custom = TabLayout.empty(TabLayout.idForSlot(1), "Custom", null).withSectionAdded("First");
        assertEquals(custom, Presets.withoutSections(custom));
    }

    @Test
    void normalizedImageCollisionsAndAbortedImportsProtectExistingFiles(@TempDir Path folder) throws IOException {
        Path old = Files.writeString(folder.resolve("wall_one.png"), "existing");
        Path added;
        try (var files = new PresetImages.Restoration()) {
            var renamed = files.restore(folder, Map.of("wall one.png", new byte[] {1, 2}));
            added = folder.resolve(renamed.get("wall one.png"));
            assertTrue(Files.exists(added));
            assertNotEquals(BannerTextures.sanitizeStem("wall_one.png"),
                    BannerTextures.sanitizeStem(added.getFileName().toString()));
        }
        assertFalse(Files.exists(added));
        assertEquals("existing", Files.readString(old));
    }

    @Test
    void galleryReadsTopLevelNameAndSkipsImageData() throws IOException {
        try (var reader = new JsonReader(new StringReader("""
                {"studio":{"name":"wrong","bannerImages":{"test.png":"data"}},"name":"correct"}
                """))) {
            assertEquals("correct", Presets.readName(reader));
        }
    }

    @Test
    void partialDownloadKeepsSuccessfulVersionsAndRetriesFailures() {
        var old = new RemoteBanners.RemoteBannerFile("a.png", 1, null, null, 2);
        var fresh = new RemoteBanners.RemoteBannerFile("a.png", 2, null, null, 4);
        var success = new RemoteBanners.RemoteBannerFile("b.png", 3, null, null, 4);
        var previous = new RemoteBanners.RemoteContributor("A", null, List.of(old));
        var incoming = new RemoteBanners.RemoteContributor("A", null, List.of(fresh, success));
        var partial = RemoteBanners.checkpoint(List.of(previous), List.of(incoming), Set.of("a.png"));
        assertEquals(List.of(old, success), partial.getFirst().banners());
        assertEquals(List.of(success), RemoteBanners.checkpoint(null, List.of(incoming),
                Set.of("a.png")).getFirst().banners());
    }

    @Test
    void clearWaitsForWorkerWithoutBlockingCaller() throws InterruptedException {
        var gate = new CountDownLatch(1);
        var cleared = new AtomicBoolean();
        RemoteFetch.startDaemon("test-sync", () -> {
            try {
                gate.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, new AtomicBoolean());
        RemoteFetch.clearWhenIdle(() -> cleared.set(true));
        assertFalse(cleared.get());
        gate.countDown();
        for (int i = 0; i < 200 && !cleared.get(); i++) {
            Thread.sleep(5);
            RemoteFetch.runPendingClear();
        }
        assertTrue(cleared.get());
    }

    private record SavedLayouts(List<TabLayout> tabs) {}
}
