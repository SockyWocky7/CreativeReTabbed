package com.sockywocky.creativeretabbed;

import net.minecraft.resources.ResourceLocation;

public final class LoconauticsSupport {
    // Constants
    public static final ResourceLocation TAB = ResourceLocation.fromNamespaceAndPath("loconautics", "main");
    private static final String FEATURES = "com.lycoris.loconautics.common.experimental.ExperimentalFeature";

    private LoconauticsSupport() {}

    public static boolean isSplitTab(ResourceLocation id) {
        return TAB.equals(id) && (enabled("boilerworks") || enabled("dieselworks"));
    }

    private static boolean enabled(String key) {
        try {
            Class<?> type = Class.forName(FEATURES);
            Object feature = type.getMethod("byKey", String.class).invoke(null, key);
            return feature != null && (boolean) type.getMethod("enabled").invoke(feature);
        } catch (ClassNotFoundException absent) {
            return false;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            GuardLog.report("could not read Loconautics' experimental features", failure);
            return false;
        }
    }
}
