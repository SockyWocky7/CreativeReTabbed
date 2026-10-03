package com.sockywocky.creativeretabbed.nativesections;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public final class HostAssembly {

    // Construction
    private HostAssembly() {
    }

    // Placement rules
    public static <K> K parentOf(K host, K route, Predicate<K> usableHub) {
        if (route != null && !route.equals(host) && usableHub.test(route)) {
            return route;
        }
        return host;
    }

    public static <K> K placementOf(K section, K host, Function<K, K> routeOf, Predicate<K> usableHub,
            Predicate<K> excluded) {
        if (excluded.test(section)) {
            return null;
        }
        return parentOf(host, routeOf.apply(section), usableHub);
    }

    public static <K> boolean staysWithHost(K section, K host, Function<K, K> routeOf, Predicate<K> usableHub,
            Predicate<K> excluded) {
        return host.equals(placementOf(section, host, routeOf, usableHub, excluded));
    }

    // Imports and leftovers
    public static <K> Map<K, List<K>> imports(Map<K, List<K>> sectionsByHost, Function<K, K> routeOf,
            Predicate<K> usableHub, Predicate<K> excluded) {
        Map<K, List<K>> out = new LinkedHashMap<>();
        for (Map.Entry<K, List<K>> entry : sectionsByHost.entrySet()) {
            K host = entry.getKey();
            for (K section : entry.getValue()) {
                K target = placementOf(section, host, routeOf, usableHub, excluded);
                if (target != null && !target.equals(host)) {
                    out.computeIfAbsent(target, k -> new ArrayList<>()).add(section);
                }
            }
        }
        return out;
    }

    public static <K> List<K> uncovered(List<K> hostSections, Set<K> covered, Predicate<K> stays) {
        List<K> out = new ArrayList<>();
        for (K section : hostSections) {
            if (stays.test(section) && !covered.contains(section)) {
                out.add(section);
            }
        }
        return out;
    }

    public static <K> boolean wantsManaging(Collection<K> sections, Function<K, K> routeOf, Predicate<K> excluded) {
        for (K section : sections) {
            if (routeOf.apply(section) != null || excluded.test(section)) {
                return true;
            }
        }
        return false;
    }

    // Snapshots
    public static <T, K> List<T> mergeSnapshot(List<T> previous, List<T> live, Function<T, K> idOf,
            boolean keepMissing) {
        Map<K, T> liveById = new LinkedHashMap<>();
        for (T section : live) {
            liveById.putIfAbsent(idOf.apply(section), section);
        }
        List<T> out = new ArrayList<>();
        Set<K> seen = new HashSet<>();
        if (previous != null) {
            for (T section : previous) {
                K id = idOf.apply(section);
                if (!seen.add(id)) {
                    continue;
                }
                T current = liveById.get(id);
                if (current != null) {
                    out.add(current);
                } else if (keepMissing) {
                    out.add(section);
                }
            }
        }
        for (Map.Entry<K, T> entry : liveById.entrySet()) {
            if (seen.add(entry.getKey())) {
                out.add(entry.getValue());
            }
        }
        return out;
    }

    public static <T, K> List<T> restorable(List<T> snapshot, Function<T, K> idOf, Predicate<K> stays,
            Predicate<T> hasItems, Function<List<K>, List<K>> order) {
        Map<K, T> byId = new LinkedHashMap<>();
        for (T section : snapshot) {
            K id = idOf.apply(section);
            if (!byId.containsKey(id) && stays.test(id) && hasItems.test(section)) {
                byId.put(id, section);
            }
        }
        List<T> out = new ArrayList<>(byId.size());
        for (K id : order.apply(new ArrayList<>(byId.keySet()))) {
            T section = byId.get(id);
            if (section != null) {
                out.add(section);
            }
        }
        return out;
    }
}
