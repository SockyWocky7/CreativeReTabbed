package com.sockywocky.creativeretabbed.perf;

public final class PerfClock {
    // Constants
    public static final long THRESHOLD_NANOS = 8_000_000L;

    // Construction
    private PerfClock() {}

    // Timing checks
    public static boolean slow(long elapsedNanos) {
        return elapsedNanos > THRESHOLD_NANOS;
    }

    public static String millis(long elapsedNanos) {
        long tenths = Math.max(0L, (elapsedNanos + 50_000L) / 100_000L);
        return (tenths / 10) + "." + (tenths % 10);
    }
}
