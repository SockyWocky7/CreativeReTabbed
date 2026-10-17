package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class BannerScreenshot {

    // Constants
    private static final int SCALE = 8;
    private static final int TEXT_MARGIN = 1;

    // Construction
    private BannerScreenshot() {}

    // Folder access
    private static Path folder(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("screenshots").resolve("banner screenshots");
    }

    public static void openFolder() {
        try {
            Path dir = folder(Minecraft.getInstance());
            Files.createDirectories(dir);
            Util.getPlatform().openPath(dir);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to open banner screenshots folder", e);
            Feedback.error(Component.translatable("creativeretabbed.banner.screenshot.folderFailed"));
        }
    }

    // Crop region
    public record Crop(int x1, int y1, int x2, int y2) {
        Crop grow(int by) {
            return new Crop(x1 - by, y1 - by, x2 + by, y2 + by);
        }
    }

    // Capturing
    public static void capture(int contentWidth, int contentHeight, String label, Consumer<GuiGraphics> draw) {
        capture(contentWidth, contentHeight, label, null, draw);
    }

    public static void captureText(int contentWidth, int contentHeight, String label, Crop textBox,
            Consumer<GuiGraphics> draw) {
        capture(contentWidth, contentHeight, label, textBox.grow(TEXT_MARGIN), draw);
    }

    private static void capture(int contentWidth, int contentHeight, String label, Crop crop,
            Consumer<GuiGraphics> draw) {
        Minecraft mc = Minecraft.getInstance();
        int width = contentWidth * SCALE;
        int height = contentHeight * SCALE;

        NativeImage image;
        try (GlScope scope = GlScope.capture()) {
            image = renderToImage(mc, width, height, draw);
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] failed to render banner screenshot", e);
            Feedback.error(Component.translatable("creativeretabbed.banner.screenshot.failed"));
            return;
        }
        if (crop != null) {
            NativeImage full = image;
            image = cropped(full, crop);
            full.close();
        }

        try {
            Path dir = folder(mc);
            Files.createDirectories(dir);
            Path file = dedupedFile(dir, sanitize(label) + (crop != null ? "_text" : "_banner"));
            AtomicFiles.write(file, image.asByteArray());
            mc.keyboardHandler.setClipboard(file.toAbsolutePath().toString());
            Feedback.info(Component.translatable("creativeretabbed.banner.screenshot.success"));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to save banner screenshot", e);
            Feedback.error(Component.translatable("creativeretabbed.banner.screenshot.failed"));
        } finally {
            image.close();
        }
    }

    // Offscreen rendering
    private static NativeImage renderToImage(Minecraft mc, int width, int height, Consumer<GuiGraphics> draw) {
        TextureTarget target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            target.bindWrite(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setProjectionMatrix(
                    new Matrix4f().setOrtho(0.0F, width, height, 0.0F, 1000.0F, 3000.0F),
                    VertexSorting.ORTHOGRAPHIC_Z);
            modelView.translation(0.0F, 0.0F, -2000.0F);
            RenderSystem.applyModelViewMatrix();

            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            g.pose().pushPose();
            g.pose().scale(SCALE, SCALE, SCALE);
            TwoToneText.setRenderTarget(height, SCALE);
            try {
                draw.accept(g);
            } finally {
                TwoToneText.clearRenderTarget();
            }
            g.pose().popPose();
            g.flush();

            target.unbindWrite();
            return Screenshot.takeScreenshot(target);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            target.destroyBuffers();
        }
    }

    // Cropping
    private static NativeImage cropped(NativeImage full, Crop crop) {
        int x1 = Math.max(0, crop.x1() * SCALE);
        int y1 = Math.max(0, crop.y1() * SCALE);
        int x2 = Math.min(full.getWidth(), crop.x2() * SCALE);
        int y2 = Math.min(full.getHeight(), crop.y2() * SCALE);
        int w = Math.max(1, x2 - x1);
        int h = Math.max(1, y2 - y1);
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setPixelRGBA(x, y, full.getPixelRGBA(x1 + x, y1 + y));
            }
        }
        return out;
    }

    // File naming
    private static Path dedupedFile(Path dir, String stem) {
        Path file = dir.resolve(stem + ".png");
        int suffix = 2;
        while (Files.exists(file)) {
            file = dir.resolve(stem + "_" + suffix + ".png");
            suffix++;
        }
        return file;
    }

    private static String sanitize(String raw) {
        String stem = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return stem.isEmpty() ? "banner" : stem;
    }
}
