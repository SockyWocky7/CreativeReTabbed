package com.sockywocky.creativeretabbed;

import java.util.regex.Pattern;

import net.minecraft.resources.ResourceLocation;

public final class LegacyIds {

    // Constants
    public static final String OLD_NAMESPACE = "createaddonorganizer";

    private static final Pattern OLD_TEXT = Pattern.compile("(?<!(?i:sockywocky7)/)" + OLD_NAMESPACE);

    private LegacyIds() {}

    // Id remapping
    public static ResourceLocation remap(ResourceLocation id) {
        if (id == null || !OLD_NAMESPACE.equals(id.getNamespace())) {
            return id;
        }
        return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, id.getPath());
    }

    public static ResourceLocation tryParse(String raw) {
        return raw == null ? null : remap(ResourceLocation.tryParse(raw));
    }

    // Text remapping
    public static String remapText(String text) {
        if (text == null || text.indexOf(OLD_NAMESPACE) < 0) {
            return text;
        }
        return OLD_TEXT.matcher(text).replaceAll(ReTabbed.MODID);
    }
}
