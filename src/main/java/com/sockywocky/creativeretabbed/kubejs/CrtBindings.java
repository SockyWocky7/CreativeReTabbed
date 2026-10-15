package com.sockywocky.creativeretabbed.kubejs;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.LegacyIds;
import com.sockywocky.creativeretabbed.PackDefaults;

import net.minecraft.resources.ResourceLocation;

public final class CrtBindings {
    // Constants
    private static final Logger LOGGER = LogUtils.getLogger();

    // Construction
    private CrtBindings() {}

    // Tab routing calls
    public static void fold(String tabId, String hubId) {
        ResourceLocation tab = id(tabId, "fold", "tab");
        ResourceLocation hub = id(hubId, "fold", "hub");
        if (tab == null || hub == null) {
            return;
        }
        if (tab.equals(hub)) {
            error("fold", "a tab cannot be folded into itself: " + tab);
            return;
        }
        PackDefaults.route(tab, hub);
        LOGGER.debug("[CRT] pack script folds {} into {}", tab, hub);
    }

    public static void include(String tabId) {
        ResourceLocation tab = id(tabId, "include", "tab");
        if (tab == null) {
            return;
        }
        PackDefaults.include(tab);
        LOGGER.debug("[CRT] pack script asks for {} by name", tab);
    }

    public static void exclude(String tabId) {
        ResourceLocation tab = id(tabId, "exclude", "tab");
        if (tab == null) {
            return;
        }
        PackDefaults.exclude(tab);
        LOGGER.debug("[CRT] pack script leaves {} alone", tab);
    }

    // Tab look calls
    public static void name(String tabId, String name) {
        ResourceLocation tab = id(tabId, "name", "tab");
        if (tab == null) {
            return;
        }
        if (name == null) {
            error("name", "no name given for " + tab);
            return;
        }
        PackDefaults.name(tab, name);
    }

    public static void color(String tabId, String spec) {
        ResourceLocation tab = id(tabId, "color", "tab");
        if (tab == null) {
            return;
        }
        if (spec == null || Config.parseColorSpecEntry(spec, true) == null) {
            error("color", "'" + spec + "' is not a color we understand (try '#7A5FBF'), for " + tab);
            return;
        }
        PackDefaults.color(tab, spec);
    }

    public static void banner(String tabId, String ref) {
        ResourceLocation tab = id(tabId, "banner", "tab");
        if (tab == null) {
            return;
        }
        if (ref == null || ref.isBlank()) {
            error("banner", "no banner reference given for " + tab);
            return;
        }
        PackDefaults.banner(tab, LegacyIds.remapText(ref));
    }

    // Grouping and ordering calls
    public static void group(String name, String hubId, Object members) {
        ResourceLocation hub = id(hubId, "group", "hub");
        if (hub == null) {
            return;
        }
        List<ResourceLocation> ids = idList(members, "group");
        if (ids.isEmpty()) {
            error("group", "no members given for hub " + hub);
            return;
        }
        if (name != null && !name.isBlank()) {
            PackDefaults.name(hub, name);
        }
        for (ResourceLocation member : ids) {
            if (member.equals(hub)) {
                continue;
            }
            PackDefaults.route(member, hub);
        }
        LOGGER.debug("[CRT] pack script groups {} section(s) under {}", ids.size(), hub);
    }

    public static void order(Object ids) {
        List<ResourceLocation> parsed = idList(ids, "order");
        if (parsed.isEmpty()) {
            error("order", "no section ids given");
            return;
        }
        PackDefaults.order(parsed);
        LOGGER.debug("[CRT] pack script orders {} section(s)", parsed.size());
    }

    // Auto-combine calls
    public static void autoCombine(boolean on) {
        PackDefaults.autoCombine(on);
        LOGGER.debug("[CRT] pack script turns auto-combines {} by default", on ? "on" : "off");
    }

    public static void familyOff(Object modIds) {
        List<String> ids = modIdList(modIds, "familyOff");
        if (ids.isEmpty()) {
            error("familyOff", "no mod ids given");
            return;
        }
        for (String modId : ids) {
            PackDefaults.offerFamilyOff(modId);
        }
        LOGGER.debug("[CRT] pack script turns combining off for {}", ids);
    }

    public static void familyOn(Object modIds) {
        List<String> ids = modIdList(modIds, "familyOn");
        if (ids.isEmpty()) {
            error("familyOn", "no mod ids given");
            return;
        }
        for (String modId : ids) {
            PackDefaults.offerFamilyOn(modId);
        }
        LOGGER.debug("[CRT] pack script turns combining on for {}", ids);
    }

    // Argument parsing
    private static List<String> modIdList(Object raw, String call) {
        List<String> out = new ArrayList<>();
        collectModIds(raw, call, out);
        return out;
    }

    private static void collectModIds(Object raw, String call, List<String> out) {
        if (raw == null) {
            return;
        }
        if (raw instanceof CharSequence text) {
            for (String part : text.toString().split(",")) {
                String modId = part.trim().toLowerCase(java.util.Locale.ROOT);
                if (modId.isEmpty()) {
                    continue;
                }
                if (!modId.matches("[a-z0-9_.-]+")) {
                    error(call, "'" + part.trim() + "' is not a mod id (expected something like 'farmersdelight')");
                    continue;
                }
                out.add(modId);
            }
            return;
        }
        if (raw instanceof Object[] array) {
            for (Object element : array) {
                collectModIds(element, call, out);
            }
            return;
        }
        if (raw instanceof Iterable<?> iterable) {
            for (Object element : iterable) {
                collectModIds(element, call, out);
            }
            return;
        }
        error(call, "expected a list of mod ids, got " + raw.getClass().getSimpleName());
    }

    private static ResourceLocation id(String raw, String call, String what) {
        if (raw == null || raw.isBlank()) {
            error(call, "no " + what + " id given");
            return null;
        }
        ResourceLocation parsed = LegacyIds.tryParse(raw.trim());
        if (parsed == null) {
            error(call, "'" + raw + "' is not a valid " + what + " id (expected 'namespace:path')");
        }
        return parsed;
    }

    private static List<ResourceLocation> idList(Object raw, String call) {
        List<ResourceLocation> out = new ArrayList<>();
        collect(raw, call, out);
        return out;
    }

    private static void collect(Object raw, String call, List<ResourceLocation> out) {
        if (raw == null) {
            return;
        }
        if (raw instanceof CharSequence text) {
            for (String part : text.toString().split(",")) {
                if (!part.isBlank()) {
                    ResourceLocation parsed = id(part, call, "section");
                    if (parsed != null) {
                        out.add(parsed);
                    }
                }
            }
            return;
        }
        if (raw instanceof Object[] array) {
            for (Object element : array) {
                collect(element, call, out);
            }
            return;
        }
        if (raw instanceof Iterable<?> iterable) {
            for (Object element : iterable) {
                collect(element, call, out);
            }
            return;
        }
        error(call, "expected a list of section ids, got " + raw.getClass().getSimpleName());
    }

    // Error reporting
    private static void error(String call, String message) {
        LOGGER.error("[CRT] ReTabbed.{}(): {}", call, message);
    }
}

