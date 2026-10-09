package com.sockywocky.creativeretabbed.client.bannerstudio;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;

public final class NamePool {

    // Construction
    private NamePool() {}

    // Preparing names
    public static List<String> prepare(List<String> labels, long seed) {
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>(labels.size());
        for (String raw : labels) {
            if (raw == null) {
                continue;
            }
            String label = raw.trim();
            if (label.isEmpty() || !seen.add(label.toLowerCase(Locale.ROOT))) {
                continue;
            }
            out.add(label);
        }
        SplittableRandom rnd = new SplittableRandom(seed);
        for (int i = out.size() - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            String swap = out.get(i);
            out.set(i, out.get(j));
            out.set(j, swap);
        }
        return List.copyOf(out);
    }
}
