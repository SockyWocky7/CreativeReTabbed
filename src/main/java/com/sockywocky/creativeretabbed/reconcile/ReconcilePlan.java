package com.sockywocky.creativeretabbed.reconcile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;

public final class ReconcilePlan {
    // Constants
    public static final double SECTION_CAP = 0.10;
    public static final int TOTAL_CAP = 25;

    // Types
    public record Source<T>(List<T> live, Collection<T> search, boolean current) {}

    public record SectionInput<T>(String id, List<T> items, boolean editable, Source<T> source, boolean own) {}

    public record Change<T>(String sectionId, T item) {}

    public record Result<T>(List<List<T>> updated, List<Change<T>> removed, List<Change<T>> gained, List<T> unplaced,
            Set<String> overCapSections, boolean overTotalCap) {
        public boolean changed() {
            return !removed.isEmpty() || !gained.isEmpty();
        }

        public boolean overCap() {
            return overTotalCap || !overCapSections.isEmpty();
        }
    }

    // Construction
    private ReconcilePlan() {}

    // Planning
    public static <T, K> Result<T> plan(List<SectionInput<T>> sections, Source<T> hub, Function<T, K> key,
            UnaryOperator<T> copy) {
        int n = sections.size();
        List<List<T>> updated = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            updated.add(null);
        }
        List<Change<T>> removed = new ArrayList<>();
        List<Change<T>> gained = new ArrayList<>();
        List<T> unplaced = new ArrayList<>();
        int[] removedCount = new int[n];
        boolean[] fromOwnTab = new boolean[n];

        for (int i = 0; i < n; i++) {
            SectionInput<T> section = sections.get(i);
            Set<K> present = usable(section.source(), key);
            if (!section.editable() || present == null) {
                continue;
            }
            List<T> kept = new ArrayList<>(section.items().size());
            int lost = 0;
            for (T item : section.items()) {
                if (present.contains(key.apply(item))) {
                    kept.add(item);
                } else {
                    removed.add(new Change<>(section.id(), item));
                    lost++;
                }
            }
            Set<K> held = keys(section.items(), key);
            Map<K, Integer> firstIndex = firstIndex(kept, key);
            Map<Integer, List<T>> after = new HashMap<>();
            int anchor = -1;
            int added = 0;
            for (T item : section.source().live()) {
                K k = key.apply(item);
                if (held.contains(k)) {
                    Integer at = firstIndex.get(k);
                    if (at != null) {
                        anchor = at;
                    }
                    continue;
                }
                held.add(k);
                after.computeIfAbsent(anchor, a -> new ArrayList<>()).add(copy.apply(item));
                gained.add(new Change<>(section.id(), item));
                added++;
            }
            fromOwnTab[i] = true;
            if (lost > 0 || added > 0) {
                removedCount[i] = lost;
                updated.set(i, merge(kept, after));
            }
        }

        // Reconcile with the hub tab
        Set<K> hubPresent = usable(hub, key);
        if (hubPresent != null) {
            reconcileHub(sections, hub, hubPresent, key, copy, updated, removed, gained, unplaced, removedCount,
                    fromOwnTab);
        }

        // Check the change caps
        Set<String> overCapSections = new LinkedHashSet<>();
        int total = 0;
        for (int i = 0; i < n; i++) {
            total += removedCount[i];
            int size = sections.get(i).items().size();
            if (removedCount[i] > 0 && removedCount[i] > SECTION_CAP * size) {
                overCapSections.add(sections.get(i).id());
            }
        }
        return new Result<>(updated, removed, gained, unplaced, overCapSections, total > TOTAL_CAP);
    }

    // Hub reconciling
    private static <T, K> void reconcileHub(List<SectionInput<T>> sections, Source<T> hub, Set<K> hubPresent,
            Function<T, K> key, UnaryOperator<T> copy, List<List<T>> updated, List<Change<T>> removed,
            List<Change<T>> gained, List<T> unplaced, int[] removedCount, boolean[] fromOwnTab) {
        int n = sections.size();
        boolean[] mine = new boolean[n];
        List<List<T>> surviving = new ArrayList<>(n);
        boolean[] touched = new boolean[n];
        int ownIndex = -1;
        for (int i = 0; i < n; i++) {
            SectionInput<T> section = sections.get(i);
            if (section.own() && ownIndex < 0) {
                ownIndex = i;
            }
            mine[i] = section.editable() && !fromOwnTab[i];
            if (!mine[i]) {
                surviving.add(null);
                continue;
            }
            List<T> kept = new ArrayList<>(section.items().size());
            for (T item : section.items()) {
                if (hubPresent.contains(key.apply(item))) {
                    kept.add(item);
                } else {
                    removed.add(new Change<>(section.id(), item));
                    removedCount[i]++;
                    touched[i] = true;
                }
            }
            surviving.add(kept);
        }

        Map<K, Integer> ownerOf = new HashMap<>();
        for (int i = 0; i < n; i++) {
            for (T item : sections.get(i).items()) {
                ownerOf.putIfAbsent(key.apply(item), i);
            }
        }
        Map<K, Integer> sourceOf = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Source<T> source = sections.get(i).source();
            if (source == null) {
                continue;
            }
            for (T item : source.live()) {
                sourceOf.putIfAbsent(key.apply(item), i);
            }
            for (T item : source.search()) {
                sourceOf.putIfAbsent(key.apply(item), i);
            }
        }

        // Place new hub items
        List<Map<K, Integer>> firstIndex = new ArrayList<>(n);
        List<Map<Integer, List<T>>> after = new ArrayList<>(n);
        int[] anchor = new int[n];
        for (int i = 0; i < n; i++) {
            firstIndex.add(mine[i] ? firstIndex(surviving.get(i), key) : null);
            after.add(null);
            anchor[i] = -1;
        }

        Set<K> handledNewItems = new HashSet<>();
        for (T item : hub.live()) {
            K k = key.apply(item);
            Integer owner = ownerOf.get(k);
            if (owner != null) {
                if (mine[owner]) {
                    Integer at = firstIndex.get(owner).get(k);
                    if (at != null) {
                        anchor[owner] = at;
                    }
                }
                continue;
            }
            if (!handledNewItems.add(k)) {
                continue;
            }
            Integer target = sourceOf.get(k);
            if (target == null && ownIndex >= 0) {
                target = ownIndex;
            }
            if (target == null || !mine[target]) {
                unplaced.add(item);
                continue;
            }
            int t = target;
            if (after.get(t) == null) {
                after.set(t, new HashMap<>());
            }
            after.get(t).computeIfAbsent(anchor[t], a -> new ArrayList<>()).add(copy.apply(item));
            gained.add(new Change<>(sections.get(t).id(), item));
            touched[t] = true;
        }

        for (int i = 0; i < n; i++) {
            if (mine[i] && touched[i]) {
                Map<Integer, List<T>> inserts = after.get(i);
                updated.set(i, merge(surviving.get(i), inserts == null ? Map.of() : inserts));
            }
        }
    }

    // Comparing results
    public static <T, K> boolean sameRemovals(Result<T> a, Result<T> b, Function<T, K> key) {
        return removalKeys(a, key).equals(removalKeys(b, key));
    }

    private static <T, K> Set<List<Object>> removalKeys(Result<T> result, Function<T, K> key) {
        Set<List<Object>> out = new HashSet<>();
        for (Change<T> change : result.removed()) {
            out.add(List.of(change.sectionId(), key.apply(change.item())));
        }
        return out;
    }

    // Helpers
    private static <T, K> Set<K> usable(Source<T> source, Function<T, K> key) {
        if (source == null || !source.current()) {
            return null;
        }
        Set<K> present = keys(source.live(), key);
        for (T item : source.search()) {
            present.add(key.apply(item));
        }
        return present.isEmpty() ? null : present;
    }

    private static <T, K> Set<K> keys(Collection<T> items, Function<T, K> key) {
        Set<K> out = new HashSet<>(Math.max(16, items.size() * 2));
        for (T item : items) {
            out.add(key.apply(item));
        }
        return out;
    }

    private static <T, K> Map<K, Integer> firstIndex(List<T> items, Function<T, K> key) {
        Map<K, Integer> out = new HashMap<>(Math.max(16, items.size() * 2));
        for (int i = 0; i < items.size(); i++) {
            out.putIfAbsent(key.apply(items.get(i)), i);
        }
        return out;
    }

    private static <T> List<T> merge(List<T> kept, Map<Integer, List<T>> after) {
        List<T> out = new ArrayList<>(kept.size() + 8);
        List<T> head = after.get(-1);
        if (head != null) {
            out.addAll(head);
        }
        for (int i = 0; i < kept.size(); i++) {
            out.add(kept.get(i));
            List<T> tail = after.get(i);
            if (tail != null) {
                out.addAll(tail);
            }
        }
        return out;
    }
}
