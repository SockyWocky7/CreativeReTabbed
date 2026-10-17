package com.sockywocky.creativeretabbed;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;

import net.neoforged.fml.loading.FMLPaths;

public final class ConfigMigration {

    // Constants
    private static final String FILE_NAME = ReTabbed.MODID + "-common.toml";

    // Key moves
    private static final Map<String, String> MOVES = new LinkedHashMap<>();

    // Config keys and marker files
    private static final String SEEDED_KEY = "saved.nativeSeededSections";
    private static final String SEED_VERSION_KEY = "saved.nativeSeedVersion";
    private static final String NATIVE_SEED_STASH = "native_seed_migration.txt";
    private static final String EDITOR_LAYOUT_KEY = "menus.tabEditorLayout";
    private static final String CLASSIC_EDITOR_KEY = "menus.classicTabEditor";
    private static final String AUTO_NOTICE_MARKER = "auto_notice.done";
    private static final String PANEL_STYLE_KEY = "creative.indexPanelStyle";
    private static final String CLASSIC_SIDEBAR_KEY = "creative.classicSectionSidebar";
    private static final String TOOLS_LOOK_KEY = "creative.creativeToolsLook";

    // Old key to new key mappings
    static {
        move("classicOrganizerLayout", "menus");
        move("showCollapseToggle", "creative");
        move("stickySectionBanners", "creative");
        move("cacheItemIcons", "performance");
        move("editorHintSeen", "saved");
        move("bannerEditorPreviewTop", "menus");
        move("gradientCellSize", "menus");

        moveFrom("appearance", "defaultBannerColor", "appearance.banner");
        moveFrom("appearance", "defaultBannerGradient", "appearance.banner");
        moveFrom("appearance", "showAllBanners", "appearance.banner");
        moveFrom("appearance", "tintedTextBox", "appearance.box");
        moveFrom("appearance", "defaultBoxColor", "appearance.box");
        moveFrom("appearance", "defaultBoxDarken", "appearance.box");
        moveFrom("appearance", "defaultBoxOpacity", "appearance.box");
        moveFrom("appearance", "defaultTextColor", "appearance.text");
        moveFrom("appearance", "defaultTextGradient", "appearance.text");
        moveFrom("appearance", "twoToneText", "appearance.text");
        moveFrom("appearance", "defaultTextSecondaryColor", "appearance.text");
        moveFrom("appearance", "defaultTextSecondaryGradient", "appearance.text");
        moveFrom("appearance", "defaultTwoToneSplit", "appearance.text");
        moveFrom("appearance", "defaultScrollCutoff", "appearance.text");
        moveFrom("appearance", "titleTextShadow", "appearance.text");
        moveFrom("appearance", "defaultTextShadowColor", "appearance.text");
        moveFrom("appearance", "defaultTextOutlineColor", "appearance.text");
        moveFrom("appearance", "defaultTextOutlineGradient", "appearance.text");

        moveFrom("appearance", "fetchOnlineBanners", "online");
        moveFrom("appearance", "bannerManifestUrl", "online");
        moveFrom("appearance", "bannerPoolsManifestUrl", "online");
        moveFrom("appearance", "fetchOnlineBoxTextures", "online");
        moveFrom("appearance", "boxManifestUrl", "online");

        moveFrom("appearance", "sectionColors", "saved");
        moveFrom("appearance", "banners", "saved");
        moveFrom("appearance", "animatedBanners", "saved");
        moveFrom("appearance", "extraBannerPool", "saved");
        moveFrom("appearance", "boxColors", "saved");
        moveFrom("appearance", "boxTextures", "saved");
        moveFrom("appearance", "boxDarkens", "saved");
        moveFrom("appearance", "boxOpacities", "saved");
        moveFrom("appearance", "textColors", "saved");
        moveFrom("appearance", "textSecondaryColors", "saved");
        moveFrom("appearance", "textSplits", "saved");
        moveFrom("appearance", "scrollCutoffs", "saved");
        moveFrom("appearance", "titleTextShadowSections", "saved");
        moveFrom("appearance", "textOutlineColors", "saved");
        moveFrom("appearance", "textShadowColors", "saved");
        moveFrom("appearance", "highlightColors", "saved");

        moveFrom("organization", "sectionOrder", "saved");
        moveFrom("organization", "sectionNames", "saved");
        moveFrom("organization", "collapsedSections", "saved");

        moveFrom("interface", "indexPanelStyle", "creative");
        moveFrom("interface", "menuAccentHue", "menus");
        moveFrom("interface", "tabOrder", "saved");

        MOVES.put("animations.enabled", "animations.allAnimations");
        MOVES.put("slide.screenSwoosh", "animations.menuSlide");
    }

    // Construction
    private ConfigMigration() {}

    // Native seed stash
    public static Path nativeSeedStash() {
        return FMLPaths.CONFIGDIR.get().resolve(ReTabbed.MODID).resolve(NATIVE_SEED_STASH);
    }

    public static List<String> readNativeSeedStash() {
        Path stash = nativeSeedStash();
        if (!Files.isRegularFile(stash)) {
            return null;
        }
        try {
            List<String> out = new ArrayList<>();
            for (String line : Files.readAllLines(stash, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    out.add(line.trim());
                }
            }
            return out;
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not read {}", stash, e);
            return null;
        }
    }

    public static void clearNativeSeedStash() {
        try {
            Files.deleteIfExists(nativeSeedStash());
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not delete {}", nativeSeedStash(), e);
        }
    }

    private static boolean stashNativeSeeds(CommentedFileConfig config) throws IOException {
        if (!config.contains(SEEDED_KEY) && !config.contains(SEED_VERSION_KEY)) {
            return false;
        }
        Set<String> ids = new LinkedHashSet<>();
        List<String> previous = readNativeSeedStash();
        if (previous != null) {
            ids.addAll(previous);
        }
        if (config.getRaw(SEEDED_KEY) instanceof List<?> listed) {
            for (Object id : listed) {
                if (id != null && !id.toString().isBlank()) {
                    ids.add(id.toString().trim());
                }
            }
        }
        Path stash = nativeSeedStash();
        Files.createDirectories(stash.getParent());
        Files.write(stash, ids, StandardCharsets.UTF_8);
        config.remove(SEEDED_KEY);
        config.remove(SEED_VERSION_KEY);
        return true;
    }

    // Move registration helpers
    private static void move(String key, String newSection) {
        MOVES.put(key, newSection + "." + key);
    }

    private static void moveFrom(String oldSection, String key, String newSection) {
        MOVES.put(oldSection + "." + key, newSection + "." + key);
    }

    // Fresh install notice
    private static Path autoNoticeMarker() {
        return FMLPaths.CONFIGDIR.get().resolve(ReTabbed.MODID).resolve(AUTO_NOTICE_MARKER);
    }

    public static boolean consumeFreshInstallNotice() {
        Path marker = autoNoticeMarker();
        if (!Files.exists(marker)) {
            return false;
        }
        try {
            Files.deleteIfExists(marker);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not delete {}", marker, e);
        }
        return true;
    }

    // Value renames
    private static boolean renameEditorLayout(CommentedFileConfig config) {
        Object stored = config.getRaw(EDITOR_LAYOUT_KEY);
        String value = stored == null ? null : stored.toString();
        if (value == null) {
            return false;
        }
        switch (value) {
            case "ONE_BAR" -> config.set(EDITOR_LAYOUT_KEY, "TOP_BAR");
            case "TOOL_RAIL" -> config.set(EDITOR_LAYOUT_KEY, "SIDE_BAR");
            case "CLASSIC" -> {
                config.set(EDITOR_LAYOUT_KEY, "TOP_BAR");
                config.set(CLASSIC_EDITOR_KEY, true);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean renameCreativeLooks(CommentedFileConfig config) {
        boolean changed = false;
        Object classic = config.getRaw(CLASSIC_SIDEBAR_KEY);
        if (classic != null) {
            String wanted = Boolean.parseBoolean(classic.toString()) ? "CLASSIC" : "INTEGRATED";
            Object style = config.getRaw(PANEL_STYLE_KEY);
            if (style == null || !wanted.equals(style.toString())) {
                config.set(PANEL_STYLE_KEY, wanted);
                changed = true;
            }
        }
        Object look = config.getRaw(TOOLS_LOOK_KEY);
        if (look != null && (look.toString().equals("ADAPTIVE") || look.toString().equals("CLASSIC"))) {
            config.set(TOOLS_LOOK_KEY, "NORMAL");
            changed = true;
        }
        return changed;
    }

    // Running the migration
    public static void run() {
        // Mark a fresh install
        Path file = FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
        if (!Files.isRegularFile(file)) {
            try {
                Path notice = autoNoticeMarker();
                Files.createDirectories(notice.getParent());
                Files.writeString(notice, "1", StandardCharsets.UTF_8);
            } catch (IOException e) {
                ReTabbed.LOGGER.warn("[CRT] could not write the fresh-install markers", e);
            }
            return;
        }
        try (CommentedFileConfig config = CommentedFileConfig.builder(file).sync().build()) {
            config.load();
            int moved = 0;
            for (Map.Entry<String, String> entry : MOVES.entrySet()) {
                if (!config.contains(entry.getKey()) || config.contains(entry.getValue())) {
                    continue;
                }
                config.set(entry.getValue(), config.getRaw(entry.getKey()));
                config.remove(entry.getKey());
                moved++;
            }
            boolean stashed = stashNativeSeeds(config);
            boolean renamed = renameEditorLayout(config);
            boolean looks = renameCreativeLooks(config);
            if (moved > 0 || stashed || renamed || looks) {
                config.save();
            }
            if (moved > 0) {
                ReTabbed.LOGGER.info("[CRT] moved {} setting(s) into the reorganized config layout",
                        moved);
            }
        } catch (Throwable t) {
            ReTabbed.LOGGER.warn("[CRT] could not migrate {} to the new layout; settings that moved "
                    + "section will fall back to their defaults", FILE_NAME, t);
        }
    }
}
