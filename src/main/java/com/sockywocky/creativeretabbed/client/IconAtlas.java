package com.sockywocky.creativeretabbed.client;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class IconAtlas {

    // Constants
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, "icon_atlas");

    private static final int ATLAS = 2048;
    private static final int ICON = 16;
    private static final int GUTTER = 2;
    private static final int UPLOAD_BUDGET = 24;
    private static final int COLOR_AND_DEPTH = 16640;
    private static final float QUAD_Z = 150f;

    // State
    private static RenderTarget target;
    private static boolean registered;
    private static boolean failed;
    private static boolean suspended;

    // Tile layout
    private static int tile;
    private static int pitch;
    private static int cols;
    private static int capacity;
    private static int builtForScale;

    // Item equality
    private static final Hash.Strategy<ItemStack> SAME_ICON = new Hash.Strategy<>() {
        @Override
        public int hashCode(ItemStack stack) {
            return stack == null ? 0 : 31 * stack.getItem().hashCode() + stack.getComponentsPatch().hashCode();
        }

        @Override
        public boolean equals(ItemStack a, ItemStack b) {
            if (a == b) {
                return true;
            }
            return a != null && b != null && a.getItem() == b.getItem()
                    && a.getComponentsPatch().equals(b.getComponentsPatch());
        }
    };
    private static final float ITEM_Z = 150f;
    private static final int MAX_TILES = 8192;

    // Cached tile
    private static final class Tile {
        final ItemStack stack;
        final boolean live;
        int slot = -1;
        long used;
        boolean queued;

        Tile(ItemStack stack, boolean live) {
            this.stack = stack;
            this.live = live;
        }
    }

    // Tile storage
    private static final Map<ItemStack, Tile> tiles = new Object2ObjectOpenCustomHashMap<>(SAME_ICON);
    private static final ArrayDeque<Tile> pending = new ArrayDeque<>();
    private static int nextSlot;
    private static long useClock;

    // Quad batch
    private static int[] quads = new int[512 * 3];
    private static int quadCount;

    // Construction
    private IconAtlas() {}

    // Invalidation
    public static void invalidate() {
        tiles.clear();
        pending.clear();
        nextSlot = 0;
        quadCount = 0;
        if (target != null) {
            try {
                target.destroyBuffers();
            } catch (Throwable ignored) {
            }
            target = null;
        }
        builtForScale = 0;
    }

    // Gating
    private static boolean enabled() {
        return !failed && !suspended && Config.cacheItemIcons() && RenderSystem.isOnRenderThread();
    }

    private static boolean enabled(Config.IconSurface surface) {
        return !failed && !suspended && Config.cacheIcons(surface) && RenderSystem.isOnRenderThread();
    }

    static void suspend(boolean value) {
        suspended = value;
    }

    // Failure handling
    private static void fail(Throwable t) {
        if (!failed) {
            failed = true;
            ReTabbed.LOGGER.warn("[CRT] icon cache disabled after a render failure", t);
        }
        invalidate();
    }

    // Atlas setup
    private static boolean ensure() {
        int scale = Math.max(1, Math.min(4, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale())));
        if (target != null && builtForScale == scale) {
            return true;
        }
        if (target != null) {
            invalidate();
        }
        tile = ICON * scale;
        pitch = tile + GUTTER;
        cols = ATLAS / pitch;
        capacity = cols * cols;
        try (GlScope scope = GlScope.capture()) {
            target = new TextureTarget(ATLAS, ATLAS, true, Minecraft.ON_OSX);
            target.setClearColor(0f, 0f, 0f, 0f);
            target.setFilterMode(9728);
            target.clear(Minecraft.ON_OSX);
        }
        if (!registered) {
            registered = true;
            Minecraft.getInstance().getTextureManager().register(TEXTURE, new AtlasTexture());
        }
        builtForScale = scale;
        return true;
    }

    // Slot allocation
    private static int allocate(Tile requester) {
        if (nextSlot < capacity) {
            return nextSlot++;
        }
        Tile victim = null;
        for (Tile tile : tiles.values()) {
            if (tile.slot >= 0 && tile != requester && (victim == null || tile.used < victim.used)) {
                victim = tile;
            }
        }
        if (victim == null) {
            return -1;
        }
        int slot = victim.slot;
        victim.slot = -1;
        return slot;
    }

    // Uploading
    public static void uploadPending(GuiGraphics g) {
        if (!enabled() || pending.isEmpty()) {
            return;
        }
        try {
            if (!ensure()) {
                return;
            }
            g.flush();
            try (GlScope scope = GlScope.capture()) {
                uploadBatch(g);
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void uploadBatch(GuiGraphics g) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        target.bindWrite(true);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setProjectionMatrix(
                new Matrix4f().setOrtho(0f, ATLAS, ATLAS, 0f, 1000f, 21000f),
                VertexSorting.ORTHOGRAPHIC_Z);
        modelView.pushMatrix();
        modelView.identity();
        modelView.translate(0f, 0f, -11000f);
        RenderSystem.applyModelViewMatrix();
        try {
            int budget = UPLOAD_BUDGET;
            while (!pending.isEmpty() && budget-- > 0) {
                Tile tile = pending.poll();
                tile.queued = false;
                int slot = allocate(tile);
                if (slot < 0) {
                    continue;
                }
                renderTile(g, tile.stack, slot);
                tile.slot = slot;
                tile.used = ++useClock;
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    // Slot geometry
    private static int tileX(int slot) {
        return (slot % cols) * pitch + GUTTER / 2;
    }

    private static int tileY(int slot) {
        return (slot / cols) * pitch + GUTTER / 2;
    }

    // Tile rendering
    private static void renderTile(GuiGraphics g, ItemStack stack, int slot) {
        int tx = tileX(slot);
        int ty = tileY(slot);

        RenderSystem.enableScissor(tx, ATLAS - ty - tile, tile, tile);
        RenderSystem.clearColor(0f, 0f, 0f, 0f);
        RenderSystem.clear(COLOR_AND_DEPTH, Minecraft.ON_OSX);

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.setIdentity();
        pose.translate(tx, ty, 0f);
        float scale = tile / (float) ICON;
        pose.scale(scale, scale, scale);
        try {
            SafeIcon.render(g, stack, 0, 0);
            g.flush();
        } finally {
            pose.popPose();
            RenderSystem.disableScissor();
        }
    }

    // Tile lookup
    private static Tile tileFor(ItemStack stack) {
        Tile tile = tiles.get(stack);
        if (tile != null) {
            return tile;
        }
        boolean live;
        try {
            live = stack.hasFoil() || stack.has(DataComponents.PROFILE)
                    || changesOverTime(Minecraft.getInstance().getItemRenderer().getItemModelShaper()
                            .getItemModel(stack), stack);
        } catch (Throwable t) {
            live = true;
        }
        if (tiles.size() >= MAX_TILES) {
            tiles.values().removeIf(old -> old.slot < 0 && !old.queued);
        }
        ItemStack key = stack.copyWithCount(1);
        tile = new Tile(key, live);
        tiles.put(key, tile);
        return tile;
    }

    // Animation detection
    private static boolean changesOverTime(BakedModel model, ItemStack stack) {
        if (model.getOverrides() != ItemOverrides.EMPTY) {
            return true;
        }
        if (model.isCustomRenderer()) {
            return IClientItemExtensions.of(stack).getCustomRenderer()
                    != Minecraft.getInstance().getItemRenderer().getBlockEntityRenderer();
        }
        List<BakedModel> passes = model.getRenderPasses(stack, true);
        for (BakedModel pass : passes) {
            if (pass != model && (pass.isCustomRenderer() || pass.getOverrides() != ItemOverrides.EMPTY)) {
                return true;
            }
            RandomSource random = RandomSource.create(42L);
            if (animated(pass.getQuads(null, null, random))) {
                return true;
            }
            for (Direction side : Direction.values()) {
                if (animated(pass.getQuads(null, side, random))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean animated(List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            if (quad.getSprite().contents().getUniqueFrames().limit(2).count() > 1) {
                return true;
            }
        }
        return false;
    }

    // Slot readiness
    private static int readySlot(ItemStack stack) {
        if (!ensure()) {
            return -1;
        }
        Tile tile = tileFor(stack);
        if (tile.live) {
            return -1;
        }
        if (tile.slot < 0) {
            if (!tile.queued && pending.size() < capacity) {
                tile.queued = true;
                pending.add(tile);
            }
            return -1;
        }
        tile.used = ++useClock;
        return tile.slot;
    }

    // Blend state
    private static float[] beginPremultiplied() {
        float[] saved = RenderSystem.getShaderColor().clone();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        float a = saved[3];
        if (a < 1f) {
            RenderSystem.setShaderColor(saved[0] * a, saved[1] * a, saved[2] * a, a);
        }
        return saved;
    }

    private static void endPremultiplied(float[] saved) {
        RenderSystem.setShaderColor(saved[0], saved[1], saved[2], saved[3]);
        RenderSystem.defaultBlendFunc();
    }

    // Drawing
    public static boolean drawUnit(PoseStack pose, ItemStack stack, Config.IconSurface surface) {
        if (!enabled(surface) || stack.isEmpty()) {
            return false;
        }
        try {
            int slot = readySlot(stack);
            if (slot < 0) {
                return false;
            }
            float tx = tileX(slot);
            float ty = tileY(slot);
            float u1 = tx / ATLAS;
            float u2 = (tx + tile) / ATLAS;
            float vTop = 1f - ty / ATLAS;
            float vBottom = 1f - (ty + tile) / ATLAS;
            RenderSystem.setShaderTexture(0, TEXTURE);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            float[] color = beginPremultiplied();
            Matrix4f matrix = pose.last().pose();
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(matrix, -0.5f, 0.5f, 0f).setUv(u1, vTop);
            buffer.addVertex(matrix, -0.5f, -0.5f, 0f).setUv(u1, vBottom);
            buffer.addVertex(matrix, 0.5f, -0.5f, 0f).setUv(u2, vBottom);
            buffer.addVertex(matrix, 0.5f, 0.5f, 0f).setUv(u2, vTop);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            endPremultiplied(color);
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    public static boolean draw(GuiGraphics g, ItemStack stack, int x, int y, Config.IconSurface surface) {
        if (!enabled(surface) || stack.isEmpty()) {
            return false;
        }
        try {
            int slot = readySlot(stack);
            if (slot < 0) {
                return false;
            }
            int tx = tileX(slot);
            int ty = tileY(slot);
            float[] color = beginPremultiplied();
            g.pose().pushPose();
            g.pose().translate(0f, 0f, ITEM_Z);
            g.blit(TEXTURE, x, y, ICON, ICON, tx, ATLAS - ty, tile, -tile, ATLAS, ATLAS);
            g.pose().popPose();
            endPremultiplied(color);
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    // Quad batching
    public static boolean queue(ItemStack stack, int x, int y, Config.IconSurface surface) {
        if (!enabled(surface) || stack.isEmpty()) {
            return false;
        }
        try {
            int slot = readySlot(stack);
            if (slot < 0) {
                return false;
            }
            if (quadCount * 3 + 3 > quads.length) {
                int[] grown = new int[quads.length * 2];
                System.arraycopy(quads, 0, grown, 0, quads.length);
                quads = grown;
            }
            int base = quadCount * 3;
            quads[base] = x;
            quads[base + 1] = y;
            quads[base + 2] = slot;
            quadCount++;
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    // Quad flushing
    public static void flushQuads(GuiGraphics g) {
        if (quadCount == 0) {
            return;
        }
        try {
            g.flush();
            try (GlScope scope = GlScope.capture()) {
                paintQuads(g);
            }
        } catch (Throwable t) {
            fail(t);
        } finally {
            quadCount = 0;
        }
    }

    private static void paintQuads(GuiGraphics g) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        beginPremultiplied();
        RenderSystem.enableDepthTest();

        Matrix4f matrix = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < quadCount; i++) {
            int base = i * 3;
            float x1 = quads[base];
            float y1 = quads[base + 1];
            float x2 = x1 + ICON;
            float y2 = y1 + ICON;
            int slot = quads[base + 2];
            float tx = tileX(slot);
            float ty = tileY(slot);
            float u1 = tx / ATLAS;
            float u2 = (tx + tile) / ATLAS;
            float v1 = 1f - ty / ATLAS;
            float v2 = 1f - (ty + tile) / ATLAS;
            buffer.addVertex(matrix, x1, y1, QUAD_Z).setUv(u1, v1);
            buffer.addVertex(matrix, x1, y2, QUAD_Z).setUv(u1, v2);
            buffer.addVertex(matrix, x2, y2, QUAD_Z).setUv(u2, v2);
            buffer.addVertex(matrix, x2, y1, QUAD_Z).setUv(u2, v1);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    // Atlas texture view
    private static final class AtlasTexture extends AbstractTexture {
        @Override
        public void load(ResourceManager resourceManager) {
        }

        @Override
        public int getId() {
            return target == null ? 0 : target.getColorTextureId();
        }

        @Override
        public void releaseId() {
        }

        @Override
        public void close() {
        }
    }
}
