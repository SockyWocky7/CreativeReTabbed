package com.sockywocky.creativeretabbed.perf;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.sockywocky.creativeretabbed.ReTabbed;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;

public final class PerfLog {
    // Construction
    private PerfLog() {}

    // Timing
    public static long start() {
        return System.nanoTime();
    }

    public static void end(String label, long startNanos, IntSupplier size) {
        long elapsed = System.nanoTime() - startNanos;
        if (PerfClock.slow(elapsed)) {
            log(label, elapsed, size);
        }
    }

    public static void end(String label, long startNanos, int size) {
        long elapsed = System.nanoTime() - startNanos;
        if (PerfClock.slow(elapsed)) {
            ReTabbed.LOGGER.debug("[CRT] perf {} {}ms n={}", label, PerfClock.millis(elapsed), size);
        }
    }

    public static <T> T time(String label, IntSupplier size, Supplier<T> work) {
        long start = System.nanoTime();
        try {
            return work.get();
        } finally {
            end(label, start, size);
        }
    }

    public static void time(String label, IntSupplier size, Runnable work) {
        long start = System.nanoTime();
        try {
            work.run();
        } finally {
            end(label, start, size);
        }
    }

    // Counting
    public static int registeredItems() {
        int n = 0;
        for (java.util.List<Section<?>> sections : FancyTabSections.REGISTERED_TABS.values()) {
            for (Section<?> section : sections) {
                java.util.List<?> stacks = section.items().getStacks();
                n += stacks == null ? 0 : stacks.size();
            }
        }
        return n;
    }

    // Helpers
    private static void log(String label, long elapsed, IntSupplier size) {
        int n;
        try {
            n = size == null ? -1 : size.getAsInt();
        } catch (Throwable t) {
            n = -1;
        }
        ReTabbed.LOGGER.debug("[CRT] perf {} {}ms n={}", label, PerfClock.millis(elapsed), n);
    }
}
