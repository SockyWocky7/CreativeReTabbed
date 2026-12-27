package com.sockywocky.creativeretabbed;

import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.neoforged.fml.ModLoadingException;
import net.neoforged.fml.ModLoadingIssue;

record ErrorSource(@Nullable String modId, @Nullable StackTraceElement frame) {

    // Finding the source
    static ErrorSource find(Throwable t, Predicate<String> isMod) {
        String listener = listenerMod(t);
        StackTraceElement outside = null;
        for (StackTraceElement frame : rootOf(t).getStackTrace()) {
            if (frame.getClassName().equals("net.neoforged.neoforge.event.EventHooks")
                    || frame.getClassName().equals("net.minecraft.world.item.CreativeModeTab")
                    && frame.getMethodName().contains("buildContents")) {
                break;
            }
            String mod = modOf(frame, isMod);
            if (mod != null) {
                return new ErrorSource(listener != null ? listener : mod, frame);
            }
            if (outside == null && !isPlatform(frame.getClassName())) {
                outside = frame;
            }
        }
        return new ErrorSource(listener, outside);
    }

    // Unwrapping
    static Throwable rootOf(Throwable t) {
        Throwable root = t;
        for (int depth = 0; depth < 50; depth++) {
            Throwable next = causeOf(root);
            if (next == null || next == root) {
                break;
            }
            root = next;
        }
        return root;
    }

    static Throwable withoutLoaderWrapper(Throwable t) {
        Throwable cause = t instanceof ModLoadingException ? causeOf(t) : null;
        return cause == null ? t : cause;
    }

    @Nullable
    private static Throwable causeOf(Throwable t) {
        if (t.getCause() == null && t instanceof ModLoadingException loading) {
            for (ModLoadingIssue issue : loading.getIssues()) {
                if (issue.cause() != null) {
                    return issue.cause();
                }
            }
        }
        return t.getCause();
    }

    @Nullable
    private static String listenerMod(Throwable t) {
        if (t instanceof ModLoadingException loading) {
            for (ModLoadingIssue issue : loading.getIssues()) {
                if (issue.affectedMod() != null) {
                    return issue.affectedMod().getModId();
                }
            }
        }
        return null;
    }

    // Reading stack frames
    @Nullable
    private static String modOf(StackTraceElement frame, Predicate<String> isMod) {
        String method = frame.getMethodName();
        if (method.indexOf('$') >= 0 && !method.startsWith("lambda$")) {
            for (String part : method.split("\\$")) {
                if (isAddon(part, isMod)) {
                    return part;
                }
            }
        }
        String module = frame.getModuleName();
        return isAddon(module, isMod) ? module : null;
    }

    private static boolean isAddon(@Nullable String id, Predicate<String> isMod) {
        return id != null && !id.isEmpty() && !id.equals("minecraft") && !id.equals("neoforge") && isMod.test(id);
    }

    private static boolean isPlatform(String cls) {
        return cls.startsWith("java.") || cls.startsWith("jdk.") || cls.startsWith("sun.")
                || cls.startsWith("com.google.") || cls.startsWith("com.mojang.")
                || cls.startsWith("net.minecraft.") || cls.startsWith("net.neoforged.")
                || cls.startsWith("cpw.mods.") || cls.startsWith("com.sockywocky.");
    }
}
