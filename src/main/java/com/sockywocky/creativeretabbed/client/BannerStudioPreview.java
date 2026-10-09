package com.sockywocky.creativeretabbed.client;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.client.bannerstudio.Compositor;
import com.sockywocky.creativeretabbed.client.bannerstudio.StudioDoc;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileSet;
import com.sockywocky.creativeretabbed.client.bannerstudio.WallLayout;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

final class BannerStudioPreview {
    // Types
    private record Result(int[] argb, int w, int h, int generation) {}

    // Constants
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "banner_studio/preview");

    // State
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CRT Banner Studio preview");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger generation = new AtomicInteger();
    private final AtomicReference<Result> finished = new AtomicReference<>();
    private volatile int running = -1;
    private DynamicTexture texture;
    private int texW;
    private int texH;
    private int shown = -1;

    // Requests
    void request(StudioDoc doc, WallLayout layout, TileSet tiles, int w, int h) {
        int gen = generation.incrementAndGet();
        worker.execute(() -> {
            if (generation.get() != gen) {
                return;
            }
            running = gen;
            try {
                int[] px = Compositor.compose(doc, layout, tiles, w, h, Compositor.Quality.PREVIEW,
                        () -> generation.get() != gen);
                if (px != null) {
                    finished.set(new Result(px, w, h, gen));
                }
            } catch (RuntimeException e) {
                ReTabbed.LOGGER.warn("[CRT] banner studio preview failed", e);
            } finally {
                running = -1;
            }
        });
    }

    // Texture upload and access
    ResourceLocation texture() {
        Result r = finished.getAndSet(null);
        if (r != null) {
            upload(r);
        }
        return texture == null ? null : ID;
    }

    private void upload(Result r) {
        Minecraft mc = Minecraft.getInstance();
        if (texture == null || texW != r.w() || texH != r.h()) {
            if (texture != null) {
                mc.getTextureManager().release(ID);
            }
            texture = new DynamicTexture(new NativeImage(r.w(), r.h(), false));
            mc.getTextureManager().register(ID, texture);
            texW = r.w();
            texH = r.h();
        }
        NativeImage pixels = texture.getPixels();
        if (pixels == null) {
            return;
        }
        int[] src = r.argb();
        for (int y = 0; y < r.h(); y++) {
            for (int x = 0; x < r.w(); x++) {
                int c = src[y * r.w() + x];
                pixels.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c & 0xFF) << 16) | ((c >> 16) & 0xFF));
            }
        }
        texture.upload();
        shown = r.generation();
    }

    // Size
    int textureWidth() {
        return texW;
    }

    int textureHeight() {
        return texH;
    }

    // Shutdown
    void close() {
        generation.incrementAndGet();
        worker.shutdownNow();
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(ID);
            texture = null;
        }
    }
}
