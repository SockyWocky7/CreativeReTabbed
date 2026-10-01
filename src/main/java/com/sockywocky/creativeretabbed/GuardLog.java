package com.sockywocky.creativeretabbed;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class GuardLog {

    // State
    private static final Map<String, AtomicInteger> SEEN = new ConcurrentHashMap<>();

    private static int quietDepth = 0;

    private GuardLog() {}

    // Reporting
    public static void report(String message, Throwable t) {
        if (quietDepth > 0) {
            ReTabbed.LOGGER.debug("[CRT] {} (expected before a world is loaded)", message, t);
            return;
        }
        String key = signatureOf(t);
        int count = SEEN.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
        if (count == 1) {
            ReTabbed.LOGGER.warn("[CRT] {}: {}{} (stack trace in debug.log; repeats are not logged)",
                    message, describe(t), origin(t));
            ReTabbed.LOGGER.debug("[CRT] {}", message, t);
            return;
        }
        ReTabbed.LOGGER.debug("[CRT] {}: {} (seen {} times)", message, describe(t), count);
    }

    public static void report(String key, String message) {
        if (quietDepth > 0) {
            ReTabbed.LOGGER.debug("[CRT] {} (expected before a world is loaded)", message);
            return;
        }
        int count = SEEN.computeIfAbsent("key|" + key, k -> new AtomicInteger()).incrementAndGet();
        if (count == 1) {
            ReTabbed.LOGGER.warn("[CRT] {} (repeats are not logged)", message);
            return;
        }
        ReTabbed.LOGGER.debug("[CRT] {} (seen {} times)", message, count);
    }

    // Quiet mode
    public static void beginQuiet() {
        quietDepth++;
    }

    public static void endQuiet() {
        if (quietDepth > 0) {
            quietDepth--;
        }
    }

    public static boolean quiet() {
        return quietDepth > 0;
    }

    // Message formatting
    private static String describe(Throwable t) {
        Throwable root = rootOf(t);
        String msg = oneLine(root.getMessage());
        return msg == null ? root.getClass().getName() : root.getClass().getSimpleName() + ": " + msg;
    }

    private static String origin(Throwable t) {
        for (StackTraceElement frame : rootOf(t).getStackTrace()) {
            String cls = frame.getClassName();
            if (cls.startsWith("java.") || cls.startsWith("jdk.") || cls.startsWith("sun.")
                    || cls.startsWith("com.google.") || cls.startsWith("net.minecraft.")
                    || cls.startsWith("net.neoforged.") || cls.startsWith("cpw.mods.")
                    || cls.startsWith("com.sockywocky.")) {
                continue;
            }
            return " at " + cls + "." + frame.getMethodName();
        }
        return "";
    }

    private static String oneLine(String msg) {
        if (msg == null) {
            return null;
        }
        String flat = msg.replaceAll("\\s+", " ").trim();
        return flat.length() > 300 ? flat.substring(0, 300) + "..." : flat;
    }

    private static Throwable rootOf(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root;
    }

    private static String signatureOf(Throwable t) {
        Throwable root = rootOf(t);
        StringBuilder key = new StringBuilder(root.getClass().getName());
        StackTraceElement[] frames = root.getStackTrace();
        for (int i = 0; i < frames.length && i < 4; i++) {
            key.append('|').append(frames[i].getClassName()).append('.').append(frames[i].getMethodName());
        }
        return key.toString();
    }
}
