package com.sockywocky.creativeretabbed;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.client.ColorSpec;

public final class BuiltinLooks {
    // Constants
    private static final String RESOURCE = "/assets/" + ReTabbed.MODID + "/default_looks.json";
    private static final Type MAP_TYPE = new TypeToken<Map<String, Entry>>() {}.getType();

    private record Entry(String textColor, String textSecondaryColor, String textOutlineColor,
            Boolean textShadow, String boxColor) {}

    // State
    private static Map<ResourceLocation, Entry> looks;

    private BuiltinLooks() {}

    // Public lookups
    public static ColorSpec textColor(ResourceLocation id) {
        Entry entry = entry(id);
        return entry == null || entry.textColor() == null ? null : Config.parseColorSpecEntry(entry.textColor(), false);
    }

    public static ColorSpec textSecondaryColor(ResourceLocation id) {
        Entry entry = entry(id);
        return entry == null || entry.textSecondaryColor() == null ? null
                : Config.parseColorSpecEntry(entry.textSecondaryColor(), false);
    }

    public static ColorSpec textOutlineColor(ResourceLocation id) {
        Entry entry = entry(id);
        return entry == null || entry.textOutlineColor() == null ? null
                : Config.parseColorSpecEntry(entry.textOutlineColor(), false);
    }

    public static Boolean textShadow(ResourceLocation id) {
        Entry entry = entry(id);
        return entry == null ? null : entry.textShadow();
    }

    public static Integer boxColor(ResourceLocation id) {
        Entry entry = entry(id);
        ColorSpec spec = entry == null || entry.boxColor() == null ? null
                : Config.parseColorSpecEntry(entry.boxColor(), false);
        return spec == null ? null : spec.color1();
    }

    // Loading from resources
    private static Entry entry(ResourceLocation id) {
        Map<ResourceLocation, Entry> map = looks;
        if (map == null) {
            map = load();
            looks = map;
        }
        return id == null ? null : map.get(id);
    }

    private static Map<ResourceLocation, Entry> load() {
        Map<ResourceLocation, Entry> out = new HashMap<>();
        try (InputStream in = BuiltinLooks.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return out;
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                Map<String, Entry> raw = new Gson().fromJson(reader, MAP_TYPE);
                if (raw != null) {
                    raw.forEach((key, value) -> {
                        ResourceLocation id = ResourceLocation.tryParse(key);
                        if (id != null && value != null) {
                            out.put(id, value);
                        }
                    });
                }
            }
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] failed to read {}", RESOURCE, e);
        }
        return out;
    }
}
