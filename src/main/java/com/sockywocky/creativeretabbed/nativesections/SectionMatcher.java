package com.sockywocky.creativeretabbed.nativesections;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SectionMatcher {

    // Candidate type
    public record Candidate(String id, int priority) {
    }

    // Construction
    private SectionMatcher() {
    }

    // Matching
    public static List<String> match(List<List<String>> declaredIdsPerSegment, List<Candidate> candidates) {
        List<String> result = new ArrayList<>(declaredIdsPerSegment.size());
        Set<String> claimed = new HashSet<>();
        for (List<String> ids : declaredIdsPerSegment) {
            String winner = majority(ids);
            result.add(winner);
            if (winner != null) claimed.add(winner);
        }
        List<Candidate> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator.comparingInt(Candidate::priority).thenComparing(Candidate::id));
        int next = 0;
        for (int i = 0; i < result.size(); i++) {
            if (result.get(i) != null || declaredIdsPerSegment.get(i).isEmpty()) continue;
            while (next < ordered.size() && claimed.contains(ordered.get(next).id())) next++;
            if (next >= ordered.size()) break;
            String id = ordered.get(next++).id();
            claimed.add(id);
            result.set(i, id);
        }
        return result;
    }

    // Helpers
    private static String majority(List<String> ids) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String id : ids) {
            if (id != null) counts.merge(id, 1, Integer::sum);
        }
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }
}
