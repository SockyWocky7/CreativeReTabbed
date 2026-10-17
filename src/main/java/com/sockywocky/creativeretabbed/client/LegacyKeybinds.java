package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import com.sockywocky.creativeretabbed.LegacyIds;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class LegacyKeybinds {

    // Constants
    private static final String OLD_PREFIX = "key." + LegacyIds.OLD_NAMESPACE + ".";
    private static final String NEW_PREFIX = "key." + ReTabbed.MODID + ".";

    // State
    private static Map<String, String> captured;

    // Construction
    private LegacyKeybinds() {}

    // Capture
    public static void capture() {
        try {
            captured = read(FMLPaths.GAMEDIR.get().resolve("options.txt"));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.debug("[CRT] could not read options.txt early", e);
        }
    }

    // Reading the old file
    private static Map<String, String> read(Path file) throws IOException {
        Map<String, String> saved = new HashMap<>();
        if (!Files.isRegularFile(file)) {
            return saved;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.startsWith("key_" + OLD_PREFIX)) {
                saved.put(line.substring(0, colon), line.substring(colon + 1));
            }
        }
        return saved;
    }

    // Migration
    public static void migrate(Minecraft mc, List<KeyMapping> mappings) {
        try {
            Map<String, String> saved = captured != null
                    ? captured
                    : read(mc.gameDirectory.toPath().resolve("options.txt"));
            captured = null;
            if (saved.isEmpty()) {
                return;
            }
            int applied = 0;
            for (KeyMapping mapping : mappings) {
                if (apply(mapping, saved)) {
                    applied++;
                }
            }
            if (applied == 0) {
                return;
            }
            KeyMapping.resetMapping();
            mc.options.save();
            ReTabbed.LOGGER.info("[CRT] carried {} key binding(s) over from the old {} settings", applied,
                    LegacyIds.OLD_NAMESPACE);
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] could not carry the old key bindings over", e);
        }
    }

    // Helpers
    private static boolean apply(KeyMapping mapping, Map<String, String> saved) {
        String name = mapping.getName();
        if (!name.startsWith(NEW_PREFIX)) {
            return false;
        }
        String oldValue = saved.get("key_" + OLD_PREFIX + name.substring(NEW_PREFIX.length()));
        if (oldValue == null || !mapping.isDefault()) {
            return false;
        }
        try {
            String[] parts = oldValue.trim().split(":");
            InputConstants.Key key = InputConstants.getKey(parts[0]);
            KeyModifier modifier = parts.length > 1 ? KeyModifier.valueFromString(parts[1]) : KeyModifier.NONE;
            if (key.equals(mapping.getKey()) && modifier == mapping.getKeyModifier()) {
                return false;
            }
            mapping.setKeyModifierAndCode(modifier, key);
            ReTabbed.LOGGER.debug("[CRT] key binding {} takes the old setting {}", name, oldValue);
            return true;
        } catch (RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] could not read the old key binding for {}: {}", name, oldValue, e);
            return false;
        }
    }
}
