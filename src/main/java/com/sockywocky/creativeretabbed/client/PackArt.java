package com.sockywocky.creativeretabbed.client;

import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

final class PackArt {

    // Construction
    private PackArt() {}

    // Queries
    static boolean fromPack(ResourceLocation location) {
        return Minecraft.getInstance().getResourceManager().getResource(location)
                .map(Resource::sourcePackId)
                .map(id -> !stock(id))
                .orElse(false);
    }

    // Pixel sampling
    static int sample(ResourceLocation location, int referenceWidth, int x, int y, int fallback) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(location);
                NativeImage image = NativeImage.read(in)) {
            float scale = image.getWidth() / (float) referenceWidth;
            int px = Math.min(image.getWidth() - 1, Math.round(x * scale));
            int py = Math.min(image.getHeight() - 1, Math.round(y * scale));
            int abgr = image.getPixelRGBA(px, py);
            return (abgr & 0xFF00FF00) | ((abgr >>> 16) & 0xFF) | ((abgr & 0xFF) << 16);
        } catch (Exception e) {
            return fallback;
        }
    }

    // Helpers
    private static boolean stock(String packId) {
        return packId.equals("vanilla") || packId.equals("mod_resources") || packId.equals("fabric")
                || (packId.startsWith("mod/") && packId.indexOf(':') < 0);
    }
}
