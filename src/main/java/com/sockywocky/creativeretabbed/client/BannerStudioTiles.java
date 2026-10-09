package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileRaster;
import com.sockywocky.creativeretabbed.client.bannerstudio.TileSet;
import com.sockywocky.creativeretabbed.client.bannerstudio.WallLayout;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class BannerStudioTiles implements TileSet {
    // Constants
    private static final int ATLAS_W = 2048;
    private static final int ATLAS_H = 2048;
    private static final int PAD = 1;
    private static final int CACHE_LIMIT = 2048;
    // State
    private static int wanted;

    // Cache
    private static final Map<String, Tile> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Tile> eldest) {
            return size() > Math.max(CACHE_LIMIT, wanted);
        }
    };
    private static final Set<String> FAILED = new HashSet<>();

    // Cache control
    public static void invalidateAll() {
        CACHE.clear();
        FAILED.clear();
    }

    // Lookup
    int widthOf(String name) {
        return Minecraft.getInstance().font.width(name) + TileRaster.CROP_EXTRA;
    }

    @Override
    public Tile get(String name) {
        return CACHE.get(name);
    }

    // Batching
    boolean ready(Collection<String> names) {
        for (String name : names) {
            if (!CACHE.containsKey(name) && !FAILED.contains(name)) {
                return false;
            }
        }
        return true;
    }

    boolean ensure(Collection<String> names) {
        wanted = names.size();
        List<String> missing = new ArrayList<>();
        for (String name : names) {
            if (!CACHE.containsKey(name) && !FAILED.contains(name)) {
                missing.add(name);
            }
        }
        if (!missing.isEmpty()) {
            renderBatch(missing);
        }
        return ready(names);
    }

    // Atlas rendering
    private record Slot(String name, int x, int y, int w) {}

    private void renderBatch(List<String> missing) {
        Font font = Minecraft.getInstance().font;
        List<Slot> slots = new ArrayList<>();
        int x = 0;
        int y = 0;
        int rowPitch = WallLayout.ROW_H + PAD;
        for (String name : missing) {
            int w = font.width(name) + TileRaster.CROP_EXTRA;
            if (x > 0 && x + w > ATLAS_W) {
                x = 0;
                y += rowPitch;
            }
            if (y + rowPitch > ATLAS_H) {
                break;
            }
            slots.add(new Slot(name, x, y, Math.min(w, ATLAS_W)));
            x += w + PAD;
        }
        if (slots.isEmpty()) {
            return;
        }
        int height = y + rowPitch;
        NativeImage image;
        try (GlScope scope = GlScope.capture()) {
            image = render(ATLAS_W, height, slots, font);
        } catch (Exception e) {
            ReTabbed.LOGGER.warn("[CRT] banner studio failed to render {} name masks", slots.size(), e);
            for (Slot s : slots) {
                FAILED.add(s.name());
            }
            return;
        }
        try {
            for (Slot s : slots) {
                boolean[] text = new boolean[s.w() * WallLayout.ROW_H];
                for (int ty = 0; ty < WallLayout.ROW_H; ty++) {
                    for (int tx = 0; tx < s.w(); tx++) {
                        int abgr = image.getPixelRGBA(s.x() + tx, s.y() + ty);
                        text[ty * s.w() + tx] = (abgr & 0xFF) > 127;
                    }
                }
                CACHE.put(s.name(), new Tile(s.w(), WallLayout.ROW_H, text));
            }
        } finally {
            image.close();
        }
    }

    private NativeImage render(int width, int height, List<Slot> slots, Font font) {
        Minecraft mc = Minecraft.getInstance();
        TextureTarget target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            target.setClearColor(0f, 0f, 0f, 1f);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, width, height, 0.0F, 1000.0F, 3000.0F),
                    VertexSorting.ORTHOGRAPHIC_Z);
            modelView.translation(0.0F, 0.0F, -2000.0F);
            RenderSystem.applyModelViewMatrix();
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            for (Slot s : slots) {
                g.drawString(font, s.name(), s.x() + TileRaster.TEXT_X, s.y() + TileRaster.TEXT_Y, 0xFFFFFFFF, false);
            }
            g.flush();
            target.unbindWrite();
            return Screenshot.takeScreenshot(target);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            target.destroyBuffers();
        }
    }
}
