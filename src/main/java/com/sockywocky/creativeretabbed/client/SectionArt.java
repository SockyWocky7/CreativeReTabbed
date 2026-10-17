package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;

public final class SectionArt {

    // Construction
    private SectionArt() {}

    // Lookups
    public static String refFor(ResourceLocation id) {
        return Config.bannerRefFor(id);
    }

    public static ResourceLocation textureFor(ResourceLocation id) {
        String ref = refFor(id);
        return ref == null ? null : BannerTextures.resolve(ref);
    }

    // Mod supplied art
    public static String modSuppliedRef(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.bannerRef() != null) {
            return declared.bannerRef();
        }
        for (String ref : Config.extraPoolFor(id)) {
            if (fromOwningMod(ref)) {
                return ref;
            }
        }
        return null;
    }

    // Curated pools
    public static String curatedRef(ResourceLocation id) {
        List<String> pool = BannerPools.poolFor(id);
        return pool.isEmpty() ? null : pool.get(0);
    }

    // Helpers
    private static boolean fromOwningMod(String ref) {
        return (BannerTextures.isNativeRef(ref) || BannerTextures.isShippedRef(ref))
                && BannerTextures.resolve(ref) != null;
    }
}
