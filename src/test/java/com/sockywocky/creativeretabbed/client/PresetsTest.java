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

import com.google.gson.Gson;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;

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

        var preset = Presets.parse(new StringReader("""
                {"name":"Old preset","banners":["createaddonorganizer:custom_0 = file:banner.png"]}
                """));
        assertNull(preset.studio());
        assertEquals(List.of("creativeretabbed:custom_0 = file:banner.png"), preset.banners());
    }

    @Test
    void studioDataSurvivesExportImportAndRename() throws IOException {
        var preset = Presets.parse(new StringReader("""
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
                """));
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

    @Test
    void applyingExportRestoresCapturedStudioSettingsAndLayouts() throws IOException {
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(),
                new Class<?>[] {IModInfo.class}, (proxy, method, args) -> {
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

            Presets.apply(Presets.loadExternal(file));
            assertTrue(Files.isRegularFile(image));
            assertEquals(captured, Presets.captureCurrent("Woodworking"));
            Presets.apply(Presets.parse(new StringReader("""
                    {"name":"Legacy style","sectionColors":["minecraft:building_blocks = #FF606060"]}
                    """)));
            assertEquals(List.of(tab), TabLayoutStore.all());
            assertEquals(captured.studio().tabOrder(), Config.TAB_ORDER.get());
            assertEquals(List.of("minecraft:building_blocks = #FF606060"), Config.SECTION_COLORS.get());
        } finally {
            TabLayoutStore.replaceAll(List.of());
            tracker.unloadConfigs(ModConfig.Type.SERVER);
        }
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
                () -> Presets.parse(new StringReader("""
                        {"name":"Broken","studio":{"version":1,"layouts":[]}}
                        """)));
        assertThrows(IOException.class,
                () -> Presets.parse(new StringReader("""
                        {"name":"Future","studio":{"version":2}}
                        """)));
    }

    private record SavedLayouts(List<TabLayout> tabs) {}
}
