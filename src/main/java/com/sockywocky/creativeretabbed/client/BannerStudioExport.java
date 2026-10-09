package com.sockywocky.creativeretabbed.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.platform.NativeImage;
import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.client.bannerstudio.Compositor;
import com.sockywocky.creativeretabbed.client.bannerstudio.StudioDoc;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileSet;
import com.sockywocky.creativeretabbed.client.bannerstudio.WallLayout;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

final class BannerStudioExport {

    // State
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    // Construction
    private BannerStudioExport() {}

    // Starting and status
    static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots").resolve("banner studio");
    }

    static boolean running() {
        return RUNNING.get();
    }

    static boolean start(StudioDoc doc, WallLayout layout, TileSet tiles) {
        if (!RUNNING.compareAndSet(false, true)) {
            Feedback.error(Component.translatable(BannerStudioFlyouts.K + "export.busy"));
            return false;
        }
        Path dir = folder();
        Thread thread = new Thread(() -> run(doc, layout, tiles, dir), "CRT Banner Studio export");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    // Export worker
    private static void run(StudioDoc doc, WallLayout layout, TileSet tiles, Path dir) {
        Minecraft mc = Minecraft.getInstance();
        try {
            int w = doc.canvasW();
            int h = doc.canvasH();
            int[] pixels = Compositor.compose(doc, layout, tiles, w, h, Compositor.Quality.EXPORT, () -> false);
            Files.createDirectories(dir);
            Path file = dedupe(dir, BannerStudioStore.fileStem(doc.name()) + "_" + w + "x" + h);
            try (NativeImage image = new NativeImage(w, h, false)) {
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int argb = pixels[y * w + x];
                        image.setPixelRGBA(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF));
                    }
                }
                AtomicFiles.write(file, image.asByteArray());
            }
            String path = file.toAbsolutePath().toString();
            mc.execute(() -> {
                mc.keyboardHandler.setClipboard(path);
                Feedback.info(Component.translatable(BannerStudioFlyouts.K + "export.done",
                        file.getFileName().toString()));
            });
        } catch (Exception | OutOfMemoryError e) {
            ReTabbed.LOGGER.warn("[CRT] banner studio export failed", e);
            mc.execute(() -> Feedback.error(Component.translatable(BannerStudioFlyouts.K + "export.failed")));
        } finally {
            RUNNING.set(false);
        }
    }

    // Helpers
    private static Path dedupe(Path dir, String stem) {
        Path file = dir.resolve(stem + ".png");
        int suffix = 2;
        while (Files.exists(file)) {
            file = dir.resolve(stem + "_" + suffix + ".png");
            suffix++;
        }
        return file;
    }
}
