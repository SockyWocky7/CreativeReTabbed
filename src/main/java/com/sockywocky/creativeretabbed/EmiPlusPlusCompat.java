package com.sockywocky.creativeretabbed;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

public final class EmiPlusPlusCompat {
    // Constants
    private static final String MOD_ID = "emixx";
    private static final String CONTROLLER = "concerrox.minecraft.emiplusplus.creativetabs.CreativeTabController";

    // State
    private static boolean broken;

    private EmiPlusPlusCompat() {}

    // Reloading EMI++ tabs
    public static void refreshTabs() {
        if (broken || !ModList.get().isLoaded(MOD_ID)) {
            return;
        }
        try {
            Class<?> controller = Class.forName(CONTROLLER);
            Object instance = controller.getField("INSTANCE").get(null);
            Method reload = controller.getMethod("reload");
            reload.invoke(instance);
        } catch (Throwable t) {
            broken = true;
            GuardLog.report("could not ask EMI++ to re-read the creative tabs after organizing", t);
        }
    }
}
