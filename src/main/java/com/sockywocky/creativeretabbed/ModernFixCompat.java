package com.sockywocky.creativeretabbed;

import java.lang.reflect.Field;

import net.minecraft.world.item.CreativeModeTab;

public final class ModernFixCompat {
    // Reflection lookup
    private static final Field OLD_PARAMETERS = locate();

    private ModernFixCompat() {}

    private static Field locate() {
        try {
            Field f = CreativeModeTab.class.getDeclaredField("mfix$oldParameters");
            f.setAccessible(true);
            ReTabbed.LOGGER.debug(
                    "[CRT] ModernFix creative-tab build memoization detected; will clear it before collection passes");
            return f;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    // Clearing the cached build parameters
    public static void clearMemoizedParams(CreativeModeTab tab) {
        if (OLD_PARAMETERS == null) {
            return;
        }
        try {
            OLD_PARAMETERS.set(tab, null);
        } catch (IllegalAccessException ignored) {

        }
    }
}
