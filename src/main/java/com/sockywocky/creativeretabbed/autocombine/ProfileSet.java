package com.sockywocky.creativeretabbed.autocombine;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

public record ProfileSet(Map<String, Profile> profiles, Map<String, String> sameModHubs) {

    // Constants
    public static final ProfileSet EMPTY = new ProfileSet(Map.of(), Map.of());

    private static final List<String> REJECTED_BASES = List.of("create", "simulated");

    public record Profile(String base, String hub, int priority, List<String> keywords) {}

    private record RawProfile(String base, String hub, Integer priority, List<String> keywords) {}

    private record RawFile(List<RawProfile> profiles, Map<String, String> sameModHubs) {}

    // Lookup
    public Profile profile(String modId) {
        return profiles.get(modId);
    }

    // Parsing
    public static ProfileSet parse(Reader reader, Consumer<String> warn) {
        RawFile raw;
        try {
            raw = new Gson().fromJson(reader, RawFile.class);
        } catch (JsonParseException e) {
            warn.accept("families.json could not be read: " + e.getMessage());
            return EMPTY;
        }
        if (raw == null) {
            return EMPTY;
        }
        Map<String, Profile> profiles = new LinkedHashMap<>();
        if (raw.profiles() != null) {
            for (RawProfile entry : raw.profiles()) {
                if (entry == null || entry.base() == null || entry.base().isBlank()) {
                    warn.accept("families.json has a profile with no base");
                    continue;
                }
                String base = entry.base().trim().toLowerCase(Locale.ROOT);
                if (REJECTED_BASES.contains(base)) {
                    warn.accept("families.json lists " + base + ", which keeps its own detection; ignoring it");
                    continue;
                }
                if (profiles.containsKey(base)) {
                    warn.accept("families.json lists " + base + " twice; keeping the first");
                    continue;
                }
                List<String> keywords = new ArrayList<>();
                if (entry.keywords() != null) {
                    for (String keyword : entry.keywords()) {
                        if (keyword != null && !keyword.isBlank()) {
                            keywords.add(keyword.trim().toLowerCase(Locale.ROOT));
                        }
                    }
                }
                String hub = entry.hub() == null || entry.hub().isBlank() ? null : entry.hub().trim();
                profiles.put(base, new Profile(base, hub, entry.priority() == null ? 100 : entry.priority(),
                        List.copyOf(keywords)));
            }
        }
        Map<String, String> sameModHubs = new LinkedHashMap<>();
        if (raw.sameModHubs() != null) {
            for (Map.Entry<String, String> entry : raw.sameModHubs().entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isBlank()) {
                    sameModHubs.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue().trim());
                }
            }
        }
        return new ProfileSet(Map.copyOf(profiles), Map.copyOf(sameModHubs));
    }
}
