package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.resources.ResourceLocation;

final class EditorImageImports {
    private final Set<String> banners = new LinkedHashSet<>();
    private final Set<String> boxes = new LinkedHashSet<>();

    String importBanner(Path source) throws IOException {
        String ref = BannerTextures.importFile(source);
        if (BannerTextures.resolve(ref) == null) {
            BannerTextures.deleteFile(ref);
            throw new IOException("Could not read banner image: " + source);
        }
        banners.add(ref);
        return ref;
    }

    String importBox(Path source) throws IOException {
        String ref = BoxTextures.importFile(source);
        if (BoxTextures.resolve(ref) == null) {
            BoxTextures.deleteFile(ref);
            throw new IOException("Could not read box image: " + source);
        }
        boxes.add(ref);
        return ref;
    }

    void includeBanners(Set<String> refs) {
        refs.addAll(banners);
    }

    void saveBannerPool(ResourceLocation section, Set<String> deleted) {
        for (String ref : banners) {
            if (!deleted.contains(ref)) {
                Config.addExtraPoolEntry(section, ref);
            }
        }
    }

    static void deleteSavedImages(Set<String> bannerRefs, Set<String> boxRefs) {
        Config.batch(() -> {
            for (String ref : bannerRefs) {
                if (BannerTextures.deleteFile(ref)) {
                    ResourceLocation texture = BannerTextures.uploadId(ref.substring(5));
                    Config.removeBannerReferences(ref);
                    Config.clearAnimatedBanner(texture);
                    if (Config.bannerAlwaysAnimates(texture)) {
                        Config.setBannerAlwaysAnimates(texture, false);
                    }
                }
            }
            for (String ref : boxRefs) {
                if (BoxTextures.deleteFile(ref)) {
                    Config.removeBoxReferences(ref);
                }
            }
        });
    }

    void keep() {
        banners.clear();
        boxes.clear();
    }

    void discard() {
        banners.forEach(BannerTextures::deleteFile);
        boxes.forEach(BoxTextures::deleteFile);
        keep();
    }
}
