package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceLocation;

public final class PackDefaults {
    // Stored pack defaults
    private static final Map<ResourceLocation, ResourceLocation> ROUTES = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> INCLUDE = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> EXCLUDE = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceLocation, String> NAMES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> COLORS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> BANNERS = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> HUBS = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAMILY_OFF = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAMILY_ON = ConcurrentHashMap.newKeySet();

    // State
    private static volatile boolean autoCombineOff;

    private static volatile List<ResourceLocation> order = List.of();

    private PackDefaults() {}

    // Setting defaults
    public static void route(ResourceLocation id, ResourceLocation hub) {
        ROUTES.put(id, hub);
        HUBS.add(hub);
        INCLUDE.add(id);
        EXCLUDE.remove(id);
    }

    public static void include(ResourceLocation id) {
        INCLUDE.add(id);
        EXCLUDE.remove(id);
    }

    public static void exclude(ResourceLocation id) {
        EXCLUDE.add(id);
        INCLUDE.remove(id);
        ROUTES.remove(id);
    }

    public static void name(ResourceLocation id, String name) {
        NAMES.put(id, name);
    }

    public static void color(ResourceLocation id, String spec) {
        COLORS.put(id, spec);
    }

    public static void banner(ResourceLocation id, String ref) {
        BANNERS.put(id, ref);
    }

    public static void order(List<ResourceLocation> ids) {
        order = List.copyOf(ids);
    }

    public static void autoCombine(boolean on) {
        autoCombineOff = !on;
    }

    public static void offerFamilyOff(String modId) {
        FAMILY_OFF.add(modId);
        FAMILY_ON.remove(modId);
    }

    public static void offerFamilyOn(String modId) {
        FAMILY_ON.add(modId);
        FAMILY_OFF.remove(modId);
    }

    // Reading defaults
    public static boolean autoCombineOff() {
        return autoCombineOff;
    }

    public static boolean familyOff(String modId) {
        return FAMILY_OFF.contains(modId);
    }

    public static boolean familyOn(String modId) {
        return FAMILY_ON.contains(modId);
    }

    public static boolean setsAutoCombine(String modId) {
        return autoCombineOff || FAMILY_OFF.contains(modId) || FAMILY_ON.contains(modId);
    }

    // Route queries
    public static Set<ResourceLocation> routedTabs() {
        return Collections.unmodifiableSet(ROUTES.keySet());
    }

    public static int autoFingerprint() {
        int hash = autoCombineOff ? 1 : 2;
        hash = hash * 31 + Set.copyOf(FAMILY_OFF).hashCode();
        hash = hash * 31 + Set.copyOf(FAMILY_ON).hashCode();
        hash = hash * 31 + Map.copyOf(ROUTES).hashCode();
        return hash;
    }

    public static ResourceLocation routeFor(ResourceLocation id) {
        return ROUTES.get(id);
    }

    // Include and exclude queries
    public static boolean includes(ResourceLocation id) {
        return INCLUDE.contains(id);
    }

    public static boolean excludes(ResourceLocation id) {
        return EXCLUDE.contains(id);
    }

    // Look queries
    public static String nameFor(ResourceLocation id) {
        return NAMES.get(id);
    }

    public static String colorFor(ResourceLocation id) {
        return COLORS.get(id);
    }

    public static String bannerFor(ResourceLocation id) {
        return BANNERS.get(id);
    }

    // Order and summary
    public static Set<ResourceLocation> routeTargets() {
        return Collections.unmodifiableSet(HUBS);
    }

    public static List<String> orderStrings() {
        List<ResourceLocation> ids = order;
        List<String> out = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            out.add(id.toString());
        }
        return out;
    }

    public static boolean hasOrder() {
        return !order.isEmpty();
    }

    public static boolean isActive() {
        return !ROUTES.isEmpty() || !INCLUDE.isEmpty() || !EXCLUDE.isEmpty() || !NAMES.isEmpty()
                || !COLORS.isEmpty() || !BANNERS.isEmpty() || !order.isEmpty() || autoCombineOff
                || !FAMILY_OFF.isEmpty() || !FAMILY_ON.isEmpty();
    }

    public static boolean hasAnyFor(ResourceLocation id) {
        return ROUTES.containsKey(id) || INCLUDE.contains(id) || EXCLUDE.contains(id)
                || NAMES.containsKey(id) || COLORS.containsKey(id) || BANNERS.containsKey(id)
                || FAMILY_OFF.contains(id.getNamespace()) || FAMILY_ON.contains(id.getNamespace());
    }

    public static Set<ResourceLocation> touchedSections() {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        out.addAll(ROUTES.keySet());
        out.addAll(INCLUDE);
        out.addAll(EXCLUDE);
        out.addAll(NAMES.keySet());
        out.addAll(COLORS.keySet());
        out.addAll(BANNERS.keySet());
        return out;
    }

    public static String summary() {
        return ROUTES.size() + " route(s), " + INCLUDE.size() + " include(s), " + EXCLUDE.size()
                + " exclude(s), " + NAMES.size() + " name(s), " + COLORS.size() + " color(s), "
                + BANNERS.size() + " banner(s), " + order.size() + " ordered section(s), auto-combines "
                + (autoCombineOff ? "off" : "on") + ", families off " + FAMILY_OFF + ", families on " + FAMILY_ON;
    }
}

