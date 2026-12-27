package com.sockywocky.creativeretabbed;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;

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

    public static void reportTab(@Nullable ResourceLocation id, CreativeModeTab tab, Throwable t) {
        ErrorSource source = ErrorSource.find(t, GuardLog::isMod);
        String name = tabName(id, tab);
        String cause = causeName(source, id);
        if (quietDepth > 0) {
            ReTabbed.LOGGER.debug("[CRT] The creative tab {} failed to load before a world was loaded; "
                    + "it will be tried again. Likely cause: {}", name, cause, t);
            return;
        }
        String key = signatureOf(t);
        int count = SEEN.computeIfAbsent("tab|" + id + "|" + key, k -> new AtomicInteger()).incrementAndGet();
        if (count > 1) {
            ReTabbed.LOGGER.debug("[CRT] The creative tab {} failed to load again: {} (seen {} times)",
                    name, describe(t), count);
        } else if (SEEN.computeIfAbsent("tabs|" + key, k -> new AtomicInteger()).incrementAndGet() == 1) {
            ReTabbed.LOGGER.error("[CRT] {}", tabMessage(name, cause, source, t),
                    ErrorSource.withoutLoaderWrapper(t));
        } else {
            ReTabbed.LOGGER.error("[CRT] The creative tab {} failed to load with an error already shown above: {}. "
                    + "Likely cause: {}", name, describe(t), cause);
        }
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
    static String tabMessage(String tab, String cause, ErrorSource source, Throwable t) {
        StringBuilder text = new StringBuilder("The creative tab ").append(tab).append(" failed to load.")
                .append("\n  Likely cause: ").append(cause)
                .append("\n  Error: ").append(describe(t));
        if (source.frame() != null) {
            text.append("\n  Where: ").append(place(source.frame()));
        }
        return text.append("\n  The game was kept from crashing, but some of this tab's items may be missing. ")
                .append("Full error:").toString();
    }

    private static String tabName(ResourceLocation id, CreativeModeTab tab) {
        try {
            String name = oneLine(tab.getDisplayName().getString());
            if (name != null && !name.isEmpty()) {
                return "\"" + name + "\" (" + id + ")";
            }
        } catch (Throwable ignored) {
        }
        return String.valueOf(id);
    }

    private static String causeName(ErrorSource source, ResourceLocation id) {
        if (source.modId() != null) {
            return modName(source.modId());
        }
        return id == null ? "unknown" : "unknown, but the tab belongs to " + modName(id.getNamespace());
    }

    private static boolean isMod(String id) {
        ModList mods = ModList.get();
        return mods != null && mods.isLoaded(id);
    }

    private static String modName(String id) {
        ModList mods = ModList.get();
        return mods == null ? id : mods.getModContainerById(id)
                .map(mod -> mod.getModInfo().getDisplayName() + " (" + id + " " + mod.getModInfo().getVersion() + ")")
                .orElse(id);
    }

    private static String describe(Throwable t) {
        Throwable root = ErrorSource.rootOf(t);
        String msg = oneLine(root.getMessage());
        return msg == null ? root.getClass().getName() : root.getClass().getSimpleName() + ": " + msg;
    }

    private static String origin(Throwable t) {
        ErrorSource source = ErrorSource.find(t, GuardLog::isMod);
        return (source.modId() == null ? "" : " from " + modName(source.modId()))
                + (source.frame() == null ? "" : " at " + place(source.frame()));
    }

    private static String place(StackTraceElement frame) {
        return frame.getClassName() + "." + frame.getMethodName()
                + (frame.getFileName() == null ? "" : "(" + frame.getFileName()
                        + (frame.getLineNumber() < 0 ? "" : ":" + frame.getLineNumber()) + ")");
    }

    private static String oneLine(String msg) {
        if (msg == null) {
            return null;
        }
        String flat = msg.replaceAll("\\s+", " ").trim();
        return flat.length() > 300 ? flat.substring(0, 300) + "..." : flat;
    }

    static String signatureOf(Throwable t) {
        Throwable root = ErrorSource.rootOf(t);
        StringBuilder key = new StringBuilder(root.getClass().getName());
        StackTraceElement[] frames = root.getStackTrace();
        for (int i = 0; i < frames.length && i < 4; i++) {
            key.append('|').append(frames[i].getClassName()).append('.').append(frames[i].getMethodName());
        }
        return key.toString();
    }
}
