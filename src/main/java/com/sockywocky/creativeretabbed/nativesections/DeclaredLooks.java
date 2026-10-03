package com.sockywocky.creativeretabbed.nativesections;

import com.sockywocky.creativeretabbed.GuardLog;

import net.minecraft.resources.ResourceLocation;

public final class DeclaredLooks {

    // Look source
    public interface Source {
        DeclaredLook lookFor(ResourceLocation sectionId);
    }

    // State
    private static volatile Source source;

    // Construction
    private DeclaredLooks() {
    }

    // Installing and looking up
    public static void install(Source next) {
        source = next;
    }

    public static DeclaredLook of(ResourceLocation id) {
        Source current = source;
        if (current == null || id == null) {
            return null;
        }
        try {
            return current.lookFor(id);
        } catch (RuntimeException e) {
            GuardLog.report("declared look lookup failed for " + id, e);
            return null;
        }
    }
}
