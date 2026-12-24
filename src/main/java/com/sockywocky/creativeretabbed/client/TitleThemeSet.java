package com.sockywocky.creativeretabbed.client;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

public final class TitleThemeSet {

    // Constants
    public static final List<String> SCREENS = List.of("settings", "creative", "studio");
    public static final String PLACEHOLDER = "{title}";
    public static final TitleThemeSet EMPTY = new TitleThemeSet("", null, List.of(), List.of());

    public record Theme(String id, MonthDay from, MonthDay to, String title, Map<String, String> screens) {

        public boolean covers(MonthDay day) {
            if (from == null || to == null) {
                return false;
            }
            if (from.isAfter(to)) {
                return !day.isBefore(from) || !day.isAfter(to);
            }
            return !day.isBefore(from) && !day.isAfter(to);
        }

        public String template(String screen) {
            String own = screens.get(screen);
            return own != null ? own : title;
        }
    }

    // State
    private final String force;
    private final Theme fallback;
    private final List<Theme> themes;
    private final List<String> problems;

    // Construction
    private TitleThemeSet(String force, Theme fallback, List<Theme> themes, List<String> problems) {
        this.force = force;
        this.fallback = fallback;
        this.themes = themes;
        this.problems = problems;
    }

    // Accessors
    public List<Theme> themes() {
        return themes;
    }

    public List<String> problems() {
        return problems;
    }

    Theme named(String id) {
        if (id.equalsIgnoreCase("default")) {
            return fallback;
        }
        for (Theme theme : themes) {
            if (theme.id().equalsIgnoreCase(id)) {
                return theme;
            }
        }
        return null;
    }

    // Picking the active theme
    public Theme active(LocalDate today) {
        if (!force.isEmpty()) {
            if (force.equalsIgnoreCase("none")) {
                return null;
            }
            Theme forced = named(force);
            if (forced != null || force.equalsIgnoreCase("default")) {
                return forced;
            }
        }
        MonthDay day = MonthDay.from(today);
        for (Theme theme : themes) {
            if (theme.covers(day)) {
                return theme;
            }
        }
        return fallback;
    }

    public static String expand(String template, String title) {
        String safe = title.replace("\\", "\\\\").replace("<", "\\<");
        return template.replace(PLACEHOLDER, safe);
    }

    // Parsing
    public static TitleThemeSet parse(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            return null;
        }
        if (!root.isJsonObject()) {
            return null;
        }
        JsonObject object = root.getAsJsonObject();
        List<String> problems = new ArrayList<>();
        String force = string(object, "force");
        Theme fallback = object.has("default") && object.get("default").isJsonObject()
                ? theme("default", object.getAsJsonObject("default"), false, problems) : null;
        List<Theme> themes = new ArrayList<>();
        JsonElement list = object.get("themes");
        if (list != null && list.isJsonArray()) {
            for (JsonElement element : list.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                String id = string(entry, "id");
                if (id == null || id.isBlank()) {
                    problems.add("a theme has no id; skipped it");
                    continue;
                }
                themes.add(theme(id.strip(), entry, true, problems));
            }
        }
        return new TitleThemeSet(force == null ? "" : force.strip(), fallback, List.copyOf(themes),
                List.copyOf(problems));
    }

    // JSON helpers
    private static Theme theme(String id, JsonObject entry, boolean dated, List<String> problems) {
        Map<String, String> screens = new HashMap<>();
        for (String screen : SCREENS) {
            String value = string(entry, screen);
            if (value != null) {
                screens.put(screen, value);
            }
        }
        MonthDay from = dated ? monthDay(id, string(entry, "from"), problems) : null;
        MonthDay to = dated ? monthDay(id, string(entry, "to"), problems) : null;
        return new Theme(id, from, to, string(entry, "title"), Map.copyOf(screens));
    }

    private static MonthDay monthDay(String id, String raw, List<String> problems) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return MonthDay.parse("--" + raw.strip().toLowerCase(Locale.ROOT));
        } catch (DateTimeException e) {
            problems.add("theme '" + id + "' has a date '" + raw + "' that is not MM-DD");
            return null;
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
