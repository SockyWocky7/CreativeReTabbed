package com.sockywocky.creativeretabbed.grid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

public final class SectionItems {
    // Construction
    private SectionItems() {}

    // Flattening
    public static <T> List<T> flatten(Collection<? extends Collection<T>> sections, Predicate<T> isEmpty) {
        List<T> out = new ArrayList<>();
        for (Collection<T> section : sections) {
            if (section == null) {
                continue;
            }
            for (T item : section) {
                if (item != null && !isEmpty.test(item)) {
                    out.add(item);
                }
            }
        }
        return out;
    }
}
