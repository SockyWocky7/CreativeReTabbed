package com.sockywocky.creativeretabbed.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.Window;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeBannerPainter;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;

public final class SectionBanner {

    // Construction
    private SectionBanner() {}

    // Constants
    public static final int WIDTH = 160;
    public static final int HEIGHT = 16;
    public static final int ROW_H = 18;

    private static boolean forcePlaying;

    // Caches
    private static final Map<String, Component> CLAMPED_TITLES = new HashMap<>();

    public static void playing(Runnable draw) {
        forcePlaying = true;
        try {
            draw.run();
        } finally {
            forcePlaying = false;
        }
    }

    public static boolean forcedPlaying() {
        return forcePlaying;
    }

    // Drawing
    public static void draw(GuiGraphics g, Font font, int topLeftX, int topLeftY, ResourceLocation id,
            Component title, ColorSpec bannerColor, ResourceLocation texture, ColorSpec textColor,
            boolean bevels) {
        int x1 = topLeftX + 1;
        int x2 = x1 + WIDTH;
        int contentTop = topLeftY + 1;
        boolean screenshot = TwoToneText.renderTargetActive();
        int contentBottom = contentTop + HEIGHT;

        if (bevels) {
            drawGridBridge(g, topLeftX, topLeftY);
        }

        if (texture != null) {
            var anim = BannerAnimation.get(texture);
            float v = 0f;
            int texHeight = BannerTextures.HEIGHT;
            if (anim.isPresent()) {
                boolean hovered = forcePlaying || isHoveredNow(x1, contentTop);
                int frame = screenshot ? 0
                        : BannerAnimation.currentFrame(texture, anim.get(), hovered);
                v = frame * BannerTextures.HEIGHT;
                texHeight = anim.get().frameCount() * BannerTextures.HEIGHT;
            }
            reportOnce(id, texture, anim, x1, contentTop, textColor, Config.textSecondaryColorFor(id),
                    Config.twoToneSplitFor(id));
            g.blit(texture, x1, contentTop, WIDTH, HEIGHT, 0f, v,
                    BannerTextures.WIDTH, HEIGHT, BannerTextures.WIDTH, texHeight);
        } else {
            BannerFill.draw(g, x1, contentTop, x2, contentBottom, bannerColor);
        }

        drawTitle(g, font, topLeftX, topLeftY, id, title, textColor, texture);
    }

    static final int TITLE_X = 5;
    static final int TITLE_Y = 4;

    record TitlePosition(int x, int y) {
        int width(float cutoff) {
            return Math.round((WIDTH - x - 3) * cutoff);
        }
    }

    private static final TitlePosition DEFAULT_POSITION = new TitlePosition(TITLE_X, TITLE_Y);

    static TitlePosition positionFor(BakedTitle.Style detected) {
        if (detected == null) return DEFAULT_POSITION;
        return new TitlePosition(Math.max(4, detected.x()), Math.clamp(detected.y(), 3, 5));
    }

    static TitlePosition titlePosition(ResourceLocation texture) {
        return texture == null ? DEFAULT_POSITION : positionFor(BannerTextures.detectedTitle(texture));
    }

    private static void drawTitle(GuiGraphics g, Font font, int x, int y, ResourceLocation id,
            Component title, ColorSpec textColor, ResourceLocation texture) {
        TitlePosition position = titlePosition(texture);
        int textX = x + 1 + position.x();
        int textY = y + 1 + position.y();
        int viewAvailable = position.width(Config.scrollCutoffFor(id));
        int viewMaxX = textX + viewAvailable;
        Component shown = TwoToneText.renderTargetActive() ? clampedTitle(font, title, viewAvailable) : title;
        if (Config.tintedTextBoxFor(id)) {
            int w = Math.min(viewAvailable, font.width(shown));
            ResourceLocation boxTexture = BoxTextures.resolve(Config.boxTextureRefFor(id));
            BoxTextures.draw(g, boxTexture, textX - 4, textY - 3, textX + w + 3, textY + 9 + 2,
                    Config.boxColorFor(id), Config.boxDarkenFor(id), Config.boxOpacityFor(id));
        }
        TwoToneText.draw(g, font, shown, textX, textY, viewMaxX, lookFor(id, textColor));
    }

    // Grid bridge
    public static void drawGridBridge(GuiGraphics g, int topLeftX, int topLeftY) {
        if (!Config.gridBridge()) {
            return;
        }
        int x1 = topLeftX + 1;
        int x2 = x1 + WIDTH;
        g.fill(x1 - 1, topLeftY, x2, topLeftY + 1, MenuPixels.shadow());
        g.fill(x1, topLeftY + ROW_H - 1, x2 + 1, topLeftY + ROW_H, MenuPixels.highlight());
    }

    // Text look
    public static TwoToneText.Look lookFor(ResourceLocation id, ColorSpec textColor) {
        boolean shadowOn = Config.titleTextShadow(id);
        ColorSpec manual = shadowOn ? Config.textShadowSpecFor(id) : null;
        boolean vanillaShadow = shadowOn && manual == null;
        if (manual != null && !manual.isGradient() && (manual.color1() >>> 24) == 0) {
            manual = null;
        }
        int[] offset = Config.textShadowOffset(id);
        return new TwoToneText.Look(textColor, Config.textSecondaryColorFor(id), Config.twoToneSplitFor(id),
                vanillaShadow, manual, offset[0], offset[1], Config.textOutlineColorFor(id),
                Config.textOutlineSquare(id));
    }

    // Drawing by id
    public static void drawResolved(GuiGraphics g, Font font, int topLeftX, int topLeftY,
            ResourceLocation id, Component title) {
        drawFor(g, font, topLeftX, topLeftY, id, title, false);
    }

    public static void drawFor(GuiGraphics g, Font font, int topLeftX, int topLeftY, ResourceLocation id,
            Component title, boolean bevels) {
        Section<?> foreign = Config.hasStyleOverride(id) ? null : ForeignSections.find(id);
        if (foreign != null && (title == null || title.getString().equals(CrtSection.titleOf(foreign).getString()))) {
            foreign.render(g, font, topLeftX, topLeftY);
            return;
        }
        drawRef(g, font, topLeftX, topLeftY, id, title, SectionArt.refFor(id), Config.bannerColorFor(id),
                Config.textColorFor(id), bevels);
    }

    public static void drawSection(GuiGraphics g, Font font, int topLeftX, int topLeftY, Section<?> section,
            boolean bevels, Runnable foreignDraw) {
        String name = section instanceof CrtSection ? null : Config.sectionNameOverride(section.id());
        if (section instanceof CrtSection || (!Config.hasStyleOverride(section.id()) && name == null)) {
            foreignDraw.run();
            return;
        }
        Component title = name != null ? Component.literal(name) : CrtSection.titleOf(section);
        drawFor(g, font, topLeftX, topLeftY, section.id(), title, bevels);
    }

    public static void drawRef(GuiGraphics g, Font font, int topLeftX, int topLeftY, ResourceLocation id,
            Component title, String ref, ColorSpec bannerColor, ColorSpec textColor, boolean bevels) {
        ResourceLocation sprite = BannerTextures.nativeSpriteOf(ref);
        if (sprite != null && !NativeRegistry.usesConvertedTexture(sprite)
                && !BannerTextures.hasCleanedTitle(ref) && NativeBannerPainter.canPaint(sprite)) {
            NativeBannerPainter.draw(g, topLeftX, topLeftY, sprite, NativeRegistry.hoverOnlyFor(id, sprite), bevels);
            drawTitle(g, font, topLeftX, topLeftY, id, title, textColor, null);
            return;
        }
        draw(g, font, topLeftX, topLeftY, id, title, bannerColor, ref == null ? null : BannerTextures.resolve(ref),
                textColor, bevels);
    }

    // Screenshot crop
    public static BannerScreenshot.Crop screenshotTextBox(Font font, int topLeftX, int topLeftY,
            ResourceLocation id, Component title) {
        TitlePosition position = titlePosition(SectionArt.textureFor(id));
        int textX = topLeftX + 1 + position.x();
        int textY = topLeftY + 1 + position.y();
        int viewAvailable = position.width(Config.scrollCutoffFor(id));
        int w = font.width(clampedTitle(font, title, viewAvailable));
        return new BannerScreenshot.Crop(textX - 4, textY - 3, textX + w + 3, textY + 9 + 2);
    }

    // Helpers
    static Component clampedTitle(Font font, Component title, int maxW) {
        if (font.width(title) <= maxW) {
            return title;
        }
        String key = maxW + " " + title.getString();
        Component cached = CLAMPED_TITLES.get(key);
        if (cached != null) {
            return cached;
        }
        FormattedText cut = font.substrByWidth(title, Math.max(0, maxW - font.width("…")));
        Component shown = Component.literal(cut.getString().stripTrailing() + "…");
        CLAMPED_TITLES.put(key, shown);
        return shown;
    }

    // Diagnostics
    private static final Set<ResourceLocation> REPORTED = new HashSet<>();

    private static void reportOnce(ResourceLocation id, ResourceLocation texture,
            java.util.Optional<BannerAnimation.AnimInfo> anim, int x, int y, ColorSpec primary,
            ColorSpec secondary, float split) {
        if (!Config.bannerDrawDiagnostics() || !REPORTED.add(id)) {
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        ReTabbed.LOGGER.info("[CRT] draw {}: texture={} bound={} anim={} at=({},{}) scale={} "
                        + "primary={} secondary={} split={} target={}",
                id, texture,
                Minecraft.getInstance().getTextureManager().getTexture(texture, null) != null,
                anim.map(a -> a.frameCount() + "f/" + a.frameTicks() + "t/hoverOnly=" + a.hoverOnly())
                        .orElse("none"),
                x, y, window.getGuiScale(),
                primary == null ? "null" : Integer.toHexString(primary.color1()),
                secondary == null ? "null" : Integer.toHexString(secondary.color1()),
                split, TwoToneText.renderTargetActive());
    }

    // Hover check
    private static boolean isHoveredNow(int x, int y) {
        Window window = Minecraft.getInstance().getWindow();
        double mouseX = Minecraft.getInstance().mouseHandler.xpos() / window.getGuiScale();
        double mouseY = Minecraft.getInstance().mouseHandler.ypos() / window.getGuiScale();
        return BannerAnimation.isHovering(x, y, WIDTH, HEIGHT, mouseX, mouseY);
    }
}
