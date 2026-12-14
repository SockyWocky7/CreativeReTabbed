package com.sockywocky.creativeretabbed.client.nativesections;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.ShippedBanners;
import com.sockywocky.creativeretabbed.nativesections.BannerMatcher;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.NativeColors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;

public final class RowBanners {
    public static final ResourceLocation LOCONAUTICS = ResourceLocation.fromNamespaceAndPath("loconautics", "main");

    record Banner(ResourceLocation id, DeclaredLook look) {}

    private RowBanners() {}

    static DeclaredLook match(ResourceLocation tab, List<ItemStack> items) {
        String namespace = tab.getNamespace();
        List<ResourceLocation> art = ShippedBanners.candidatesFor(namespace);
        if (art.isEmpty()) return null;
        List<String> names = items.stream().map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()))
                .filter(id -> id != null && namespace.equals(id.getNamespace())).map(ResourceLocation::getPath).toList();
        BannerMatcher.Match match = BannerMatcher.unique(art.stream().map(ResourceLocation::getPath).toList(), names);
        if (match == null) return null;
        String key = "creative_section." + namespace + "." + match.key();
        Component title = Language.getInstance().has(key) ? Component.translatable(key) : null;
        ResourceLocation matched = art.stream().filter(a -> a.getPath().equals(match.path())).findFirst()
                .orElse(tab.withPath(match.path()));
        return new DeclaredLook(title, BannerTextures.shippedRef(matched), false,
                null, null, null, null, null, null, null);
    }

    static Map<Integer, Banner> read(ResourceLocation tab) {
        if (!LOCONAUTICS.equals(tab)) {
            return Map.of();
        }
        Map<Integer, Banner> rows = new HashMap<>();
        try {
            Class<?> registry = Class.forName("com.lycoris.loconautics.common.creative.CreativeSections");
            ResourceLocation main = tab.withPath("banner");
            rows.put(0, new Banner(tab, new DeclaredLook(null, BannerTextures.nativeRef(main), true, null,
                    0xFFF2E4C8, 0xFF8C3A2A, NativeColors.NATIVE_SPLIT, true, NativeColors.shadowOf(0xFF8C3A2A),
                    0xC0140F0C)));
            for (Object section : (Iterable<?>) registry.getMethod("all").invoke(null)) {
                Class<?> type = section.getClass();
                int row = (int) type.getMethod("row").invoke(section);
                if (row < 0) continue;
                Component title = (Component) type.getMethod("title").invoke(section);
                ResourceLocation sprite = (ResourceLocation) type.getMethod("sprite").invoke(section);
                String ref = BannerTextures.shippedRef(BannerTextures.nativeTexturePath(sprite));
                rows.put(row, new Banner(sprite, new DeclaredLook(title, ref, false, null,
                        0xFFFFFFFF, null, null, true, null, null)));
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            GuardLog.report("Could not read native banner metadata for " + tab, failure);
        }
        return rows;
    }
}
