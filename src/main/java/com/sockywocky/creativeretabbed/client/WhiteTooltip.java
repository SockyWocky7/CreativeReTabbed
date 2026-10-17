package com.sockywocky.creativeretabbed.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.joml.Vector2ic;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.MenuTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import com.sockywocky.creativeretabbed.Config;

public final class WhiteTooltip {

    // Colors
    static final int BACKGROUND = 0xF0101010;
    static final int BORDER_TOP = 0xC0FFFFFF;
    static final int BORDER_BOTTOM = 0x80FFFFFF;

    public record Palette(int top, int bottom) {}

    public static final Palette WHITE = new Palette(BORDER_TOP, BORDER_BOTTOM);
    public static final Palette DIM = new Palette(shade(BORDER_TOP, 0.7f), shade(BORDER_BOTTOM, 0.7f));

    // Section tooltip tuning
    private static final float SECTION_SHADE = 0.85f;
    private static final int SECTION_TOP_ALPHA = 0xE0;
    private static final int SECTION_BOTTOM_ALPHA = 0xC0;

    // State
    private static Palette armed;
    private static Field icebergColors;
    private static boolean icebergLooked;
    private static Constructor<?> icebergColorsCtor;

    // Construction
    private WhiteTooltip() {}

    // Registration
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, WhiteTooltip::onColor);
    }

    // Arming a palette for the next tooltip
    public static Palette arm() {
        return arm(WHITE);
    }

    public static Palette arm(Palette palette) {
        Palette was = armed;
        armed = palette;
        return was;
    }

    // Rendering
    public static void render(ClientTooltipPositioner positioner, Runnable draw) {
        Palette was = armed;
        Palette use = was != null ? was : positioner instanceof Marked ? WHITE : null;
        armed = use;
        Object saved = use != null ? icebergColors() : null;
        try {
            draw.run();
        } finally {
            if (use != null) {
                restoreIceberg(saved);
            }
            armed = was;
        }
    }

    public static void restore(Palette was) {
        armed = was;
    }

    // Section palettes
    static Palette forSection(ResourceLocation id) {
        TwoToneText.Look look = new TwoToneText.Look(Config.textColorFor(id), Config.textSecondaryColorFor(id),
                Config.twoToneSplitFor(id), false, null, 1, 1, Config.textOutlineColorFor(id), false);
        ColorSpec bottom = look.secondary() != null ? look.secondary() : look.primary();
        return new Palette(withAlpha(shade(sample(look.primary(), 0f), SECTION_SHADE), SECTION_TOP_ALPHA),
                withAlpha(shade(sample(bottom, 1f), SECTION_SHADE), SECTION_BOTTOM_ALPHA));
    }

    private static int sample(ColorSpec spec, float ny) {
        if (spec == null) {
            return 0xFFFFFFFF;
        }
        if (!spec.isGradient() && !spec.isLayered()) {
            return spec.color1();
        }
        GradientSpec gradient = GradientSpec.fromLegacy(spec);
        return GradientPaint.palette(gradient).at(GradientPaint.t(gradient, 0.5f, ny));
    }

    private static int shade(int argb, float factor) {
        int r = Math.round(((argb >> 16) & 0xFF) * factor);
        int g = Math.round(((argb >> 8) & 0xFF) * factor);
        int b = Math.round((argb & 0xFF) * factor);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    static ClientTooltipPositioner positioner(ScreenRectangle area) {
        return new Marked(new MenuTooltipPositioner(area));
    }

    // Event hook
    private static void onColor(RenderTooltipEvent.Color event) {
        if (armed == null || !event.getItemStack().isEmpty()) {
            return;
        }
        event.setBackground(BACKGROUND);
        event.setBorderStart(armed.top());
        event.setBorderEnd(armed.bottom());
    }

    // Background drawing
    static void background(GuiGraphics g, int x, int y, int w, int h, int z) {
        background(g, x, y, w, h, z, WHITE);
    }

    static void background(GuiGraphics g, int x, int y, int w, int h, int z, Palette palette) {
        Object saved = icebergColors();
        setIceberg(palette);
        TooltipRenderUtil.renderTooltipBackground(g, x, y, w, h, z, BACKGROUND, BACKGROUND, palette.top(),
                palette.bottom());
        restoreIceberg(saved);
    }

    // Reflection into the tooltip color mod
    private static Field icebergField() {
        if (!icebergLooked) {
            icebergLooked = true;
            try {
                icebergColors = Class.forName("com.anthonyhilyard.iceberg.util.Tooltips", false,
                        WhiteTooltip.class.getClassLoader()).getField("currentColors");
                icebergColorsCtor = icebergColors.getType().getConstructor(int.class, int.class, int.class, int.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                icebergColors = null;
                icebergColorsCtor = null;
            }
        }
        return icebergColors;
    }

    private static Object icebergColors() {
        Field field = icebergField();
        if (field == null) {
            return null;
        }
        try {
            return field.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static void setIceberg(Palette palette) {
        Field field = icebergField();
        if (field == null || icebergColorsCtor == null) {
            return;
        }
        try {
            field.set(null, icebergColorsCtor.newInstance(BACKGROUND, BACKGROUND, palette.top(), palette.bottom()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            icebergColorsCtor = null;
        }
    }

    private static void restoreIceberg(Object saved) {
        Field field = icebergField();
        if (field == null || saved == null) {
            return;
        }
        try {
            field.set(null, saved);
        } catch (ReflectiveOperationException | RuntimeException e) {
            icebergColors = null;
        }
    }

    // Positioner marker
    private record Marked(ClientTooltipPositioner inner) implements ClientTooltipPositioner {
        @Override
        public Vector2ic positionTooltip(int screenWidth, int screenHeight, int mouseX, int mouseY, int tooltipWidth,
                int tooltipHeight) {
            return inner.positionTooltip(screenWidth, screenHeight, mouseX, mouseY, tooltipWidth, tooltipHeight);
        }
    }
}
